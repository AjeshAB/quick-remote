package com.widgetremote

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.widgetremote.app.RemoteController
import com.widgetremote.net.AndroidUdpLink
import com.widgetremote.remote.jio.JioMessages
import com.widgetremote.remote.jio.JioProtocol
import com.widgetremote.store.AndroidBoxStore
import com.widgetremote.widget.RemoteWidget
import com.widgetremote.widget.WifiWatch
import kotlinx.coroutines.launch

/** Wires the shared controller to Android: the UDP link, the saved box and the widget. */
class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val store = AndroidBoxStore(app)
    private val link = AndroidUdpLink(app, JioMessages.PORT)

    val controller = RemoteController(
        store = store,
        link = link,
        protocol = JioProtocol(link, store.clientName) { AndroidUdpLink.broadcastAddresses(app) },
        scope = viewModelScope,
        onBoxChanged = { viewModelScope.launch { RemoteWidget.refresh(app) } },
    )

    init {
        WifiWatch.arm(app)
        viewModelScope.launch { RemoteWidget.refresh(app) }
    }

    override fun onCleared() = link.close()
}
