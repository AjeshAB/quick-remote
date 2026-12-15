# WidgetRemote — plan

A small Android app (Kotlin Multiplatform layout, Android target only for now) that controls a TV box over Wi‑Fi. Package: `com.widgetremote`.
- **The app** finds the box, pairs with it and remembers it.
- **The home screen widget** is the remote: D‑pad, OK, Back, Home, volume, mute, power.

The UI stays plain for now and gets polished later.

Reference project: AirMouse (`~/.codex/worktrees/airmouse-android-tv/airmouse/android`), mainly
`JioRemote.kt` (Wi‑Fi protocol), `RemoteWidget.kt` (widget) and `TvRemote.kt` (key set).

---

## 1. Scope

**v1 (this plan)**
- Android only. The project uses the KMP layout (`shared` + `androidApp`) with just the `androidTarget`, so iOS can be added later without moving code.
- One protocol: the Jio set‑top box Wi‑Fi remote (UDP 4445). AirMouse already uses it on real boxes.
- Find boxes on the LAN → tap to pair (the box sends its own code back and the app confirms it; nothing to type) → save → send keys from the widget and from an in‑app remote.

**Wi‑Fi only.** Nothing from AirMouse's Bluetooth side is used: no HID, no Bluetooth pairing (`JioPairing.kt`), no Bluetooth permissions. Only the Wi‑Fi part of `JioRemote.kt` is ported.

**Not in v1:** the air mouse, the keyboard, Android TV / Google TV's own remote protocol (TLS pairing on 6466/6467), and an iOS widget.
The code keeps a `TvProtocol` interface so these can be added later without touching the UI or the widget.

## 2. Key design decision: the widget sends keys by itself

In AirMouse the widget forwards taps to `MainActivity`, which holds the connection, so it only works while the app is alive.
The Jio protocol is stateless UDP: each key is one packet `KEYCODE:<client>:<code>:<keycode>` sent to `<ip>:4445`.
So in this app **the widget reads the saved `{ip, client, code}` and sends the packet itself**. It needs no running app, no foreground service and no open socket.
If nothing is saved, a widget tap opens the app.

## 3. Wi‑Fi protocol (copied from AirMouse `Jio` object)

Plain‑text UDP. The box listens on **4445** and always **replies to the sender's IP on port 4445**, whatever the source port.

| Phone → box | Box → phone | Use |
|---|---|---|
| `STBDETAILS` (broadcast) | `STBAppDetail:…` | discovery; nothing shows on the TV |
| `CONNECT:<client>` | `PAIR:<serial>:<code>` | the TV shows a code |
| `PAIRCODE:<client>:<code>` | `CONNECTED:<serial>:<code>` or `mismatch…` | confirm the code |
| `GETSTBONOFFSTATUS:<client>:<code>` | `<serial>:` | is the pairing still valid / box awake |
| `KEYCODE:<client>:<code>:<androidKey>` | — | send a key |
| `KEYINPUTTEXT::<client>::<code>::<text>` | — | type text (later) |

- Client name: `WidgetRemote-<8 random chars>`, made once and saved. Use only letters, digits and `-` (no `:`, and no leading `#`).
- Key codes: UP 19, DOWN 20, LEFT 21, RIGHT 22, OK 23, BACK 4, HOME 3, VOL+ 24, VOL− 25, MUTE 164, PLAY/PAUSE 85, POWER 26.
- Replies are padded or trimmed, so parse after `trim { it <= ' ' }` (see `Jio.parse`).
- **Port clash:** receiving replies means binding UDP 4445 with `reuseAddress`. If AirMouse or JioHome is listening on the same phone, binding can fail. Show a clear error ("Another remote app is using Wi‑Fi remote; close it"). Sending keys needs no bind, so the widget is never affected.

## 4. Project layout (KMP)

Created at `~/projects/WidgetRemote`. `shared` is a KMP module with only `androidTarget()`; the UI is Jetpack Compose in `androidApp`.

```
WidgetRemote/
  shared/                       KMP library
    commonMain/
      remote/RemoteKey.kt         enum: UP DOWN LEFT RIGHT OK BACK HOME VOL_UP VOL_DOWN MUTE PLAY_PAUSE POWER
      remote/TvProtocol.kt        interface: discover(), pair(), confirm(code), check(), send(key)
      remote/jio/JioMessages.kt   build + parse messages (port of the Jio object), keyCode(RemoteKey)
      remote/jio/JioProtocol.kt   TvProtocol on top of UdpLink
      net/UdpLink.kt              interface: open(port), send(ip, port, text), incoming: Flow<Datagram>
      store/SavedBox.kt           data class SavedBox(ip, serial, code, client, name)
      store/BoxStore.kt           interface load()/save()/clear()
      app/RemoteViewModel.kt      state machine: Idle → Scanning → Found[] → AwaitingCode → Connected / Error
    androidMain/
      net/AndroidUdpLink.kt       java.net.DatagramSocket (as in JioLink)
      store/AndroidBoxStore.kt    SharedPreferences
    commonTest/                   protocol + view model tests with a FakeUdpLink
  androidApp/
    MainActivity.kt               Compose host
    ui/                           ConnectScreen, CodeDialog, RemoteScreen (Jetpack Compose)
    widget/RemoteWidget.kt        Glance widget
    widget/SendKeyAction.kt       Glance ActionCallback → JioMessages.key(...) → one UDP packet
    res/xml/remote_widget_info.xml
```

**Dependencies (keep it small):** kotlinx‑coroutines, Jetpack Compose (Material 3), `androidx.glance:glance-appwidget` (Android only).
Use no network library in v1: plain `DatagramSocket` behind `UdpLink`.

**Build:** match AirMouse where possible: Gradle 8.14.x, AGP 8.11.x, Kotlin 2.1.x, compileSdk/targetSdk 36, minSdk 28, Java 17.
**Permissions:** `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, and `CHANGE_WIFI_MULTICAST_STATE` (some phones drop broadcast replies without a MulticastLock during the scan).

## 5. Screens (simple UI)

1. **Connect** (the start screen when nothing is saved)
   - "Scan" button, then a list of boxes found (IP, serial once known), and "Enter IP manually".
   - Tap a box → `CONNECT` → the box replies `PAIR:<serial>:<code>` (the code flashes on the TV) → the app sends `PAIRCODE` with that code itself, like AirMouse/JioHome. No code dialog.
   - On `CONNECTED`: save the box and go to Remote. On `mismatch`: "The box refused the pairing".
2. **Remote** (the start screen when a box is saved)
   - Status line: "Connected · Jio box 192.168.1.54" / "Box not responding".
   - Buttons in a grid: D‑pad + OK, Back, Home, Vol−, Mute, Vol+, Play/Pause, Power. These use the same `send(key)` as the widget.
   - "Forget box" and "Add widget" (`AppWidgetManager.requestPinAppWidget`).
3. **Widget**
   - One Glance layout: a status text row (tap opens the app) and a button grid like the in‑app remote.
   - Each button: `actionRunCallback<SendKeyAction>(key)`.
   - No saved box → the buttons open the app and the status says "Not connected".

## 6. Behaviour details

- **Discovery:** bind 4445 and take a MulticastLock. Send `STBDETAILS` to `255.255.255.255` and to the subnet broadcast (from `WifiManager.dhcpInfo` / `LinkProperties`) 3× at 500 ms intervals. Collect sender IPs for 3 s, then release the lock.
- **Startup check:** with a saved box, send `GETSTBONOFFSTATUS`. If the reply is `<serial>:` → Connected. If there is no reply in 2 s → "Box not responding" (it is still usable; it may be asleep).
- **IP changed (DHCP):** when the status check fails, scan quietly. If a box answers with the saved serial at a new IP, update the saved IP. Never send `CONNECT` unasked, because that puts a code on the TV.
- **Widget send:** the Glance callback is a suspend function. Open an unbound `DatagramSocket` on `Dispatchers.IO`, send, close. Add light haptic feedback. Never bind 4445 here.
- **Widget status text:** after pair, forget or a status check, write `widgetStatus` to the store and call `RemoteWidget().updateAll(context)`.
- **Errors:** Wi‑Fi off → "Connect to the same Wi‑Fi as the TV box". Port busy → see §3.

## 7. Build phases

| # | Phase | Output | Done when |
|---|---|---|---|
| 0 | Scaffold | `shared` + `androidApp` in `~/projects/WidgetRemote`, git init, `.gitignore` | `./gradlew :androidApp:assembleDebug` builds |
| 1 | Protocol (common) | `RemoteKey`, `JioMessages` (build/parse/keyCode), `TvProtocol` | commonTest: every message format, parse of padded replies, `mismatch:1:false`, status reply, client name sanitising (port AirMouse `JioRemoteTest`) |
| 2 | Transport + store (Android) | `AndroidUdpLink`, `AndroidBoxStore`, `JioProtocol` | JVM test with `FakeUdpLink`: scan → pair → confirm → check flows |
| 3 | View model | `RemoteViewModel` state machine | Tests for each state change, including wrong code, timeout and IP change |
| 4 | App UI | Connect, Code dialog and Remote screens (plain Material 3) | On the phone: scan finds the box, pairing works, the in‑app buttons move the TV |
| 5 | Widget | Glance widget + `SendKeyAction`, pin button in the app | Widget keys work with the app swiped away; with no box saved, a tap opens the app |
| 6 | Polish v1 | IP‑change recovery, error texts, app icon, release build | Restarting the router keeps the remote working, or it re‑finds the box by serial |
| 7 (later) | iOS | ktor‑network `IosUdpLink`, SwiftUI host, WidgetKit + AppIntent buttons (iOS 17+) | — |
| 8 (later) | More TVs | Android TV remote v2 (TLS + pairing) as a second `TvProtocol` | — |

## 8. Testing on device

- Phone and Jio box on the same Wi‑Fi. Install with `./gradlew :androidApp:installDebug`.
- Check in order: scan list → pair code on the TV → enter code → D‑pad moves focus → Home/Back → volume/mute → power.
- Widget: add it, swipe the app away from recents, press keys. They should still work.
- Close AirMouse while testing pairing (port 4445 clash).

## 9. Decisions

- Android only for now (KMP layout kept for a later iOS target).
- Package `com.widgetremote`, app name WidgetRemote.
- v1 target: Jio set‑top box over Wi‑Fi. Android TV / Google TV stays a later phase.
- Android TV / Google TV: planned in [docs/ANDROID_TV_PLAN.md](docs/ANDROID_TV_PLAN.md) (Android TV Remote v2, TLS 6466/6467).

## 10. Progress

- [x] Phase 0 scaffold
- [x] Phase 1 protocol (JioMessages + tests)
- [x] Phase 2–3 transport, store, JioProtocol, RemoteController (12 tests against a fake box)
- [x] Phase 4–5 Compose screens, Glance widget, pin-widget button
- [x] On-device check (2026-12-14, S23 Ultra + Jio JMSD200A): scan, pairing, in-app buttons and widget with the app closed all work
- [ ] Phase 6 polish: app icon, nicer UI, error texts, release build
