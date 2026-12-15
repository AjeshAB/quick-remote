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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import android.content.res.Configuration
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import androidx.compose.foundation.clickable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.em
import com.widgetremote.R
import com.widgetremote.tile.ShortcutActivity
import com.widgetremote.tile.requestRemoteTile
import com.widgetremote.app.BoxStatus
import com.widgetremote.app.Found
import com.widgetremote.app.Pairing
import com.widgetremote.store.DeviceKind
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

    // A new pairing (or picking a paired TV in the list) closes the sheet.
    var lastId by remember { mutableStateOf(state.device?.id) }
    LaunchedEffect(state.device?.id) {
        if (state.device != null && state.device?.id != lastId) sheet = false
        lastId = state.device?.id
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
                title = { StatusTitle(state, controller, onConnect = { sheet = true }) },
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
                RemoteLayout(onKey = { key -> if (state.device == null) sheet = true else controller.press(key) }, oneHand = remote == RemoteMode.ONE_HAND)
            }
        }
    } }

    if (sheet) {
        ModalBottomSheet(
            onDismissRequest = { sheet = false; if (state.pairing != null) controller.cancelPairing() },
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
                state = state,
                onAddWidget = { more = false; onAddWidget() },
                onForget = { controller.forget(it) },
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
    state: RemoteState,
    onAddWidget: () -> Unit,
    onForget: (String) -> Unit,
    remote: RemoteMode,
    onRemote: (RemoteMode) -> Unit,
    theme: ThemeMode,
    onTheme: (ThemeMode) -> Unit,
) {
    val ink = LocalRemote.current.ink
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 16.dp)) {
        Text("Settings", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(16.dp))
        PillButton("Add widget", onAddWidget, Modifier.fillMaxWidth(), icon = R.drawable.ic_widgets)
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            val context = LocalContext.current
            Spacer(Modifier.height(12.dp))
            PillButton("Add to Quick Settings", { requestRemoteTile(context) }, Modifier.fillMaxWidth(), icon = R.drawable.ic_tv)
        }
        if (state.devices.isNotEmpty()) {
            Spacer(Modifier.height(24.dp))
            SectionLabel("Your TVs")
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (d in state.devices) Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(ink.copy(alpha = 0.06f)).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                        Text(d.name + if (d.id == state.device?.id) " · in use" else "", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text("${d.kind.label} · ${d.host}", style = MaterialTheme.typography.bodySmall, color = ink.copy(alpha = 0.6f))
                    }
                    PillButton("Forget", { onForget(d.id) }, icon = R.drawable.ic_delete)
                }
            }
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

/** The active TV and how it is. Tapping it lists the paired TVs to switch between, and connecting another. */
@Composable
private fun StatusTitle(state: RemoteState, c: RemoteController, onConnect: () -> Unit) {
    val (light, text) = statusLine(state)
    val dot = when (light) { Light.ON -> Color(0xFF4CAF50); Light.ERROR -> MaterialTheme.colorScheme.error; Light.OFF -> MaterialTheme.colorScheme.outline }
    var open by remember { mutableStateOf(false) }
    val ink = LocalRemote.current.ink
    Box {
        // Read as one item, and spoken again whenever it changes (connected, not answering…).
        Row(
            Modifier.clip(RoundedCornerShape(50)).clickable(enabled = state.device != null, onClickLabel = "Switch TV") { open = true }
                .padding(vertical = 8.dp, horizontal = 4.dp)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite; contentDescription = "Status: $text" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
            Spacer(Modifier.size(10.dp))
            Text(text, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            if (state.device != null) Icon(painterResource(R.drawable.ic_expand), null, Modifier.size(20.dp), tint = ink.copy(alpha = 0.6f))
        }
        DropdownMenu(open, { open = false }, containerColor = LocalRemote.current.body.first(), shape = RoundedCornerShape(20.dp)) {
            for (d in state.devices) DropdownMenuItem(
                text = {
                    Column {
                        Text(d.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(d.kind.label, style = MaterialTheme.typography.bodySmall, color = ink.copy(alpha = 0.6f))
                    }
                },
                leadingIcon = {
                    Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                        if (d.id == state.device?.id) Icon(painterResource(R.drawable.ic_check), "In use", Modifier.size(20.dp), tint = Color(0xFF34C759))
                    }
                },
                onClick = { open = false; c.select(d.id) },
                modifier = Modifier.semantics { selected = d.id == state.device?.id },
            )
            HorizontalDivider(color = ink.copy(alpha = 0.1f))
            DropdownMenuItem(
                text = { Text("Connect another TV", style = MaterialTheme.typography.titleSmall) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_add), null, Modifier.size(24.dp)) },
                onClick = { open = false; onConnect() },
            )
        }
    }
}

// ---- Connect sheet ----

@Composable
private fun ConnectSheet(state: RemoteState, c: RemoteController) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    // Searches when the sheet opens and every 30 s while it is open; switching tabs doesn't restart it.
    LaunchedEffect(Unit) {
        while (true) { c.scan(); delay(30_000) }
    }
    Column(Modifier.fillMaxWidth().heightIn(min = 360.dp).padding(bottom = 24.dp)) {
        Text("Connect to TV", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp).semantics { heading() })
        Spacer(Modifier.height(12.dp))
        val pairing = state.pairing
        if (pairing?.needsCode == true) {
            // An Android TV is showing its code: only the code entry, until it pairs or is cancelled.
            Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) { CodeEntry(pairing, c) }
            return@Column
        }
        ToggleTabs(listOf("Discover", "Enter IP"), tab, { tab = it }, Modifier.padding(horizontal = 24.dp))
        Column(Modifier.padding(horizontal = 24.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (tab == 0) DiscoverTab(state, c, onEnterIp = { tab = 1 }) else IpTab(state, c)
            // On Discover, a TV's card shows its own pairing; the note is for an address typed in.
            if (pairing != null && (tab == 1 || state.found.none { it.host == pairing.target.host })) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                Text("Pairing with ${pairing.target.host}…")
            }
            state.message?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun DiscoverTab(state: RemoteState, c: RemoteController, onEnterIp: () -> Unit) {
    val ink = LocalRemote.current.ink
    val busy = state.scanning || state.pairing != null
    Column(Modifier.fillMaxWidth().animateContentSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Header: what was found, and a refresh key that spins while searching.
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                val n = state.found.size
                Text(
                    when { state.scanning && n == 0 -> "Searching this Wi‑Fi…"; n == 0 -> "No TVs found"; n == 1 -> "1 TV on this Wi‑Fi"; else -> "$n TVs on this Wi‑Fi" },
                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                )
                Text(
                    if (state.scanning) (if (n == 0) "This takes a few seconds" else "Looking for more…") else "Google TV, Android TV and Jio boxes on this Wi‑Fi",
                    style = MaterialTheme.typography.bodySmall, color = ink.copy(alpha = 0.6f),
                )
            }
            RefreshKey(spinning = state.scanning, onClick = { if (!busy) c.scan() })
        }
        for (f in state.found) {
            val saved = state.devices.firstOrNull { it.kind == f.kind && it.host == f.host }
            BoxCard(
                found = f,
                current = saved != null && saved.id == state.device?.id,
                paired = saved != null,
                pairing = state.pairing?.target?.host == f.host,
                canPair = state.pairing == null,
                onPair = { if (saved != null) c.select(saved.id) else c.pair(f) },
            )
        }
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

/** One TV found: a badge, its name, kind and address, and Pair / Use / pairing / Connected at the right. */
@Composable
private fun BoxCard(found: Found, current: Boolean, paired: Boolean, pairing: Boolean, canPair: Boolean, onPair: () -> Unit) {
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
            Text(if (found.kind == DeviceKind.JIO) "Jio set-top box" else found.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
                (if (found.kind == DeviceKind.JIO) "" else "Google TV · ") + found.host,
                style = MaterialTheme.typography.bodySmall, color = ink.copy(alpha = 0.6f),
            )
        }
        when {
            current -> Row(
                Modifier.clip(RoundedCornerShape(50)).background(if (darkInk(ink)) Color(0x2234C759) else Color(0x3830D158)).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFF34C759)))
                Spacer(Modifier.width(6.dp))
                Text("Connected", style = MaterialTheme.typography.labelLarge, color = if (darkInk(ink)) Color(0xFF1E8E3E) else Color(0xFF30D158))
            }
            pairing -> Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp, color = ink)
            }
            else -> PillButton(if (paired) "Use" else "Pair", onPair, enabled = canPair)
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
        Text("Is the TV on and on this Wi‑Fi?", style = MaterialTheme.typography.bodyMedium, color = ink.copy(alpha = 0.7f))
        Spacer(Modifier.height(14.dp))
        PillButton("Enter IP instead", onEnterIp)
    }
}

@Composable
private fun IpTab(state: RemoteState, c: RemoteController) {
    var ip by rememberSaveable { mutableStateOf("") }
    Text(
        "Google TV: Settings → Network & Internet → your Wi‑Fi. Jio box: Settings → Network → Wi‑Fi.",
        color = LocalRemote.current.ink.copy(alpha = 0.7f),
    )
    OutlinedTextField(
        ip, { ip = it }, Modifier.fillMaxWidth(),
        label = { Text("TV IP address") }, placeholder = { Text("192.168.1.54") }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { c.pair(ip) }),
    )
    PillButton("Pair", { c.pair(ip) }, Modifier.fillMaxWidth(), enabled = state.pairing == null && ip.isNotBlank())
}

/**
 * Pairing an Android TV: it shows a 6-character code (0–9, A–F) on screen. The field takes only those, in capitals,
 * and pairs by itself once all 6 are in. A code that doesn't fit is caught on the phone.
 */
@Composable
private fun CodeEntry(pairing: Pairing, c: RemoteController) {
    var code by rememberSaveable { mutableStateOf("") }
    val ink = LocalRemote.current.ink
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(pairing.error) { if (pairing.error != null) code = "" }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Enter the code on ${pairing.target.name}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.semantics { heading() })
        Text("The TV shows a 6‑character code now. Letters are A to F.", style = MaterialTheme.typography.bodyMedium, color = ink.copy(alpha = 0.7f))
        OutlinedTextField(
            code,
            { typed ->
                code = typed.uppercase().filter { it in "0123456789ABCDEF" }.take(6)
                if (code.length == 6 && !pairing.busy) c.submitCode(code)
            },
            Modifier.fillMaxWidth().focusRequester(focus),
            label = { Text("Code") }, placeholder = { Text("A1B2C3") }, singleLine = true,
            textStyle = MaterialTheme.typography.headlineSmall.copy(fontFamily = FontFamily.Monospace, letterSpacing = 6.sp),
            isError = pairing.error != null,
            supportingText = pairing.error?.let { { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) } },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (code.length == 6) c.submitCode(code) }),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            PillButton("Cancel", c::cancelPairing, Modifier.weight(1f))
            if (pairing.busy) Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp, color = ink) }
            else PillButton("Pair", { c.submitCode(code) }, Modifier.weight(1f), enabled = code.length == 6)
        }
    }
}

/** True on the light (silver) theme, where the ink is dark: greens there must be deep, on graphite bright. */
private fun darkInk(ink: Color) = ink.luminance() < 0.5f
