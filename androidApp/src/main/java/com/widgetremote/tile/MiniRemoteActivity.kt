package com.widgetremote.tile

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.widgetremote.AppViewModel
import com.widgetremote.MainActivity
import com.widgetremote.R
import com.widgetremote.app.BoxStatus
import com.widgetremote.ui.Appearance
import com.widgetremote.ui.LocalRemote
import com.widgetremote.ui.MonoTheme
import com.widgetremote.ui.RemoteLayout
import com.widgetremote.ui.RoundKey

/** The mini remote from the Quick Settings tile: the one-hand remote in a sheet over whatever app is open. */
class MiniRemoteActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MonoTheme(Appearance.load(this)) {
                val state by vm.controller.state.collectAsState()
                val remote = LocalRemote.current
                ModalBottomSheet(
                    onDismissRequest = { finish() },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    containerColor = remote.body.first(),
                    contentColor = remote.ink,
                    dragHandle = { BottomSheetDefaults.DragHandle(color = remote.ink.copy(alpha = 0.3f)) },
                ) {
                    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                            val (dot, text) = when {
                                state.box == null -> Color(0xFF8E8E93) to "Not connected"
                                state.status == BoxStatus.ONLINE -> Color(0xFF34C759) to "Jio box · ${state.box?.ip}"
                                state.status == BoxStatus.OFFLINE -> Color(0xFFFF3B30) to "Jio box · not answering"
                                else -> Color(0xFF8E8E93) to "Jio box · checking…"
                            }
                            Spacer(Modifier.size(8.dp).clip(CircleShape).background(dot))
                            Spacer(Modifier.size(10.dp))
                            Text(text, Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite; contentDescription = "Status: $text" }, style = MaterialTheme.typography.titleSmall)
                            // Open the full app (for connecting, settings, the classic layout).
                            RoundKey(R.drawable.ic_open_full, "Open app", onClick = { openApp(state.box == null) }, size = 48.dp, iconSize = 22.dp)
                        }
                        Spacer(Modifier.size(8.dp))
                        RemoteLayout(onKey = { key -> if (state.box == null) openApp(true) else vm.controller.press(key) }, oneHand = true)
                    }
                }
            }
        }
    }

    private fun openApp(connect: Boolean) {
        startActivity(Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_CONNECT, connect).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    // Listen on the Wi‑Fi port only while showing, as the app does.
    override fun onStart() { super.onStart(); vm.controller.start() }
    override fun onStop() { vm.controller.stop(); super.onStop(); if (!isChangingConfigurations) finish() }
}
