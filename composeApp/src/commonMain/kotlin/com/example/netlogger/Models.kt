package com.example.netlogger

import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class Band(val label: String, val spoken: String) {
    M2("2m", "two meter"),
    M6("6m", "six meter"),
    CM70("440", "440"),
    M125("220", "220"),
}

@Serializable
enum class Category(val label: String) {
    CHECKIN("Check-in"),
    TRAFFIC("Traffic"),
    ANNOUNCEMENT("Announcement"),
    OFFICIAL("Official"),
}

@Serializable
enum class Power(val label: String) {
    UNSPECIFIED("Not given"),
    COMMERCIAL("Commercial"),
    BATTERY("Battery"),
}

@Serializable
data class Settings(
    /** Desktop only: name of the audio input device to listen to. Blank means the system default. */
    val audioInput: String = "",
    /** Start listening for check-ins by itself on the steps that take check-ins. */
    val autoListen: Boolean = true,
)

@Serializable
data class LogEntry(
    val id: Long,
    val time: String,
    /** False while a station heard by microphone is still waiting for net control to classify it. */
    val checkedIn: Boolean = false,
    /** A station can have traffic and an announcement, and can also be an official. */
    val traffic: Boolean = false,
    val announcement: Boolean = false,
    val official: Boolean = false,
    val callsign: String,
    val name: String = "",
    val location: String = "",
    val power: Power = Power.UNSPECIFIED,
    /** Notes; also the traffic list or the text of the announcement. */
    val detail: String = "",
    val trafficDone: Boolean = false,
    val trafficDoneAt: String = "",
    val announcementDone: Boolean = false,
    val announcementDoneAt: String = "",
    /** For traffic: the call sign of the station that took it. */
    val handledBy: String = "",
    /** The raw words the recognizer produced, for stations heard by microphone. */
    val transcript: String = "",
) {
    fun has(category: Category): Boolean = when (category) {
        Category.TRAFFIC -> traffic
        Category.ANNOUNCEMENT -> announcement
        Category.OFFICIAL -> official
        Category.CHECKIN -> checkedIn && !traffic && !announcement
    }

    /** Traffic and announcements go on the checklist that is worked through after check-ins. */
    val needsHandling: Boolean
        get() = traffic || announcement

    fun isDone(category: Category): Boolean =
        if (category == Category.TRAFFIC) trafficDone else announcementDone

    fun doneAt(category: Category): String =
        if (category == Category.TRAFFIC) trafficDoneAt else announcementDoneAt

    /** Everything that was marked on this row, for the CSV. */
    val typeLabel: String
        get() = listOfNotNull(
            "Traffic".takeIf { traffic },
            "Announcement".takeIf { announcement },
            "Official".takeIf { official },
        ).ifEmpty { listOf(if (checkedIn) "No traffic" else "Heard") }.joinToString(" + ")
}

/** One line of the traffic and announcements checklist. */
data class WorkItem(val entry: LogEntry, val kind: Category) {
    val done: Boolean get() = entry.isDone(kind)
}

@Serializable
data class NetSession(
    val id: String,
    val date: String,
    /** Which script this net runs, e.g. "WMA Emergency Net". */
    val scriptName: String = "",
    val band: Band,
    val scheduledTime: String,
    val ncCallsign: String,
    val ncName: String,
    val ncLocation: String,
    val stepIndex: Int = 0,
    val secureTime: String? = null,
    val finished: Boolean = false,
    val entries: List<LogEntry> = emptyList(),
    /** Which round of last call check-ins net control is on. */
    val lastCallRounds: Int = 1,
) {
    /** Every traffic and announcement, in the order the stations checked in. */
    val workItems: List<WorkItem>
        get() = entries.flatMap { e ->
            listOfNotNull(
                WorkItem(e, Category.TRAFFIC).takeIf { e.traffic },
                WorkItem(e, Category.ANNOUNCEMENT).takeIf { e.announcement },
            )
        }

    /** Traffic and announcements not yet marked complete. */
    val outstanding: Int
        get() = workItems.count { !it.done }

    /** Stations heard but not yet marked traffic, announcement, official or no traffic. */
    val unclassified: Int
        get() = entries.count { !it.checkedIn }
}

/** An extra script line that is read only sometimes; shown under the step text, tap to reveal. */
@Serializable
data class Followup(val label: String, val text: String)

object StepKind {
    /** Just read the text. */
    const val SCRIPT = "script"

    /** Read the text, and take check-ins (listening, manual entry). */
    const val CHECKINS = "checkins"

    /** Work through the traffic and announcements checklist (Complete, and who handled the traffic). */
    const val HANDLE = "handle"

    /** Check-ins again, in rounds, with the checklist; "Close net" moves on. */
    const val LASTCALL = "lastcall"

    /** The closing. Finishing the net happens here. */
    const val CLOSING = "closing"
}

@Serializable
data class ScriptStep(
    val id: String,
    val title: String,
    val text: String,
    val kind: String = StepKind.SCRIPT,
    val followups: List<Followup> = emptyList(),
    /** Extra check-in button for this step, e.g. OFFICIAL on the officials step. */
    @SerialName("log") val logCategories: List<Category> = emptyList(),
) {
    val takesCheckIns: Boolean
        get() = kind == StepKind.CHECKINS || kind == StepKind.LASTCALL
}

/** One net this script is run for: a band and its scheduled start time, e.g. "2m 9:00". */
@Serializable
data class NetOption(val band: Band, val time: String) {
    val label: String get() = "${band.label} $time"
}

@Serializable
data class ScriptFile(
    /** Bumped when the built-in script changes shape; an older edited copy is then replaced. */
    val version: Int = 1,
    /** The name shown when choosing a script, e.g. "WMA Emergency Net". */
    val title: String = "",
    val netName: String = "",
    /** The nets this script is run for. */
    val options: List<NetOption> = emptyList(),
    val steps: List<ScriptStep>,
)

/** Local date and time helpers. */
object Stamp {
    private fun now() = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
    private fun two(n: Int) = n.toString().padStart(2, '0')

    fun nowHm(): String = now().let { "${two(it.hour)}:${two(it.minute)}" }
    fun nowStamp(): String = now().let { "${two(it.hour)}${two(it.minute)}${two(it.second)}" }
    fun today(): String = now().date.toString()
    fun millis(): Long = Clock.System.now().toEpochMilliseconds()
}
