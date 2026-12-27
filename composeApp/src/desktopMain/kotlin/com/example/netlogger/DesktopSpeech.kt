package com.example.netlogger

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.vosk.LibVosk
import org.vosk.LogLevel
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.Mixer
import javax.sound.sampled.TargetDataLine

/**
 * Offline, continuous speech recognition with Vosk, listening to a chosen audio input
 * (a microphone, or the sound-card input carrying the radio's receive audio).
 *
 * Needs a Vosk model folder (e.g. vosk-model-small-en-us-0.15). The installed app carries one in its
 * resources folder ([bundledDir]); a model placed in [modelDir] is used first, so it can be swapped.
 */
class DesktopSpeech(private val modelDir: File, private val bundledDir: File? = null) : SpeechBackend {

    override var inputDevice: String = ""

    override val inputDevices: List<String>
        get() = inputMixers().map { it.name }.distinct()

    override val setupNote: String?
        get() = if (findModelRoot() != null) {
            null
        } else {
            "Voice capture isn't set up: no speech model was found. Download vosk-model-small-en-us-0.15 from " +
                "alphacephei.com/vosk/models, unzip it, and put its contents in ${modelDir.absolutePath}. " +
                "Typing still works without it."
        }

    /** One listening session. Each has its own flag so a stale one can never affect a new one. */
    private class Attempt {
        @Volatile var cancelled = false
        @Volatile var line: TargetDataLine? = null
    }

    @Volatile private var model: Model? = null
    @Volatile private var active: Attempt? = null

    override fun start(listener: SpeechListener) {
        cancel()
        val root = findModelRoot()
        if (root == null) {
            listener.onError(setupNote ?: "Speech model not found.")
            return
        }
        val attempt = Attempt()
        active = attempt
        val worker = Thread({ listen(attempt, root, listener) }, "vosk-listen")
        worker.isDaemon = true
        worker.start()
    }

    override fun cancel() {
        active?.let {
            it.cancelled = true
            // Closing the line unblocks a read() in progress.
            runCatching { it.line?.stop() }
            runCatching { it.line?.close() }
        }
        active = null
    }

    // ---- listening ----

    private fun listen(attempt: Attempt, root: File, listener: SpeechListener) {
        var recognizer: Recognizer? = null
        try {
            log("---- listening starts. Model: ${root.absolutePath}")
            log("Audio inputs: " + inputMixers().joinToString(" | ") { it.name })
            log("Chosen input: " + inputDevice.ifBlank { "(system default)" })

            listener.onStatus("Loading speech model...")
            val m = loadModel(root)
            val opened = openLine()
            if (opened == null) {
                log("Could not open any input at 16000, 44100 or 48000 Hz")
                listener.onError(
                    "Couldn't open the audio input. Pick another input in Settings, and check that Windows " +
                        "allows desktop apps to use the microphone (Settings > Privacy & security > Microphone). " +
                        "Details: ${logFile.absolutePath}",
                )
                return
            }
            val (line, rate) = opened
            attempt.line = line
            val where = inputDevice.ifBlank { "the default input" }
            log("Opened $where at ${rate.toInt()} Hz")
            listener.onStatus("Listening on $where (${rate.toInt()} Hz)")

            val rec = Recognizer(m, rate)
            recognizer = rec
            rec.setMaxAlternatives(5)

            line.start()
            val buffer = ByteArray(4096)
            var lastPartial = ""
            var quietSince = System.currentTimeMillis()
            var warnedQuiet = false

            while (!attempt.cancelled) {
                val n = line.read(buffer, 0, buffer.size)
                if (n <= 0) continue

                val peak = peakLevel(buffer, n)
                listener.onLevel((peak * 3f).coerceAtMost(1f))
                val now = System.currentTimeMillis()
                if (peak > 0.01f) {
                    quietSince = now
                    if (warnedQuiet) {
                        warnedQuiet = false
                        listener.onStatus("Listening on $where (${rate.toInt()} Hz)")
                    }
                } else if (!warnedQuiet && now - quietSince > 6000) {
                    warnedQuiet = true
                    log("No sound for 6 seconds on $where")
                    listener.onStatus(
                        "No sound is coming from $where. Pick the right input in Settings, and check that " +
                            "Windows allows desktop apps to use the microphone (Settings > Privacy & security > Microphone).",
                    )
                }

                if (rec.acceptWaveForm(buffer, n)) {
                    // The speaker paused: that's the end of one transmission.
                    val heard = texts(rec.result)
                    log("Heard: " + heard.firstOrNull().orEmpty())
                    lastPartial = ""
                    if (!attempt.cancelled) {
                        if (heard.isNotEmpty()) listener.onResult(heard) else listener.onPartial("")
                    }
                } else {
                    val partial = partialText(rec.partialResult)
                    if (partial != lastPartial) {
                        lastPartial = partial
                        if (!attempt.cancelled) listener.onPartial(partial)
                    }
                }
            }
        } catch (t: Throwable) {
            log("ERROR " + t.stackTraceToString().take(1500))
            if (!attempt.cancelled) {
                listener.onError("Speech error: ${t.message ?: t::class.simpleName}. Details: ${logFile.absolutePath}")
            }
        } finally {
            runCatching { attempt.line?.stop() }
            runCatching { attempt.line?.close() }
            runCatching { recognizer?.close() }
            if (active === attempt) active = null
        }
    }

    // ---- diagnostics ----

    /** A short log next to the data folder, so a problem can be looked at afterwards. */
    private val logFile: File get() = File(modelDir.parentFile ?: modelDir, "listen.log")

    @Synchronized
    private fun log(message: String) {
        runCatching {
            val f = logFile
            f.parentFile?.mkdirs()
            if (f.length() > 200_000) f.writeText("")
            f.appendText("${java.time.LocalTime.now().withNano(0)}  $message\n")
        }
    }

    /** The loudest sample in a block of 16-bit little-endian audio, 0 to 1. */
    private fun peakLevel(buffer: ByteArray, n: Int): Float {
        var peak = 0
        var i = 0
        while (i + 1 < n) {
            val sample = (buffer[i + 1].toInt() shl 8) or (buffer[i].toInt() and 0xff)
            val a = if (sample < 0) -sample else sample
            if (a > peak) peak = a
            i += 2
        }
        return peak / 32768f
    }

    // ---- model ----

    @Synchronized
    private fun loadModel(root: File): Model {
        model?.let { return it }
        runCatching { LibVosk.setLogLevel(LogLevel.WARNINGS) }
        return Model(root.absolutePath).also { model = it }
    }

    /** The model folder is the one that contains "am" and "conf"; allow it to be one level down. */
    private fun findModelRoot(): File? {
        fun isModel(f: File) = File(f, "am").isDirectory && File(f, "conf").isDirectory
        fun search(dir: File?): File? {
            if (dir == null) return null
            if (isModel(dir)) return dir
            return dir.listFiles()?.firstOrNull { it.isDirectory && isModel(it) }
        }
        return search(modelDir) ?: search(bundledDir)
    }

    // ---- audio ----

    private fun inputMixers(): List<Mixer.Info> =
        AudioSystem.getMixerInfo().filter { info ->
            runCatching {
                AudioSystem.getMixer(info).targetLineInfo.any { TargetDataLine::class.java.isAssignableFrom(it.lineClass) }
            }.getOrDefault(false)
        }

    /** Opens the chosen input, trying 16 kHz first, then the common sound-card rates. */
    private fun openLine(): Pair<TargetDataLine, Float>? {
        val chosen = inputMixers().firstOrNull { it.name == inputDevice }
        for (rate in listOf(16000f, 44100f, 48000f)) {
            val format = AudioFormat(rate, 16, 1, true, false)
            val info = DataLine.Info(TargetDataLine::class.java, format)
            try {
                val line = if (chosen != null) {
                    val mixer = AudioSystem.getMixer(chosen)
                    if (!mixer.isLineSupported(info)) continue
                    mixer.getLine(info) as TargetDataLine
                } else {
                    if (!AudioSystem.isLineSupported(info)) continue
                    AudioSystem.getLine(info) as TargetDataLine
                }
                line.open(format)
                return line to rate
            } catch (e: Exception) {
                log("Input would not open at ${rate.toInt()} Hz: ${e.message}")
                continue
            }
        }
        return null
    }

    // ---- Vosk JSON ----

    private fun texts(json: String): List<String> = runCatching {
        val obj = Json.parseToJsonElement(json).jsonObject
        val alternatives = obj["alternatives"]?.jsonArray
        val all = if (alternatives != null) {
            alternatives.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.content }
        } else {
            listOfNotNull(obj["text"]?.jsonPrimitive?.content)
        }
        all.map { it.trim() }.filter { it.isNotEmpty() && it != "[unk]" }
    }.getOrDefault(emptyList())

    private fun partialText(json: String): String = runCatching {
        Json.parseToJsonElement(json).jsonObject["partial"]?.jsonPrimitive?.content.orEmpty()
    }.getOrDefault("")
}
