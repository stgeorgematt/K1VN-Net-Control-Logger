package com.example.netlogger

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp

@Composable
private fun NoticeBar(c: NetController) {
    c.notice?.let { message ->
        Card(Modifier.fillMaxWidth()) {
            Row(
                Modifier.padding(start = 16.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(message, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = { c.notice = null }) { Text("OK") }
            }
        }
    }
}

@Composable
private fun InputChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = onClick)
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun SetupScreen(c: NetController) {
    val initial = c.settings
    var audio by remember { mutableStateOf(initial.audioInput) }
    var autoListen by remember { mutableStateOf(initial.autoListen) }
    val devices = c.platform.speech.inputDevices

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Net control's call sign, name and location are entered when you start each net.",
            style = MaterialTheme.typography.bodyMedium,
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Listen for check-ins automatically", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Starts listening on the steps that take check-ins. You can pause it during a net.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Switch(checked = autoListen, onCheckedChange = { autoListen = it })
        }

        if (devices.isNotEmpty()) {
            Text("Audio input for voice capture", style = MaterialTheme.typography.titleMedium)
            Text(
                "Pick your microphone, or the sound-card input that carries the radio's receive audio.",
                style = MaterialTheme.typography.bodySmall,
            )
            InputChoice("System default", audio.isBlank()) { audio = "" }
            devices.forEach { d -> InputChoice(d, audio == d) { audio = d } }
        }

        c.platform.speech.setupNote?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        Text(c.platform.dataHint, style = MaterialTheme.typography.bodySmall)

        Button(
            onClick = { c.saveSettings(Settings(audio, autoListen)) },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Save") }
        TextButton(onClick = { c.cancelSettings() }, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
    }
}

/** "WMA Emergency Net \u00b7 2m 9:00" (nets saved before scripts had names show just the band and time). */
private fun netTitle(s: NetSession): String =
    listOf(s.scriptName, "${s.band.label} ${s.scheduledTime}".trim()).filter { it.isNotBlank() }.joinToString(" \u00b7 ")

private fun netControlText(s: NetSession): String =
    listOf(s.ncCallsign, s.ncName).filter { it.isNotBlank() }.joinToString(" - ")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(c: NetController) {
    var confirmDelete by remember { mutableStateOf<NetSession?>(null) }
    val inProgress = c.sessions.firstOrNull { !it.finished }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Net Control Logger", style = MaterialTheme.typography.headlineSmall)
        NoticeBar(c)

        if (inProgress != null) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Net in progress", style = MaterialTheme.typography.titleMedium)
                    Text(netTitle(inProgress), style = MaterialTheme.typography.titleSmall)
                    Text("Net control: ${netControlText(inProgress)}")
                    Text("${inProgress.date} \u00b7 ${inProgress.entries.size} logged")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button(onClick = { c.resume(inProgress.id) }, modifier = Modifier.weight(1f)) {
                            Text("Resume net")
                        }
                        OutlinedButton(onClick = { confirmDelete = inProgress }) { Text("Delete") }
                    }
                }
            }
        }

        Button(onClick = { c.showStartNet() }, modifier = Modifier.fillMaxWidth()) { Text("Start a new net") }

        val finished = c.sessions.filter { it.finished }
        if (finished.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text("Past nets", style = MaterialTheme.typography.titleMedium)
            finished.forEach { s ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(netTitle(s), style = MaterialTheme.typography.titleSmall)
                        Text("Net control: ${netControlText(s)}")
                        Text(s.date)
                        Text("${s.entries.size} entries \u00b7 secure ${s.secureTime ?: "-"}")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { c.exportPdf(s) }) { Text("Export PDF") }
                            OutlinedButton(onClick = { c.export(s) }) { Text("Export CSV") }
                            TextButton(onClick = { confirmDelete = s }) { Text("Delete") }
                        }
                    }
                }
            }
        }

        TextButton(onClick = { c.showSettings() }, modifier = Modifier.fillMaxWidth()) { Text("Settings") }
    }

    confirmDelete?.let { s ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete this net log?") },
            text = { Text("${netTitle(s)}, ${s.date}, will be removed from this device.") },
            confirmButton = {
                TextButton(onClick = {
                    c.deleteSession(s.id)
                    confirmDelete = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Keep") } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StartNetScreen(c: NetController) {
    val last = c.lastNetControl
    var scriptChosen by remember { mutableStateOf(false) }
    var option by remember { mutableStateOf<NetOption?>(null) }
    var callsign by remember { mutableStateOf(last?.ncCallsign.orEmpty()) }
    var name by remember { mutableStateOf(last?.ncName.orEmpty()) }
    var qth by remember { mutableStateOf(last?.ncLocation.orEmpty()) }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Start a net", style = MaterialTheme.typography.headlineSmall)

        Text("Script", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = scriptChosen,
                onClick = { scriptChosen = true },
                label = { Text(c.scriptTitle) },
            )
        }

        if (scriptChosen) {
            Text("Net control station", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = callsign,
                onValueChange = { callsign = it.uppercase() },
                label = { Text("Call sign") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Name") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = qth,
                onValueChange = { qth = it },
                label = { Text("QTH (location)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth(),
            )

            Text("Which net?", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                c.netOptions.forEach { o ->
                    FilterChip(selected = option == o, onClick = { option = o }, label = { Text(o.label) })
                }
            }
        }

        val chosen = option
        Button(
            onClick = { if (chosen != null) c.startNet(chosen, callsign, name, qth) },
            enabled = scriptChosen && chosen != null &&
                callsign.isNotBlank() && name.isNotBlank() && qth.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Begin net") }
        TextButton(onClick = { c.goHome() }, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
    }
}

@Composable
fun DoneScreen(c: NetController, session: NetSession) {
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Net secure", style = MaterialTheme.typography.headlineSmall)
        Text("${session.date} \u00b7 ${session.band.label} \u00b7 secure at ${session.secureTime ?: "-"}")
        NoticeBar(c)

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Category.entries.forEach { cat ->
                    Text("${cat.label}: ${session.entries.count { it.has(cat) }}")
                }
                Text("Total: ${session.entries.size}", style = MaterialTheme.typography.titleSmall)
            }
        }

        Button(onClick = { c.exportPdf(session) }, modifier = Modifier.fillMaxWidth()) { Text("Export PDF net log") }
        OutlinedButton(onClick = { c.export(session) }, modifier = Modifier.fillMaxWidth()) { Text("Export CSV") }
        OutlinedButton(onClick = { c.goHome() }, modifier = Modifier.fillMaxWidth()) { Text("Back to home") }
    }
}
