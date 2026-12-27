package com.example.netlogger

import androidx.compose.runtime.Composable

/** What the app needs from the operating system. Desktop and Android each provide one. */
interface Platform {
    val files: FileStore
    val speech: SpeechBackend
    val exporter: Exporter

    /** One line shown in Settings about where data lives. */
    val dataHint: String

    /** Android keeps the screen on while a net is running; desktop ignores this. */
    fun keepAwake(on: Boolean)

    /** Runs [block] on the UI thread. Speech results arrive on other threads and use this. */
    fun runOnUi(block: () -> Unit)
}

interface FileStore {
    /** Text of a file, or null if it doesn't exist. Names are relative, e.g. "nets/abc.json". */
    fun read(name: String): String?
    fun write(name: String, text: String)
    fun delete(name: String)

    /** File names (not paths) inside a sub-folder. */
    fun list(dir: String): List<String>
}

interface Exporter {
    /**
     * Saves or shares a net log file (CSV or PDF). [mime] is "text/csv" or "application/pdf".
     * Returns a short message for the operator, or "" if none is needed.
     */
    fun export(session: NetSession, fileName: String, mime: String, bytes: ByteArray): String
}

interface SpeechListener {
    /** Words being heard right now, before the speaker has finished. May arrive often. */
    fun onPartial(text: String)

    /** One finished transmission, as the recognizer's best guesses, most likely first. */
    fun onResult(alternatives: List<String>)

    /** Listening has stopped because of this problem. */
    fun onError(message: String)

    /** What the listener is doing, in words ("Loading speech model...", "Listening on ..."). Optional. */
    fun onStatus(text: String) {}

    /** How loud the incoming audio is, 0 to 1, for the level meter. Optional. */
    fun onLevel(level: Float) {}
}

interface SpeechBackend {
    /** Audio inputs the operator can choose between (desktop). Empty when the OS decides (Android). */
    val inputDevices: List<String>

    /** Selected input device name; blank means the system default. */
    var inputDevice: String

    /** Non-null when voice isn't ready, e.g. the speech model hasn't been installed yet. */
    val setupNote: String?

    /**
     * Listen continuously, calling [SpeechListener.onResult] for each transmission, until [cancel]
     * is called or an error ends it. Callbacks may come from any thread.
     */
    fun start(listener: SpeechListener)

    /** Stop listening. No more callbacks are delivered. */
    fun cancel()
}

/** Android back button; does nothing on desktop. */
@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)
