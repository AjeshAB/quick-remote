package com.widgetremote

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.widgetremote.ui.App
import com.widgetremote.ui.Appearance
import com.widgetremote.widget.WifiWatch
import com.widgetremote.ui.MonoTheme
import com.widgetremote.widget.RemoteWidget

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var theme by remember { mutableStateOf(Appearance.load(this)) }
            var remote by remember { mutableStateOf(Appearance.loadRemote(this)) }
            MonoTheme(theme) {
                App(
                    vm.controller,
                    openConnect = intent.getBooleanExtra(EXTRA_CONNECT, false),
                    onAddWidget = { RemoteWidget.requestPin(this) },
                    theme = theme,
                    onTheme = { mode ->
                        theme = mode
                        Appearance.save(this, mode)
                        WifiWatch.refresh(this) // the widget takes the new look
                    },
                    remote = remote,
                    onRemote = { mode -> remote = mode; Appearance.saveRemote(this, mode) },
                )
            }
        }
    }

    // Listen on the Wi‑Fi port only while on screen, so other remote apps can have it otherwise.
    override fun onStart() { super.onStart(); vm.controller.start() }
    override fun onStop() { vm.controller.stop(); super.onStop() }

    companion object {
        /** Set by the widget when nothing is connected: open with the connect sheet up. */
        const val EXTRA_CONNECT = "connect"
    }
}
