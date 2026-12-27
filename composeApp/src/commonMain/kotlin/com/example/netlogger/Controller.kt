package com.example.netlogger

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class Screen { SETUP, HOME, START_NET, NET, DONE }

/** The repeater's call, which is heard in the script and is never a check-in. */
const val REPEATER_CALL = "K1FFK"

/** All app state and actions. Everything is saved to disk after each change. */
class NetController(val platform: Platform) {

    private val repo = Repository(platform.files)

    private val scriptFile: ScriptFile = repo.loadScript()
    val script: List<ScriptStep> = scriptFile.steps

    /** The scripts that can be chosen when starting a net. */
    val scriptTitle: String = scriptFile.title.ifBlank { "Net script" }
    val netOptions: List<NetOption> = scriptFile.options

    private val closingIndex: Int =
        script.indexOfFirst { it.kind == StepKind.CLOSING }.let { if (it < 0) script.lastIndex else it }

    var settings by mutableStateOf(Settings())
        private set
    var sessions by mutableStateOf<List<NetSession>>(emptyList())
        private set
    var current by mutableStateOf<NetSession?>(null)
        private set
    var screen by mutableStateOf(Screen.SETUP)
        private set

    /** A short message shown on the home and done screens (e.g. where a CSV was saved). */
    var notice by mutableStateOf<String?>(null)

    // ---- Listening ----

    /** The operator wants the app listening (the pause button turns this off). */
    var micWanted by mutableStateOf(true)
        private set

    /** The microphone is actually open right now. */
    var listening by mutableStateOf(false)
        private set

    /** Words being heard at this moment. */
    var hearing by mutableStateOf("")
        private set

    /** The last complete transmission heard, even if it contained no call sign. */
    var lastHeard by mutableStateOf("")
        private set

    var voiceError by mutableStateOf<String?>(null)
        private set

    /** What the listener is doing right now, and how loud the audio it is getting is (0 to 1). */
    var listenStatus by mutableStateOf("")
        private set
    var level by mutableStateOf(0f)
        private set

    /** Bumped on every start and stop, so late callbacks from an old listener are ignored. */
    private var listenerGeneration = 0

    init {
        settings = repo.loadSettings()
        sessions = repo.loadSessions()
        platform.speech.inputDevice = settings.audioInput
        screen = Screen.HOME
    }

    // ---- Settings ----

    fun saveSettings(s: Settings) {
        repo.saveSettings(s)
        settings = s
        platform.speech.inputDevice = s.audioInput
        screen = Screen.HOME
    }

    fun showSettings() {
        screen = Screen.SETUP
    }

    fun cancelSettings() {
        screen = Screen.HOME
    }

    // ---- Navigation ----

    fun showStartNet() {
        screen = Screen.START_NET
    }

    fun goHome() {
        current = null
        sessions = repo.loadSessions()
        screen = Screen.HOME
        updateListening()
    }

    /** What the back button does. */
    val canGoBack: Boolean
        get() = screen != Screen.HOME

    fun goBack() {
        if (screen == Screen.SETUP) cancelSettings() else goHome()
    }

    // ---- Running a net ----

    /** The net control details from the most recent net, to save retyping them. */
    val lastNetControl: NetSession? get() = sessions.firstOrNull()

    fun startNet(option: NetOption, callsign: String, name: String, qth: String) {
        micWanted = settings.autoListen
        persist(
            NetSession(
                id = "${Stamp.today()}_${Stamp.nowStamp()}_${option.band.label}",
                date = Stamp.today(),
                scriptName = scriptTitle,
                band = option.band,
                scheduledTime = option.time,
                ncCallsign = callsign.trim().uppercase(),
                ncName = name.trim(),
                ncLocation = qth.trim(),
                // Net control is the first row of the log, so they can be named as taking traffic.
                entries = listOf(
                    LogEntry(
                        id = Stamp.millis(),
                        time = Stamp.nowHm(),
                        checkedIn = true,
                        callsign = callsign.trim().uppercase(),
                        name = name.trim(),
                        location = qth.trim(),
                        detail = "Net control",
                    ),
                ),
            ),
            Screen.NET,
        )
        updateListening()
    }

    fun resume(id: String) {
        val session = sessions.firstOrNull { it.id == id } ?: return
        micWanted = settings.autoListen
        current = session
        screen = Screen.NET
        updateListening()
    }

    fun next() {
        val c = current ?: return
        if (c.stepIndex < script.lastIndex) goToStep(c, c.stepIndex + 1)
    }

    fun back() {
        val c = current ?: return
        if (c.stepIndex > 0) goToStep(c, c.stepIndex - 1)
    }

    private fun goToStep(c: NetSession, index: Int) {
        // Entering the closing step stamps the secure time; the operator can reset it there.
        val secure = if (index == closingIndex) Stamp.nowHm() else c.secureTime
        persist(c.copy(stepIndex = index, secureTime = secure))
        updateListening()
    }

    fun refreshSecureTime() {
        val c = current ?: return
        persist(c.copy(secureTime = Stamp.nowHm()))
    }

    /**
     * Finish the net. Stations heard but never classified are either logged as "no traffic"
     * check-ins or dropped.
     */
    fun finishNet(logUnclassifiedAsNoTraffic: Boolean) {
        val c = current ?: return
        val entries = c.entries.mapNotNull { e ->
            when {
                e.checkedIn -> e
                logUnclassifiedAsNoTraffic && e.callsign.isNotBlank() -> e.copy(checkedIn = true)
                else -> null
            }
        }
        persist(
            c.copy(entries = entries, finished = true, secureTime = c.secureTime ?: Stamp.nowHm()),
            Screen.DONE,
        )
        updateListening()
    }

    fun deleteSession(id: String) {
        repo.deleteSession(id)
        sessions = sessions.filterNot { it.id == id }
    }

    fun export(s: NetSession) = exportFile(s, "csv", "text/csv") { Csv.build(s).encodeToByteArray() }

    fun exportPdf(s: NetSession) = exportFile(s, "pdf", "application/pdf") { NetLogReport.pdf(s) }

    private fun exportFile(s: NetSession, extension: String, mime: String, make: () -> ByteArray) {
        notice = runCatching { platform.exporter.export(s, "net_${s.id}.$extension", mime, make()) }
            .getOrElse { "Export failed: ${it.message}" }
            .ifBlank { null }
    }

    /** Start another round of last call check-ins. */
    fun anotherLastCall() {
        val c = current ?: return
        persist(c.copy(lastCallRounds = c.lastCallRounds + 1))
    }

    // ---- The check-in table ----

    /** Manual entry: add a check-in to the table, already classified. */
    fun addManual(
        callsign: String,
        name: String,
        location: String,
        power: Power,
        notes: String,
        traffic: Boolean,
        announcement: Boolean,
        official: Boolean,
    ) {
        val c = current ?: return
        if (callsign.isBlank()) return
        val entry = LogEntry(
            id = nextId(c),
            time = Stamp.nowHm(),
            checkedIn = true,
            traffic = traffic,
            announcement = announcement,
            official = official,
            callsign = callsign.trim().uppercase(),
            name = name.trim(),
            location = location.trim(),
            power = power,
            detail = notes.trim(),
        )
        persist(c.copy(entries = c.entries + entry))
    }

    /** Edit any cell of a row; used for every keystroke. */
    fun updateEntry(id: Long, change: (LogEntry) -> LogEntry) {
        val c = current ?: return
        persist(c.copy(entries = c.entries.map { if (it.id == id) change(it) else it }))
    }

    /**
     * Turn one of Traffic, Announcement or Official on or off for a row; they can be combined.
     * "No traffic" (CHECKIN) clears traffic and announcement. Any of them marks the row as checked in.
     */
    fun toggleType(id: Long, category: Category) {
        updateEntry(id) { e ->
            when (category) {
                Category.TRAFFIC -> if (e.traffic) {
                    e.copy(traffic = false, trafficDone = false, trafficDoneAt = "", handledBy = "")
                } else {
                    e.copy(checkedIn = true, traffic = true)
                }
                Category.ANNOUNCEMENT -> if (e.announcement) {
                    e.copy(announcement = false, announcementDone = false, announcementDoneAt = "")
                } else {
                    e.copy(checkedIn = true, announcement = true)
                }
                Category.OFFICIAL -> e.copy(checkedIn = true, official = !e.official)
                Category.CHECKIN -> e.copy(
                    checkedIn = true,
                    traffic = false, trafficDone = false, trafficDoneAt = "", handledBy = "",
                    announcement = false, announcementDone = false, announcementDoneAt = "",
                )
            }
        }
    }

    fun deleteEntry(id: Long) {
        val c = current ?: return
        persist(c.copy(entries = c.entries.filterNot { it.id == id }))
    }

    /** Net control has dealt with a traffic or announcement item (or takes that back). */
    fun setItemDone(id: Long, kind: Category, done: Boolean) {
        val at = if (done) Stamp.nowHm() else ""
        updateEntry(id) {
            if (kind == Category.TRAFFIC) it.copy(trafficDone = done, trafficDoneAt = at)
            else it.copy(announcementDone = done, announcementDoneAt = at)
        }
    }

    /** Which station took the traffic ("" for nobody). */
    fun setHandledBy(id: Long, callsign: String) {
        updateEntry(id) { it.copy(handledBy = callsign) }
    }

    private fun nextId(c: NetSession): Long =
        maxOf(Stamp.millis(), (c.entries.maxOfOrNull { it.id } ?: 0L) + 1)

    // ---- Listening for check-ins ----

    fun setMic(on: Boolean) {
        micWanted = on
        updateListening()
    }

    /** Try again after an error. */
    fun retryListening() {
        voiceError = null
        micWanted = true
        updateListening()
    }

    private fun stepTakesCheckIns(): Boolean {
        val c = current ?: return false
        return script[c.stepIndex.coerceIn(0, script.lastIndex)].takesCheckIns
    }

    /** Open or close the microphone to match the screen, the step and the operator's pause button. */
    private fun updateListening() {
        val shouldListen = screen == Screen.NET && micWanted && stepTakesCheckIns()
        if (shouldListen && !listening) {
            beginListening()
        } else if (!shouldListen && listening) {
            endListening()
        }
    }

    private fun beginListening() {
        voiceError = null
        listenStatus = "Starting..."
        level = 0f
        val generation = ++listenerGeneration
        listening = true
        platform.speech.start(
            object : SpeechListener {
                override fun onPartial(text: String) = platform.runOnUi {
                    if (generation == listenerGeneration) {
                        hearing = text
                        activity++
                    }
                }

                override fun onResult(alternatives: List<String>) = platform.runOnUi {
                    if (generation == listenerGeneration) handleHeard(alternatives)
                }

                override fun onStatus(text: String) = platform.runOnUi {
                    if (generation == listenerGeneration) listenStatus = text
                }

                override fun onLevel(level: Float) = platform.runOnUi {
                    if (generation == listenerGeneration) this@NetController.level = level
                }

                override fun onError(message: String) = platform.runOnUi {
                    if (generation == listenerGeneration) {
                        voiceError = message
                        listening = false
                        hearing = ""
                    }
                }
            },
        )
    }

    private fun endListening() {
        listenerGeneration++
        platform.speech.cancel()
        listening = false
        hearing = ""
        listenStatus = ""
        level = 0f
        closeSpoken()
    }

    // ---- the check-in being spoken ----
    //
    // A station's check-in often arrives in several pieces, because the recognizer closes a phrase at every
    // short pause. The pieces are collected here and read together, so "november one x-ray whiskey sierra
    // ... Ray ... Pittsfield ... no traffic" becomes one row that fills in as more is heard. A new check-in
    // starts at "this is" or "here is", when a different call sign is heard, or after a longer pause.

    private class Spoken {
        val segments = mutableListOf<List<String>>()
        var rowId: Long? = null

        /** What was last written into the row automatically; a field still equal to it hasn't been edited. */
        var auto: LogEntry? = null
        var callsign: String? = null
    }

    private var spoken = Spoken()

    /** Bumped on every bit of speech heard; the screen closes the check-in when this stops changing. */
    var activity by mutableStateOf(0)
        private set

    /** How long it must be quiet before the next thing heard counts as a new check-in. */
    val checkInPauseMs: Long = 5000L

    /** The station is done: whatever is heard next starts a new row. */
    fun closeSpoken() {
        spoken = Spoken()
    }

    private class Piece(val startsNew: Boolean, val alternatives: List<String>)

    /** Cuts the recognizer's alternatives at "this is" / "here is": each marker starts a new check-in. */
    private fun splitAtMarkers(alternatives: List<String>): List<Piece> {
        fun cut(text: String): List<Pair<Boolean, String>> {
            val t = text.lowercase()
            val out = mutableListOf<Pair<Boolean, String>>()
            var start = 0
            var startsNew = false
            for (m in START_MARKER.findAll(t)) {
                out += startsNew to t.substring(start, m.range.first).trim()
                start = m.range.last + 1
                startsNew = true
            }
            out += startsNew to t.substring(start).trim()
            return out
        }

        val cuts = alternatives.map { cut(it) }
        val best = cuts.first()
        val aligned = cuts.all { it.size == best.size }
        return best.indices.map { i ->
            Piece(best[i].first, if (aligned) cuts.map { it[i].second } else listOf(best[i].second))
        }
    }

    /** A finished phrase from the recognizer. */
    private fun handleHeard(alternatives: List<String>) {
        if (current == null || alternatives.isEmpty()) return
        hearing = ""
        lastHeard = alternatives.first()
        activity++

        for (piece in splitAtMarkers(alternatives)) {
            if (piece.startsNew) closeSpoken()
            if (piece.alternatives.any { it.isNotBlank() }) addToSpoken(piece.alternatives)
        }
    }

    private fun addToSpoken(alternatives: List<String>) {
        val s = current ?: return
        val ignore = setOf(s.ncCallsign, REPEATER_CALL)

        // A different call sign than the one being collected means another station has started.
        val first = CheckInParser.parse(alternatives, ignore)?.callsigns?.firstOrNull()
        val mine = spoken.callsign
        if (first != null && mine != null && first != mine && !first.startsWith(mine) && !mine.startsWith(first)) {
            closeSpoken()
        }

        spoken.segments += alternatives
        val rounds = spoken.segments.maxOf { it.size }
        val joined = (0 until rounds).map { i ->
            spoken.segments.joinToString(" ") { seg -> seg.getOrElse(i) { seg.first() } }
        }
        val heard = CheckInParser.parse(joined, ignore) ?: return
        val callsign = heard.callsigns.first()
        spoken.callsign = callsign

        var entries = s.entries
        val rowId = spoken.rowId
        if (rowId == null) {
            val existing = entries.lastOrNull { it.callsign == callsign }
            if (existing != null) {
                // Heard again: fill in blanks on the row that is already there, never overwrite it.
                spoken.rowId = existing.id
                spoken.auto = null
                entries = entries.map {
                    if (it.id == existing.id) applyHeard(it, null, heard, callsign).copy(
                        transcript = joinText(it.transcript, heard.transcript, " | "),
                    ) else it
                }
            } else {
                val row = LogEntry(
                    id = nextId(s),
                    time = Stamp.nowHm(),
                    checkedIn = false,
                    callsign = callsign,
                    name = heard.name,
                    location = heard.location,
                    power = heard.power,
                    detail = heard.notes,
                    transcript = heard.transcript,
                )
                spoken.rowId = row.id
                spoken.auto = row
                entries = entries + row
            }
        } else {
            val auto = spoken.auto
            entries = entries.map { if (it.id == rowId) applyHeard(it, auto, heard, callsign) else it }
            spoken.auto = entries.firstOrNull { it.id == rowId }
        }
        persist(s.copy(entries = entries))
    }

    /**
     * Puts what was heard into a row. With [auto] (the last automatic fill), a field is replaced only if net
     * control hasn't edited it since; without it (a row that already existed), only blank fields are filled.
     */
    private fun applyHeard(e: LogEntry, auto: LogEntry?, h: HeardCheckIn, callsign: String): LogEntry {
        fun pick(current: String, old: String?, heard: String): String = when {
            auto == null -> current.ifBlank { heard }
            current == old -> heard
            else -> current
        }
        return e.copy(
            callsign = pick(e.callsign, auto?.callsign, callsign),
            name = pick(e.name, auto?.name, h.name),
            location = pick(e.location, auto?.location, h.location),
            detail = pick(e.detail, auto?.detail, h.notes),
            power = when {
                auto == null -> if (e.power == Power.UNSPECIFIED) h.power else e.power
                e.power == auto.power -> h.power
                else -> e.power
            },
            transcript = if (auto == null) e.transcript else h.transcript,
        )
    }

    private fun joinText(a: String, b: String, separator: String): String =
        if (a.isBlank()) b else if (b.isBlank()) a else a + separator + b

    private fun persist(session: NetSession, to: Screen? = null) {
        repo.saveSession(session)
        current = session
        sessions = (sessions.filterNot { it.id == session.id } + session).sortedByDescending { it.id }
        if (to != null) screen = to
    }

    private companion object {
        /** Speaking one of these starts a new check-in: "this is November One X-ray ...". */
        val START_MARKER = Regex("\\b(?:this is|here is)\\b")
    }
}
