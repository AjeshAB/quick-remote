package com.widgetremote

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import com.widgetremote.ui.App
import com.widgetremote.ui.MonoTheme
import com.widgetremote.widget.RemoteWidget

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MonoTheme {
                App(vm.controller, openConnect = intent.getBooleanExtra(EXTRA_CONNECT, false), onAddWidget = { RemoteWidget.requestPin(this) })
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
