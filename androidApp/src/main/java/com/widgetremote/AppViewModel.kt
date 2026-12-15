package com.widgetremote

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.widgetremote.app.RemoteController
import com.widgetremote.net.AndroidUdpLink
import com.widgetremote.remote.jio.JioMessages
import com.widgetremote.remote.jio.JioProtocol
import com.widgetremote.remote.atv.AndroidAtvTransport
import com.widgetremote.store.AndroidBoxStore
import com.widgetremote.store.AndroidDeviceStore
import com.widgetremote.widget.RemoteWidget
import com.widgetremote.widget.WifiWatch
import kotlinx.coroutines.launch

/** Wires the shared controller to Android: the UDP link (Jio), TLS (Android TV), the saved TVs and the widget. */
class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val link = AndroidUdpLink(app, JioMessages.PORT)

    val controller = RemoteController(
        store = AndroidDeviceStore(app),
        link = link,
        jio = JioProtocol(link, AndroidBoxStore(app).clientName) { AndroidUdpLink.broadcastAddresses(app) },
        atv = AndroidAtvTransport(app),
        scope = viewModelScope,
        onChanged = { viewModelScope.launch { RemoteWidget.refresh(app) } },
    )

    init {
        WifiWatch.arm(app)
        viewModelScope.launch { RemoteWidget.refresh(app) }
    }

    override fun onCleared() = controller.stop()
}
