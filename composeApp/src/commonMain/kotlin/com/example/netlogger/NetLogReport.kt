package com.example.netlogger

/** Turns a net into the printable PDF log. */
object NetLogReport {

    fun pdf(s: NetSession): ByteArray {
        val title = s.scriptName.ifBlank { "Net log" }
        val netControl = listOf(s.ncCallsign, s.ncName).filter { it.isNotBlank() }.joinToString(" - ") +
            if (s.ncLocation.isNotBlank()) ", ${s.ncLocation}" else ""

        val traffic = s.entries.count { it.traffic }
        val announcements = s.entries.count { it.announcement }
        val officials = s.entries.count { it.official }

        val rows = s.entries.map { e ->
            listOf(
                e.time,
                e.callsign,
                e.name,
                e.location,
                if (e.power == Power.UNSPECIFIED) "" else e.power.label,
                e.typeLabel,
                e.detail,
                handledText(e),
            )
        }

        return PdfWriter.build(
            PdfTable(
                title = title,
                infoLines = listOf(
                    "${s.band.label} net, ${s.scheduledTime} \u00b7 ${s.date}",
                    "Net control: $netControl",
                    "Secure time: ${s.secureTime ?: "-"}",
                    "Stations logged: ${s.entries.size}   Traffic: $traffic   Announcements: $announcements   Officials: $officials",
                ),
                headers = listOf("Time", "Call sign", "Name", "Location", "Power", "Type", "Notes / traffic", "Handled"),
                widths = listOf(36, 62, 80, 100, 58, 96, 170, 118),
                rows = rows,
                footer = "$title \u00b7 ${s.band.label} ${s.scheduledTime} \u00b7 ${s.date}",
            ),
        )
    }

    /** What happened to a row's traffic and announcement, one line each. */
    private fun handledText(e: LogEntry): String = listOfNotNull(
        if (e.traffic) {
            "Traffic: " + doneText(e.trafficDone, e.trafficDoneAt) +
                if (e.handledBy.isNotBlank()) " by ${e.handledBy}" else ""
        } else null,
        if (e.announcement) "Announcement: " + doneText(e.announcementDone, e.announcementDoneAt) else null,
    ).joinToString("\n")

    private fun doneText(done: Boolean, at: String): String =
        if (done) "done" + if (at.isNotBlank()) " $at" else "" else "not done"
}
