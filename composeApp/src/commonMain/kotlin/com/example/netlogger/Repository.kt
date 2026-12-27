package com.example.netlogger

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

const val SCRIPT_FILE = "net_script.json"

/** Reads and writes settings, the net script and saved nets through the platform's FileStore. */
class Repository(private val files: FileStore) {

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    fun loadSettings(): Settings =
        files.read("settings.json")
            ?.let { runCatching { json.decodeFromString(Settings.serializer(), it) }.getOrNull() }
            ?: Settings()

    fun saveSettings(s: Settings) {
        files.write("settings.json", json.encodeToString(Settings.serializer(), s))
    }

    /**
     * The net script. On first run the built-in script is copied to net_script.json in the data folder
     * so it can be edited; if that file is later broken, the built-in script is used instead.
     */
    fun loadScript(): ScriptFile {
        val builtIn = json.decodeFromString(ScriptFile.serializer(), DEFAULT_SCRIPT_JSON)
        val raw = files.read(SCRIPT_FILE)

        if (raw == null) {
            runCatching { files.write(SCRIPT_FILE, DEFAULT_SCRIPT_JSON) }
            return builtIn
        }

        val custom = runCatching { json.decodeFromString(ScriptFile.serializer(), raw) }.getOrNull()
            ?: return builtIn // broken file: use the built-in script but leave the file alone

        if (custom.version < builtIn.version) {
            // The built-in script changed shape. Keep the old copy as a backup and start from the new one.
            runCatching {
                files.write("net_script.v${custom.version}.backup.json", raw)
                files.write(SCRIPT_FILE, DEFAULT_SCRIPT_JSON)
            }
            return builtIn
        }
        return custom.copy(
            title = custom.title.ifBlank { builtIn.title },
            options = custom.options.ifEmpty { builtIn.options },
            steps = custom.steps.ifEmpty { builtIn.steps },
        )
    }

    fun saveSession(s: NetSession) {
        files.write("nets/${s.id}.json", json.encodeToString(NetSession.serializer(), s))
    }

    fun loadSessions(): List<NetSession> =
        files.list("nets")
            .filter { it.endsWith(".json") }
            .mapNotNull { name ->
                files.read("nets/$name")
                    ?.let { runCatching { json.decodeFromString(NetSession.serializer(), it) }.getOrNull() }
            }
            .sortedByDescending { it.id }

    fun deleteSession(id: String) {
        files.delete("nets/$id.json")
    }
}

private val placeholder = Regex("\\{(\\w+)\\}")

/** Replaces {name} placeholders; unknown placeholders are left as-is so they're visible. */
fun fillScript(template: String, vars: Map<String, String>): String =
    placeholder.replace(template) { m -> vars[m.groupValues[1]] ?: m.value }

object Csv {
    private fun doneText(done: Boolean, at: String): String =
        if (done) "done" + if (at.isNotBlank()) " $at" else "" else "not done"

    private fun cell(v: String): String = "\"" + v.replace("\"", "\"\"") + "\""

    fun build(s: NetSession): String {
        val sb = StringBuilder()
        sb.append("Date,Band,Net control,Time,Category,Callsign,Name,Location,Power,Detail,Handled,Handled by\n")
        s.entries.forEach { e ->
            val handled = listOfNotNull(
                if (e.traffic) "traffic " + doneText(e.trafficDone, e.trafficDoneAt) else null,
                if (e.announcement) "announcement " + doneText(e.announcementDone, e.announcementDoneAt) else null,
            ).joinToString("; ")
            sb.append(
                listOf(
                    s.date, s.band.label, s.ncCallsign, e.time, e.typeLabel,
                    e.callsign, e.name, e.location, e.power.label, e.detail, handled, e.handledBy,
                ).joinToString(",") { cell(it) },
            ).append('\n')
        }
        return sb.toString()
    }
}
