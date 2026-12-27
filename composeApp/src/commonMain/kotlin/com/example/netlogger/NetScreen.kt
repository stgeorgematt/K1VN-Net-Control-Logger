package com.example.netlogger

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** The button that classifies a station, and what it classifies it as. */
private fun actionLabel(category: Category): String = when (category) {
    Category.TRAFFIC -> "Traffic"
    Category.ANNOUNCEMENT -> "Announcement"
    Category.CHECKIN -> "No traffic"
    Category.OFFICIAL -> "Official"
}

/** Official stays available on every check-in step, because officials can check in late. */
private val TYPE_BUTTONS = listOf(Category.TRAFFIC, Category.ANNOUNCEMENT, Category.OFFICIAL, Category.CHECKIN)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NetScreen(c: NetController, session: NetSession) {
    val script = c.script
    val stepIndex = session.stepIndex.coerceIn(0, script.lastIndex)
    val step = script[stepIndex]
    val isFirst = stepIndex == 0
    val isClosing = step.kind == StepKind.CLOSING || stepIndex == script.lastIndex
    var confirmFinish by remember { mutableStateOf(false) }
    var confirmOutstanding by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        c.platform.keepAwake(true)
        onDispose { c.platform.keepAwake(false) }
    }

    val vars = mapOf(
        "callsign" to session.ncCallsign,
        "name" to session.ncName,
        "location" to session.ncLocation,
        "band" to session.band.label,
        "band_spoken" to session.band.spoken,
        "time" to session.scheduledTime,
        "secure_time" to (session.secureTime ?: Stamp.nowHm()),
        "last_callsign" to (session.entries.lastOrNull()?.callsign ?: "[station]"),
        // "those who brought traffic and announcements, " - or just one of them, or nothing at all.
        "thanks_brought" to thanksBrought(session),
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("${stepIndex + 1}/${script.size} \u00b7 ${step.title}", maxLines = 1) },
                actions = { TextButton(onClick = { c.goHome() }) { Text("Home") } },
            )
        },
        bottomBar = {
            Row(
                Modifier.fillMaxWidth().padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = { c.back() },
                    enabled = !isFirst,
                    modifier = Modifier.weight(1f),
                ) { Text("Back") }
                when {
                    isClosing -> Button(
                        onClick = { if (session.unclassified == 0) c.finishNet(false) else confirmFinish = true },
                        modifier = Modifier.weight(1f),
                    ) { Text("Finish net") }

                    step.kind == StepKind.LASTCALL -> Button(
                        onClick = { if (session.outstanding > 0) confirmOutstanding = true else c.next() },
                        modifier = Modifier.weight(1f),
                    ) { Text("Close net") }

                    step.kind == StepKind.HANDLE -> Button(
                        onClick = { if (session.outstanding > 0) confirmOutstanding = true else c.next() },
                        modifier = Modifier.weight(1f),
                    ) { Text("Next") }

                    else -> Button(onClick = { c.next() }, modifier = Modifier.weight(1f)) { Text("Next") }
                }
            }
        },
    ) { inner ->
        Column(
            Modifier
                .padding(inner)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LinearProgressIndicator(
                progress = { (stepIndex + 1f) / script.size },
                modifier = Modifier.fillMaxWidth(),
            )

            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
            ) {
                Text(
                    fillScript(step.text, vars),
                    modifier = Modifier.padding(16.dp),
                    fontSize = 20.sp,
                    lineHeight = 28.sp,
                )
            }

            step.followups.forEach { f ->
                ScriptLine(f.label, fillScript(f.text, vars), key = step.id + f.label)
            }

            if (isClosing) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Secure time: ${session.secureTime ?: "-"}",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { c.refreshSecureTime() }) { Text("Set to now") }
                }
            }

            when (step.kind) {
                StepKind.CHECKINS -> CheckInSection(step, session, c)

                StepKind.HANDLE -> TrafficChecklist(session, c, showWhenEmpty = true)

                StepKind.LASTCALL -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Last call - round ${session.lastCallRounds}",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedButton(onClick = { c.anotherLastCall() }) { Text("Another round") }
                    }
                    CheckInSection(step, session, c)
                    TrafficChecklist(session, c, showWhenEmpty = false)
                }
            }
        }
    }

    if (confirmFinish) {
        AlertDialog(
            onDismissRequest = { confirmFinish = false },
            title = { Text("Stations not classified") },
            text = {
                Text(
                    "${session.unclassified} heard station(s) haven't been marked Traffic, Announcement or " +
                        "No traffic. Mark them as no traffic, or discard them? Tap outside to go back.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmFinish = false
                    c.finishNet(true)
                }) { Text("Mark no traffic") }
            },
            dismissButton = {
                TextButton(onClick = {
                    confirmFinish = false
                    c.finishNet(false)
                }) { Text("Discard them") }
            },
        )
    }

    if (confirmOutstanding) {
        AlertDialog(
            onDismissRequest = { confirmOutstanding = false },
            title = { Text("Not everything is complete") },
            text = {
                Text("${session.outstanding} traffic or announcement item(s) haven't been marked complete. Continue anyway?")
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmOutstanding = false
                    c.next()
                }) { Text("Continue") }
            },
            dismissButton = { TextButton(onClick = { confirmOutstanding = false }) { Text("Stay here") } },
        )
    }
}

/** The part of the closing thank-you about traffic and announcements, left out if there were none. */
private fun thanksBrought(session: NetSession): String {
    val what = listOfNotNull(
        "traffic".takeIf { session.entries.any { it.traffic } },
        "announcements".takeIf { session.entries.any { it.announcement } },
    )
    return if (what.isEmpty()) "" else "those who brought ${what.joinToString(" and ")}, "
}

/** A line of script that is read only sometimes; tap to show it. */
@Composable
private fun ScriptLine(label: String, text: String, key: String) {
    var open by remember(key) { mutableStateOf(false) }
    OutlinedCard(onClick = { open = !open }, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(label, style = MaterialTheme.typography.titleSmall)
            if (open) {
                Text(text, fontSize = 18.sp, lineHeight = 26.sp)
            }
        }
    }
}

// ---- Check-ins ----

/** Listening status, manual entry, and the table of everyone who has checked in. */
@Composable
private fun CheckInSection(step: ScriptStep, session: NetSession, c: NetController) {
    val buttons = TYPE_BUTTONS

    // After a pause with no speech, the check-in being collected is finished; the next one starts a new row.
    LaunchedEffect(c.activity) {
        delay(c.checkInPauseMs)
        c.closeSpoken()
    }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Listening", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (c.micWanted) {
                    OutlinedButton(onClick = { c.setMic(false) }) { Text("Pause listening") }
                } else {
                    Button(onClick = { c.setMic(true) }) { Text("Start listening") }
                }
            }

            val error = c.voiceError
            when {
                error != null -> {
                    Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton(onClick = { c.retryListening() }) { Text("Try again") }
                }
                c.listening -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        if (c.hearing.isBlank()) "Listening..." else "Hearing: ${c.hearing}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (c.listenStatus.isNotBlank()) {
                        Text(c.listenStatus, style = MaterialTheme.typography.bodySmall)
                    }
                    if (c.platform.speech.inputDevices.isNotEmpty()) {
                        // Level meter: it should move when audio arrives. If it stays flat, nothing is coming in.
                        LinearProgressIndicator(progress = { c.level }, modifier = Modifier.fillMaxWidth())
                    }
                }
                !c.micWanted -> Text(
                    "Paused. Press Start listening, or use manual entry.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                else -> Text("Starting...", style = MaterialTheme.typography.bodyMedium)
            }

            if (!c.listening) {
                c.platform.speech.setupNote?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (c.lastHeard.isNotBlank()) {
                Text("Last heard: ${c.lastHeard}", style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    ManualEntry(c)
    CheckInTable(session, buttons, c)
}

/**
 * Type a check-in in by hand. Only the call sign is required; once it is filled in,
 * Traffic, Announcement, both, or No traffic adds the check-in to the table. Official is a check box.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ManualEntry(c: NetController) {
    var callsign by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var power by remember { mutableStateOf(Power.UNSPECIFIED) }
    var official by remember { mutableStateOf(false) }

    fun submit(traffic: Boolean, announcement: Boolean) {
        c.addManual(callsign, name, location, power, notes, traffic, announcement, official)
        official = false
        callsign = ""
        name = ""
        location = ""
        notes = ""
        power = Power.UNSPECIFIED
    }

    val callsignField: @Composable (Modifier) -> Unit = { m ->
        OutlinedTextField(
            value = callsign,
            onValueChange = { callsign = it.uppercase() },
            label = { Text("Call sign") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
            modifier = m,
        )
    }
    val nameField: @Composable (Modifier) -> Unit = { m ->
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Name") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            modifier = m,
        )
    }
    val locationField: @Composable (Modifier) -> Unit = { m ->
        OutlinedTextField(
            value = location,
            onValueChange = { location = it },
            label = { Text("Location") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            modifier = m,
        )
    }
    val notesField: @Composable (Modifier) -> Unit = { m ->
        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            label = { Text("Notes") },
            singleLine = true,
            modifier = m,
        )
    }
    val officialBox: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = official, onCheckedChange = { official = it })
            Text(
                "Official",
                modifier = Modifier.clickable { official = !official }.padding(end = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
    val powerRadios: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            listOf(Power.COMMERCIAL, Power.BATTERY).forEach { option ->
                RadioButton(selected = power == option, onClick = { power = option })
                Text(
                    option.label,
                    modifier = Modifier.clickable { power = option }.padding(end = 12.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Manual entry", style = MaterialTheme.typography.titleMedium)

            // One row on a wide screen; wraps onto a few rows on a phone.
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                if (maxWidth >= 900.dp) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        callsignField(Modifier.weight(0.8f))
                        nameField(Modifier.weight(1f))
                        locationField(Modifier.weight(1.2f))
                        powerRadios()
                        officialBox()
                        notesField(Modifier.weight(1.4f))
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            callsignField(Modifier.weight(1f))
                            nameField(Modifier.weight(1f))
                        }
                        locationField(Modifier.fillMaxWidth())
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            powerRadios()
                            officialBox()
                        }
                        notesField(Modifier.fillMaxWidth())
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val ready = callsign.isNotBlank()
                Button(onClick = { submit(traffic = true, announcement = false) }, enabled = ready) { Text("Traffic") }
                Button(onClick = { submit(traffic = false, announcement = true) }, enabled = ready) { Text("Announcement") }
                Button(onClick = { submit(traffic = true, announcement = true) }, enabled = ready) {
                    Text("Traffic + announcement")
                }
                Button(onClick = { submit(traffic = false, announcement = false) }, enabled = ready) { Text("No traffic") }
            }
        }
    }
}

// Column widths of the check-in table. The table scrolls sideways on a narrow screen.
private val W_TIME = 52.dp
private val W_CALL = 104.dp
private val W_NAME = 120.dp
private val W_LOCATION = 150.dp
private val W_POWER = 132.dp
private val W_NOTES = 190.dp
private val W_REMOVE = 84.dp

private fun statusWidth(buttons: List<Category>) = (buttons.size * 126).dp

/** Everyone who has checked in, newest first. Every cell can be edited. */
@Composable
private fun CheckInTable(session: NetSession, buttons: List<Category>, c: NetController) {
    val rows = session.entries.asReversed()
    if (rows.isEmpty()) {
        Text("No check-ins yet.", style = MaterialTheme.typography.bodyMedium)
        return
    }

    Text("Check-ins (${rows.size})", style = MaterialTheme.typography.titleSmall)
    Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        Column {
            Row(
                Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HeaderCell("Time", W_TIME)
                HeaderCell("Call sign", W_CALL)
                HeaderCell("Name", W_NAME)
                HeaderCell("Location", W_LOCATION)
                HeaderCell("Power", W_POWER)
                HeaderCell("Notes / traffic", W_NOTES)
                HeaderCell("Type (pick any)", statusWidth(buttons))
                HeaderCell("", W_REMOVE)
            }
            HorizontalDivider()
            rows.forEach { e -> key(e.id) { CheckInRow(e, buttons, c) } }
        }
    }
}

@Composable
private fun HeaderCell(text: String, width: androidx.compose.ui.unit.Dp) {
    Text(text, style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(width))
}

@Composable
private fun CheckInRow(e: LogEntry, buttons: List<Category>, c: NetController) {
    val waiting = !e.checkedIn
    Column(
        Modifier
            .background(if (waiting) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f) else Color.Transparent)
            .padding(horizontal = 4.dp, vertical = 4.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(e.time, style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(W_TIME))
            CellField(
                value = e.callsign,
                onChange = { v -> c.updateEntry(e.id) { it.copy(callsign = v.uppercase()) } },
                modifier = Modifier.width(W_CALL),
                capitalization = KeyboardCapitalization.Characters,
            )
            CellField(
                value = e.name,
                onChange = { v -> c.updateEntry(e.id) { it.copy(name = v) } },
                modifier = Modifier.width(W_NAME),
                capitalization = KeyboardCapitalization.Words,
            )
            CellField(
                value = e.location,
                onChange = { v -> c.updateEntry(e.id) { it.copy(location = v) } },
                modifier = Modifier.width(W_LOCATION),
                capitalization = KeyboardCapitalization.Words,
            )
            Row(Modifier.width(W_POWER), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(Power.COMMERCIAL to "Comm", Power.BATTERY to "Batt").forEach { (power, label) ->
                    FilterChip(
                        selected = e.power == power,
                        onClick = {
                            c.updateEntry(e.id) { it.copy(power = if (it.power == power) Power.UNSPECIFIED else power) }
                        },
                        label = { Text(label) },
                    )
                }
            }
            CellField(
                value = e.detail,
                onChange = { v -> c.updateEntry(e.id) { it.copy(detail = v) } },
                modifier = Modifier.width(W_NOTES),
            )
            Row(Modifier.width(statusWidth(buttons)), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                buttons.forEach { category ->
                    FilterChip(
                        selected = e.has(category),
                        onClick = { c.toggleType(e.id, category) },
                        enabled = e.callsign.isNotBlank(),
                        label = { Text(actionLabel(category)) },
                    )
                }
            }
            TextButton(onClick = { c.deleteEntry(e.id) }, modifier = Modifier.width(W_REMOVE)) { Text("Remove") }
        }
        if (waiting && e.transcript.isNotBlank()) {
            Text(
                "Heard: ${e.transcript}  -  choose Traffic, Announcement, Official or No traffic",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        HorizontalDivider(Modifier.padding(top = 4.dp))
    }
}

/** A compact text box for a table cell. */
@Composable
private fun CellField(
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
) {
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(capitalization = capitalization),
        modifier = modifier,
        decorationBox = { inner ->
            Box(
                Modifier
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 10.dp),
            ) { inner() }
        },
    )
}

// ---- Traffic and announcements checklist ----

/** Every traffic and announcement, to be checked off as net control completes each one. */
@Composable
private fun TrafficChecklist(session: NetSession, c: NetController, showWhenEmpty: Boolean) {
    val items = session.workItems
    if (items.isEmpty()) {
        if (showWhenEmpty) {
            Card(Modifier.fillMaxWidth()) {
                Text("No traffic or announcements were logged.", modifier = Modifier.padding(16.dp))
            }
        }
        return
    }

    // Every station that checked in can be named as the one who took the traffic.
    // Net control is always in the list, even for a net started before they were added to the log.
    val netControl = LogEntry(
        id = 0L, time = "", callsign = session.ncCallsign, name = session.ncName, location = session.ncLocation,
    )
    val stations = (listOf(netControl) + session.entries).filter { it.callsign.isNotBlank() }.distinctBy { it.callsign }

    Text(
        "Traffic and announcements: ${items.count { it.done }} of ${items.size} complete",
        style = MaterialTheme.typography.titleMedium,
    )
    // Open items first, in the order the stations checked in; completed ones drop to the bottom.
    (items.filter { !it.done } + items.filter { it.done }).forEach { item ->
        key(item.entry.id, item.kind) { ChecklistItem(item, stations, c) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChecklistItem(item: WorkItem, stations: List<LogEntry>, c: NetController) {
    val e = item.entry
    val isTraffic = item.kind == Category.TRAFFIC
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "${e.callsign} \u00b7 ${item.kind.label}" + if (item.done) " \u00b7 complete ${e.doneAt(item.kind)}" else "",
                style = MaterialTheme.typography.titleSmall,
            )
            val who = listOf(e.name, e.location).filter { it.isNotBlank() }.joinToString(" \u00b7 ")
            if (who.isNotBlank()) Text(who, style = MaterialTheme.typography.bodyMedium)
            if (e.detail.isNotBlank()) Text(e.detail, style = MaterialTheme.typography.bodyMedium)

            if (item.done) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isTraffic && e.handledBy.isNotBlank()) {
                        Text("Handled by ${e.handledBy}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    } else {
                        Box(Modifier.weight(1f))
                    }
                    TextButton(onClick = { c.setItemDone(e.id, item.kind, false) }) { Text("Undo") }
                }
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (isTraffic) HandledByPicker(e, stations, c)
                    Button(onClick = { c.setItemDone(e.id, item.kind, true) }) { Text("Complete") }
                }
            }
        }
    }
}

/** Dropdown of every station that checked in: who took this traffic. */
@Composable
private fun HandledByPicker(e: LogEntry, stations: List<LogEntry>, c: NetController) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }) {
            Text(if (e.handledBy.isBlank()) "Traffic handled by..." else "Traffic handled by ${e.handledBy}")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("(nobody yet)") },
                onClick = {
                    c.setHandledBy(e.id, "")
                    expanded = false
                },
            )
            stations.forEach { s ->
                DropdownMenuItem(
                    text = { Text(listOf(s.callsign, s.name).filter { it.isNotBlank() }.joinToString(" - ")) },
                    onClick = {
                        c.setHandledBy(e.id, s.callsign)
                        expanded = false
                    },
                )
            }
        }
    }
}
