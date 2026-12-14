package com.widgetremote.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.widgetremote.app.BoxStatus
import com.widgetremote.app.RemoteController
import com.widgetremote.app.RemoteState
import com.widgetremote.remote.RemoteKey

@Composable
fun App(controller: RemoteController, onAddWidget: () -> Unit) {
    val state by controller.state.collectAsState()
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.safeDrawingPadding().padding(20.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("WidgetRemote", style = MaterialTheme.typography.headlineSmall)
            if (state.box == null) ConnectScreen(state, controller) else RemoteScreen(state, controller, onAddWidget)
            state.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
}

/** Find a box on the Wi‑Fi and pair with it. A code flashes on the TV; nothing to type. */
@Composable
private fun ConnectScreen(state: RemoteState, c: RemoteController) {
    Text("Connect the phone and the Jio set-top box to the same Wi‑Fi, then scan.")
    Button(onClick = c::scan, enabled = !state.scanning && state.pairingIp == null) {
        Text(if (state.scanning) "Scanning…" else "Scan for boxes")
    }
    if (state.scanning) CircularProgressIndicator()
    for (ip in state.found) {
        OutlinedButton(onClick = { c.pair(ip) }, enabled = state.pairingIp == null, modifier = Modifier.fillMaxWidth()) {
            Text(if (ip == state.pairingIp) "Pairing with $ip… a code flashes on the TV" else "Jio box · $ip · tap to pair")
        }
    }
    Spacer(Modifier.height(8.dp))
    var ip by remember { mutableStateOf("") }
    Text("Or enter the box’s IP address", style = MaterialTheme.typography.titleSmall)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(ip, { ip = it }, Modifier.weight(1f), placeholder = { Text("192.168.1.54") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        Button(onClick = { c.pair(ip) }, enabled = state.pairingIp == null && ip.isNotBlank()) { Text("Pair") }
    }
    if (state.pairingIp != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CircularProgressIndicator(Modifier.size(20.dp)); Text("Pairing with ${state.pairingIp}…")
    }
}

@Composable
private fun RemoteScreen(state: RemoteState, c: RemoteController, onAddWidget: () -> Unit) {
    val box = state.box ?: return
    val status = when (state.status) {
        BoxStatus.ONLINE -> "Connected · Jio box ${box.ip}"
        BoxStatus.CHECKING -> "Checking Jio box ${box.ip}…"
        BoxStatus.OFFLINE -> "Jio box ${box.ip} isn’t answering"
        BoxStatus.NONE -> ""
    }
    Text(status, style = MaterialTheme.typography.titleMedium)
    if (state.status == BoxStatus.OFFLINE) OutlinedButton(onClick = c::check) { Text("Check again") }

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        KeyRow(c, RemoteKey.POWER to "Power")
        KeyRow(c, RemoteKey.UP to "▲")
        KeyRow(c, RemoteKey.LEFT to "◀", RemoteKey.OK to "OK", RemoteKey.RIGHT to "▶")
        KeyRow(c, RemoteKey.DOWN to "▼")
        KeyRow(c, RemoteKey.BACK to "Back", RemoteKey.HOME to "Home", RemoteKey.PLAY_PAUSE to "⏯")
        KeyRow(c, RemoteKey.VOL_DOWN to "Vol −", RemoteKey.MUTE to "Mute", RemoteKey.VOL_UP to "Vol +")
    }

    Spacer(Modifier.height(8.dp))
    Button(onClick = onAddWidget, modifier = Modifier.fillMaxWidth()) { Text("Add remote widget to home screen") }
    TextButton(onClick = c::forget) { Text("Forget this box") }
}

@Composable
private fun KeyRow(c: RemoteController, vararg keys: Pair<RemoteKey, String>) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((key, label) in keys) FilledTonalButton(onClick = { c.press(key) }, modifier = Modifier.size(width = 92.dp, height = 56.dp)) {
            Text(label)
        }
    }
}
