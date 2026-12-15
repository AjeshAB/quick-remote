package com.widgetremote.ui

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.rotate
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
import androidx.compose.ui.platform.LocalContext
import android.content.res.Configuration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.widgetremote.R
import com.widgetremote.tile.ShortcutActivity
import com.widgetremote.tile.requestRemoteTile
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
    var more by rememberSaveable { mutableStateOf(false) }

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
                        RoundKey(R.drawable.ic_add, "Connect to TV", onClick = { sheet = true }, size = 48.dp, iconSize = 24.dp)
                        RoundKey(R.drawable.ic_more, "Settings", onClick = { more = true }, size = 48.dp, iconSize = 24.dp)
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
                if (!sheet) state.message?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.error) }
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

    if (more) {
        ModalBottomSheet(
            onDismissRequest = { more = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = LocalRemote.current.body.first(),
            contentColor = LocalRemote.current.ink,
            dragHandle = { BottomSheetDefaults.DragHandle(color = LocalRemote.current.ink.copy(alpha = 0.3f)) },
        ) {
            MoreSheet(
                hasBox = state.box != null,
                onAddWidget = { more = false; onAddWidget() },
                onForget = { more = false; controller.forget() },
                remote = remote, onRemote = onRemote,
                theme = theme, onTheme = onTheme,
            )
        }
    }
}

// ---- More sheet (⋮) ----

/** Widget and box actions, the remote layout and theme as toggle tabs, and the app's version at the bottom. */
@Composable
private fun MoreSheet(
    hasBox: Boolean,
    onAddWidget: () -> Unit,
    onForget: () -> Unit,
    remote: RemoteMode,
    onRemote: (RemoteMode) -> Unit,
    theme: ThemeMode,
    onTheme: (ThemeMode) -> Unit,
) {
    val ink = LocalRemote.current.ink
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 16.dp)) {
        Text("Settings", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PillButton("Add widget", onAddWidget, Modifier.weight(1f), icon = R.drawable.ic_widgets)
            PillButton("Forget box", onForget, Modifier.weight(1f), icon = R.drawable.ic_delete, enabled = hasBox)
        }
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            val context = LocalContext.current
            Spacer(Modifier.height(12.dp))
            PillButton("Add to Quick Settings", { requestRemoteTile(context) }, Modifier.fillMaxWidth(), icon = R.drawable.ic_tv)
        }
        Spacer(Modifier.height(24.dp))
        SectionLabel("Quick Remote in app list")
        QuickRemoteToggle()
        Spacer(Modifier.height(20.dp))
        SectionLabel("Remote")
        ToggleTabs(RemoteMode.entries.map { it.label }, remote.ordinal, { onRemote(RemoteMode.entries[it]) })
        Spacer(Modifier.height(20.dp))
        SectionLabel("Theme")
        ToggleTabs(listOf("System", "Light", "Dark"), theme.ordinal, { onTheme(ThemeMode.entries[it]) })
        Spacer(Modifier.height(32.dp))
        Text(
            "WidgetRemote ${appVersion()}", Modifier.align(Alignment.CenterHorizontally),
            style = MaterialTheme.typography.bodySmall, color = ink.copy(alpha = 0.5f),
        )
    }
}

/**
 * Shows or hides the "Quick Remote" app-list entry. Gestures that open an app (One UI side button double press,
 * Pixel Quick Tap, back-tap tools) can then open the mini remote.
 */
@Composable
private fun QuickRemoteToggle() {
    val context = LocalContext.current
    var shown by remember { mutableStateOf(ShortcutActivity.quickRemoteShown(context)) }
    ToggleTabs(listOf("Off", "On"), if (shown) 1 else 0, { shown = it == 1; ShortcutActivity.showQuickRemote(context, shown) })
    Text(
        "Pick “Quick Remote” for a double press of the side button or a back double-tap to open the mini remote.",
        Modifier.padding(start = 4.dp, top = 6.dp),
        style = MaterialTheme.typography.bodySmall, color = LocalRemote.current.ink.copy(alpha = 0.6f),
    )
}

@Composable
private fun SectionLabel(text: String) = Text(
    text, Modifier.padding(start = 4.dp, bottom = 8.dp).semantics { heading() },
    style = MaterialTheme.typography.labelLarge, color = LocalRemote.current.ink.copy(alpha = 0.6f),
)

/** "v0.1.0 (1)", from the installed package. */
@Composable
private fun appVersion(): String {
    val context = LocalContext.current
    return remember {
        runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            "v${info.versionName} (${info.longVersionCode})"
        }.getOrDefault("")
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
    // Read as one item, and spoken again whenever it changes (connected, not answering…).
    Row(
        Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite; contentDescription = "Status: $text" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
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
        Text("Connect to TV", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp).semantics { heading() })
        Spacer(Modifier.height(12.dp))
        ToggleTabs(listOf("Discover", "Enter IP"), tab, { tab = it }, Modifier.padding(horizontal = 24.dp))
        Column(Modifier.padding(horizontal = 24.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (tab == 0) DiscoverTab(state, c, onEnterIp = { tab = 1 }) else IpTab(state, c)
            // On Discover, a box's card shows its own pairing; the note is for an address typed in.
            if (state.pairingIp != null && (tab == 1 || state.pairingIp !in state.found)) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                Text("Pairing with ${state.pairingIp}… a code flashes on the TV")
            }
            state.message?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun DiscoverTab(state: RemoteState, c: RemoteController, onEnterIp: () -> Unit) {
    LaunchedEffect(Unit) { c.scan() } // opening the tab scans
    val ink = LocalRemote.current.ink
    val busy = state.scanning || state.pairingIp != null
    Column(Modifier.fillMaxWidth().animateContentSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Header: what was found, and a refresh key that spins while searching.
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                val n = state.found.size
                Text(
                    when { state.scanning -> "Searching this Wi‑Fi…"; n == 0 -> "No boxes found"; n == 1 -> "1 box on this Wi‑Fi"; else -> "$n boxes on this Wi‑Fi" },
                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                )
                Text(
                    if (state.scanning) "This takes a few seconds" else "The phone and the box must share the Wi‑Fi",
                    style = MaterialTheme.typography.bodySmall, color = ink.copy(alpha = 0.6f),
                )
            }
            RefreshKey(spinning = state.scanning, onClick = { if (!busy) c.scan() })
        }
        for (ip in state.found) BoxCard(
            ip = ip,
            current = ip == state.box?.ip,
            pairing = ip == state.pairingIp,
            canPair = state.pairingIp == null,
            onPair = { c.pair(ip) },
        )
        if (!state.scanning && state.found.isEmpty()) EmptyFound(onEnterIp)
    }
}

/** A round black key with the refresh arrow; it turns while [spinning]. */
@Composable
private fun RefreshKey(spinning: Boolean, onClick: () -> Unit) {
    val turn = rememberInfiniteTransition(label = "refresh")
    val angle by turn.animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "angle")
    KeySurface(onClick, CircleShape, Modifier.size(48.dp)) {
        Icon(painterResource(R.drawable.ic_refresh), "Search again", Modifier.size(22.dp).rotate(if (spinning) angle else 0f))
    }
}

/** One box found: a TV badge, its name and address, and Pair / pairing / Connected at the right. */
@Composable
private fun BoxCard(ip: String, current: Boolean, pairing: Boolean, canPair: Boolean, onPair: () -> Unit) {
    val ink = LocalRemote.current.ink
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(ink.copy(alpha = 0.06f)).padding(10.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(KeyBlack), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_tv), null, Modifier.size(22.dp), tint = Color.White)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Jio set-top box", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(ip, style = MaterialTheme.typography.bodySmall, color = ink.copy(alpha = 0.6f))
        }
        when {
            current -> Row(
                Modifier.clip(RoundedCornerShape(50)).background(Color(0x2234C759)).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFF34C759)))
                Spacer(Modifier.width(6.dp))
                Text("Connected", style = MaterialTheme.typography.labelLarge, color = Color(0xFF1E8E3E))
            }
            pairing -> Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp, color = ink)
            }
            else -> PillButton("Pair", onPair, enabled = canPair)
        }
    }
}

/** Nothing found: say why it might be, and offer typing the address. */
@Composable
private fun EmptyFound(onEnterIp: () -> Unit) {
    val ink = LocalRemote.current.ink
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(ink.copy(alpha = 0.06f)).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(painterResource(R.drawable.ic_tv), null, Modifier.size(36.dp), tint = ink.copy(alpha = 0.35f))
        Spacer(Modifier.height(8.dp))
        Text("Is the box on and on this Wi‑Fi?", style = MaterialTheme.typography.bodyMedium, color = ink.copy(alpha = 0.7f))
        Spacer(Modifier.height(14.dp))
        PillButton("Enter IP instead", onEnterIp)
    }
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
