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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.RippleConfiguration
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalView
import android.view.HapticFeedbackConstants
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.platform.LocalConfiguration
import android.content.res.Configuration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.widgetremote.R
import com.widgetremote.app.BoxStatus
import com.widgetremote.app.RemoteController
import com.widgetremote.app.RemoteState
import com.widgetremote.remote.RemoteKey

/** The remote is always the home screen. + opens the connect sheet: Discover (scans by itself) or Enter IP. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(
    controller: RemoteController,
    openConnect: Boolean,
    onAddWidget: () -> Unit,
    theme: ThemeMode,
    onTheme: (ThemeMode) -> Unit,
    remote: RemoteMode,
    onRemote: (RemoteMode) -> Unit,
) {
    val state by controller.state.collectAsState()
    var sheet by rememberSaveable { mutableStateOf(openConnect) }

    // A new pairing closes the sheet.
    var lastBox by remember { mutableStateOf(state.box) }
    LaunchedEffect(state.box) {
        if (state.box != null && state.box != lastBox) sheet = false
        lastBox = state.box
    }

    MetalBackground { Scaffold(
        containerColor = Color.Transparent,
        contentColor = LocalRemote.current.ink,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent, scrolledContainerColor = Color.Transparent,
                    titleContentColor = LocalRemote.current.ink,
                ),
                title = { StatusTitle(state) },
                actions = {
                    Row(Modifier.padding(end = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        RoundKey(R.drawable.ic_add, "Connect to TV", onClick = { sheet = true }, size = 44.dp, iconSize = 24.dp)
                        var menu by remember { mutableStateOf(false) }
                        Box {
                            RoundKey(R.drawable.ic_more, "More", onClick = { menu = true }, size = 44.dp, iconSize = 24.dp)
                            val view = LocalView.current
                            val pick = { action: () -> Unit -> view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); menu = false; action() }
                            val items = MenuDefaults.itemColors(
                                textColor = Color.White, leadingIconColor = Color.White,
                                disabledTextColor = Color.White.copy(alpha = 0.35f), disabledLeadingIconColor = Color.White.copy(alpha = 0.35f),
                            )
                            // A matte-black panel like the remote's keys, white text, a soft white press.
                            CompositionLocalProvider(LocalRippleConfiguration provides RippleConfiguration(color = Color.White)) {
                                DropdownMenu(
                                    expanded = menu, onDismissRequest = { menu = false },
                                    shape = RoundedCornerShape(22.dp), containerColor = KeyBlack, offset = DpOffset(0.dp, 8.dp),
                                    tonalElevation = 0.dp, shadowElevation = 12.dp,
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Add widget") }, colors = items,
                                        leadingIcon = { Icon(painterResource(R.drawable.ic_widgets), null) },
                                        onClick = { pick(onAddWidget) },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Forget box") }, colors = items,
                                        leadingIcon = { Icon(painterResource(R.drawable.ic_delete), null) },
                                        enabled = state.box != null,
                                        onClick = { pick(controller::forget) },
                                    )
                                    HorizontalDivider(Modifier.padding(vertical = 4.dp), color = Color.White.copy(alpha = 0.12f))
                                    Text(
                                        "Remote", Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                                        style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.55f),
                                    )
                                    for (mode in RemoteMode.entries) DropdownMenuItem(
                                        text = { Text(mode.label) }, colors = items,
                                        leadingIcon = {
                                            RadioButton(
                                                selected = mode == remote, onClick = null,
                                                colors = RadioButtonDefaults.colors(selectedColor = Color.White, unselectedColor = Color.White.copy(alpha = 0.55f)),
                                            )
                                        },
                                        onClick = { pick { onRemote(mode) } },
                                    )
                                    HorizontalDivider(Modifier.padding(vertical = 4.dp), color = Color.White.copy(alpha = 0.12f))
                                    Text(
                                        "Theme", Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                                        style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.55f),
                                    )
                                    for (mode in ThemeMode.entries) DropdownMenuItem(
                                        text = { Text(mode.label) }, colors = items,
                                        leadingIcon = {
                                            RadioButton(
                                                selected = mode == theme, onClick = null,
                                                colors = RadioButtonDefaults.colors(selectedColor = Color.White, unselectedColor = Color.White.copy(alpha = 0.55f)),
                                            )
                                        },
                                        onClick = { pick { onTheme(mode) } },
                                    )
                                }
                            }
                        }
                    }
                },
            )
        },
    ) { padding ->
        // Portrait: the remote sits at the bottom, in reach of one thumb. Landscape (two hands): centred.
        // It scrolls only when the screen is too short.
        val bottom = remote == RemoteMode.ONE_HAND && LocalConfiguration.current.orientation != Configuration.ORIENTATION_LANDSCAPE
        Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = if (bottom) Alignment.BottomCenter else Alignment.Center) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = if (bottom) 20.dp else 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (state.status == BoxStatus.OFFLINE) PillButton("Check again", controller::check)
                if (!sheet) state.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                RemoteLayout(onKey = { key -> if (state.box == null) sheet = true else controller.press(key) }, oneHand = remote == RemoteMode.ONE_HAND)
            }
        }
    } }

    if (sheet) {
        ModalBottomSheet(
            onDismissRequest = { sheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = LocalRemote.current.body.first(), // the remote's metal, as on the main screen
            contentColor = LocalRemote.current.ink,
            dragHandle = { BottomSheetDefaults.DragHandle(color = LocalRemote.current.ink.copy(alpha = 0.3f)) },
        ) {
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

// ---- Connect sheet ----

@Composable
private fun ConnectSheet(state: RemoteState, c: RemoteController) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxWidth().heightIn(min = 360.dp).padding(bottom = 24.dp)) {
        Text("Connect to TV", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp))
        Spacer(Modifier.height(12.dp))
        ToggleTabs(listOf("Discover", "Enter IP"), tab, { tab = it }, Modifier.padding(horizontal = 24.dp))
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
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            headlineContent = { Text("Jio set-top box") },
            supportingContent = { Text(if (current) "$ip · connected" else ip) },
            leadingContent = { Icon(painterResource(R.drawable.ic_tv), null) },
            trailingContent = {
                if (!current) PillButton("Pair", { c.pair(ip) }, enabled = state.pairingIp == null)
            },
        )
    }
    if (!state.scanning) PillButton("Scan again", c::scan, enabled = state.pairingIp == null)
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
    PillButton("Pair", { c.pair(ip) }, Modifier.fillMaxWidth(), enabled = state.pairingIp == null && ip.isNotBlank())
}
