package com.widgetremote.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.widgetremote.R
import com.widgetremote.app.BoxStatus
import com.widgetremote.app.RemoteController
import com.widgetremote.app.RemoteState
import com.widgetremote.remote.RemoteKey

/** The remote is always the home screen. + opens the connect sheet: Discover (scans by itself) or Enter IP. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(controller: RemoteController, openConnect: Boolean, onAddWidget: () -> Unit) {
    val state by controller.state.collectAsState()
    var sheet by rememberSaveable { mutableStateOf(openConnect) }

    // A new pairing closes the sheet.
    var lastBox by remember { mutableStateOf(state.box) }
    LaunchedEffect(state.box) {
        if (state.box != null && state.box != lastBox) sheet = false
        lastBox = state.box
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { StatusTitle(state) },
                actions = {
                    IconButton(onClick = { sheet = true }) {
                        Icon(painterResource(R.drawable.ic_add), contentDescription = "Connect a box")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (state.status == BoxStatus.OFFLINE) {
                OutlinedButton(onClick = controller::check) { Text("Box not answering · check again") }
            }
            if (!sheet) state.message?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 8.dp)) }
            Spacer(Modifier.height(16.dp))
            Remote(onKey = { key -> if (state.box == null) sheet = true else controller.press(key) })
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onAddWidget) { Text("Add widget") }
                if (state.box != null) TextButton(onClick = controller::forget) { Text("Forget box") }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (sheet) {
        ModalBottomSheet(onDismissRequest = { sheet = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            ConnectSheet(state, controller)
        }
    }
}

@Composable
private fun StatusTitle(state: RemoteState) {
    val box = state.box
    val (dot, text) = when {
        box == null -> MaterialTheme.colorScheme.outline to "Not connected"
        state.status == BoxStatus.ONLINE -> Color(0xFF4CAF50) to "Jio box · ${box.ip}"
        state.status == BoxStatus.OFFLINE -> MaterialTheme.colorScheme.error to "Jio box · not answering"
        else -> MaterialTheme.colorScheme.outline to "Jio box · checking…"
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
        Spacer(Modifier.size(10.dp))
        Text(text, style = MaterialTheme.typography.titleMedium)
    }
}

// ---- Remote ----

@Composable
private fun Remote(onKey: (RemoteKey) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Key(RemoteKey.POWER, onKey, container = MaterialTheme.colorScheme.errorContainer)
            Key(RemoteKey.MUTE, onKey)
        }
        DPad(onKey)
        Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Key(RemoteKey.BACK, onKey); Key(RemoteKey.HOME, onKey); Key(RemoteKey.PLAY_PAUSE, onKey)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(28.dp), verticalAlignment = Alignment.CenterVertically) {
            Key(RemoteKey.VOL_DOWN, onKey)
            Text("Volume", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Key(RemoteKey.VOL_UP, onKey)
        }
    }
}

@Composable
private fun DPad(onKey: (RemoteKey) -> Unit) {
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.size(260.dp)) {
        Box {
            Arrow(RemoteKey.UP, onKey, Modifier.align(Alignment.TopCenter).padding(top = 6.dp))
            Arrow(RemoteKey.DOWN, onKey, Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp))
            Arrow(RemoteKey.LEFT, onKey, Modifier.align(Alignment.CenterStart).padding(start = 6.dp))
            Arrow(RemoteKey.RIGHT, onKey, Modifier.align(Alignment.CenterEnd).padding(end = 6.dp))
            FilledIconButton(
                onClick = { onKey(RemoteKey.OK) },
                modifier = Modifier.align(Alignment.Center).size(100.dp),
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.primary),
            ) { Text("OK", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun Arrow(key: RemoteKey, onKey: (RemoteKey) -> Unit, modifier: Modifier) {
    IconButton(onClick = { onKey(key) }, modifier = modifier.size(72.dp)) {
        Icon(painterResource(key.icon()!!), key.label(), Modifier.size(40.dp))
    }
}

@Composable
private fun Key(key: RemoteKey, onKey: (RemoteKey) -> Unit, size: Dp = 64.dp, container: Color = MaterialTheme.colorScheme.secondaryContainer) {
    FilledIconButton(
        onClick = { onKey(key) },
        modifier = Modifier.size(size),
        colors = IconButtonDefaults.filledIconButtonColors(containerColor = container),
    ) { Icon(painterResource(key.icon()!!), key.label(), Modifier.size(28.dp)) }
}

// ---- Connect sheet ----

@Composable
private fun ConnectSheet(state: RemoteState, c: RemoteController) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxWidth().heightIn(min = 360.dp).padding(bottom = 24.dp)) {
        Text("Connect a Jio box", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp))
        Spacer(Modifier.height(12.dp))
        TabRow(selectedTabIndex = tab) {
            Tab(tab == 0, onClick = { tab = 0 }, text = { Text("Discover") })
            Tab(tab == 1, onClick = { tab = 1 }, text = { Text("Enter IP") })
        }
        Column(Modifier.padding(horizontal = 24.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (tab == 0) DiscoverTab(state, c) else IpTab(state, c)
            if (state.pairingIp != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                Text("Pairing with ${state.pairingIp}… a code flashes on the TV")
            }
            state.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun DiscoverTab(state: RemoteState, c: RemoteController) {
    LaunchedEffect(Unit) { c.scan() } // opening the tab scans
    if (state.scanning) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        Text("Looking for boxes on this Wi‑Fi…")
    }
    for (ip in state.found) {
        val current = ip == state.box?.ip
        ListItem(
            headlineContent = { Text("Jio set-top box") },
            supportingContent = { Text(if (current) "$ip · connected" else ip) },
            leadingContent = { Icon(painterResource(R.drawable.ic_tv), null) },
            trailingContent = {
                if (!current) Button(onClick = { c.pair(ip) }, enabled = state.pairingIp == null) { Text("Pair") }
            },
        )
    }
    if (!state.scanning) OutlinedButton(onClick = c::scan, enabled = state.pairingIp == null) { Text("Scan again") }
}

@Composable
private fun IpTab(state: RemoteState, c: RemoteController) {
    var ip by rememberSaveable { mutableStateOf("") }
    Text("Find it on the box: Settings → Network → Wi‑Fi.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    OutlinedTextField(
        ip, { ip = it }, Modifier.fillMaxWidth(),
        label = { Text("Box IP address") }, placeholder = { Text("192.168.1.54") }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { c.pair(ip) }),
    )
    Button(onClick = { c.pair(ip) }, enabled = state.pairingIp == null && ip.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("Pair") }
}
