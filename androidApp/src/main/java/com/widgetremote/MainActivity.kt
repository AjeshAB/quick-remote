package com.widgetremote

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.platform.LocalContext
import com.widgetremote.ui.App
import com.widgetremote.widget.RemoteWidget

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val dark = isSystemInDarkTheme()
            val ctx = LocalContext.current
            val colors = when {
                Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
                dark -> darkColorScheme()
                else -> lightColorScheme()
            }
            MaterialTheme(colorScheme = colors) {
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
