package com.widgetremote

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import com.widgetremote.ui.App
import com.widgetremote.widget.RemoteWidget

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                App(vm.controller, onAddWidget = { RemoteWidget.requestPin(this) })
            }
        }
    }

    // Listen on the Wi‑Fi port only while on screen, so other remote apps can have it otherwise.
    override fun onStart() { super.onStart(); vm.controller.start() }
    override fun onStop() { vm.controller.stop(); super.onStop() }
}
