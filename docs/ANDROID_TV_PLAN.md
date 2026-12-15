# Android TV / Google TV support: plan

Status: Phases A–E built; the phone paired with Dining room TV and keys work in the app (2026-12-15). Widget keys to the TV not yet confirmed. Written 2026-12-15.

## 1. Goal

Control Android TV and Google TV devices from WidgetRemote: the app, the widget, the Quick Settings tiles,
the shortcuts and the mini remote. The Jio box keeps working exactly as today.

## 2. What is on the network (checked 2026-12-15)

| Device | Advertises | Notes |
|---|---|---|
| Dining room TV, `192.168.1.33` | `_androidtvremote2._tcp` (port 6466), Cast | Pairing port 6467 and remote port 6466 both open. TXT: `bt=…`, `isDeviceInStandbyMode=false` |
| Jio box JMSD200A, `192.168.1.54` | Cast only | No Android TV remote service: stays on the Jio UDP protocol (port 4445) |
| A second "Smart‑TV" | Cast only | Not a remote target with this plan |

So the first real target is Dining room TV.

## 3. The protocol: Android TV Remote Service, v2

This is the protocol the Google TV phone app uses. It is not documented by Google. Open implementations
(for example the Apache‑2.0 `androidtvremote2` library used by Home Assistant) describe it. Each step below is
checked against Dining room TV before relying on it.

- **Discovery:** mDNS `_androidtvremote2._tcp`, with the service name as the TV's name.
- **Client identity:** a self‑signed client certificate kept on the phone. The TV remembers it after pairing.
- **Pairing (TLS, port 6467), done once per TV:**
  1. The phone sends a pairing request with its client name, then options and configuration (hex code,
     6 characters).
  2. The TV shows a 6‑character code on screen. The user types it into the app.
  3. The phone sends the secret: SHA‑256 over the client key's modulus and exponent, the server key's
     modulus and exponent, and the code's last 4 hex characters. The first byte of the hash must equal the
     code's first byte, so a typo is caught on the phone before anything is sent.
- **Control (TLS, port 6466), using the same client certificate:**
  - Configure and set‑active messages start the session.
  - **The TV sends pings, and they must be answered**, or it drops the connection.
  - **Key injection:** an Android key code plus a direction: short press, or long‑press start and end (for
    holding volume or the D‑pad).
  - **The TV reports state:** power on or off, and volume level and mute. These can feed the status line.
  - **Optional:** launching an app by link (YouTube, Netflix and so on), and text input (IME batch edits).
- **Messages:** protobuf, each prefixed with its length as a varint.

**Not covered:** older Android TVs that only speak the v1 remote protocol. Most have updated to v2. Supporting
v1 would be its own project.

## 3a. Phase A results (Dining room TV, 2026-12-15)

`spike/atv_spike.py` (Python, standard library + openssl) against the real TV:

- **Pairing on 6467:** each step answered with status 200: pairing request ack (field 11), options (20),
  configuration ack (31). The TV showed code `60F028`. The secret
  `SHA-256(client n ‖ e ‖ server n ‖ e ‖ code[2:])` had first byte 0x60 = code[0:2], and the secret ack (41)
  came back. Messages are framed with a varint length.
- **Control on 6466,** with the same client certificate:
  - The TV sends configure (field 1, features 639). We answer with features 615 (ping, key, IME, power,
    volume, app link) and device info.
  - The TV sends set active (field 2). We answer with set active.
  - Key inject (field 10: key code 22, direction 3 = short press) was accepted.
- **State the TV pushed unasked:**
  - **Volume** (field 50): `{1: 2, 2: 2, 3: "Smart TV", 4: 2, 5: 0, 6: 100 max, 7: 13 level, 8: 0 muted}`.
  - **Power** (field 40): `started = 1`.
  - **Front app** (field 20): `com.gathin.tvhome`.
  - **Ping** (field 8): val 1; we answered with field 9.
- **Decisions taken** (the user said go ahead without picking): several TVs with a switcher; per-widget TV
  choice that defaults to the active TV; extras later. Power and volume status is nearly free, since the TV
  pushes it.

## 4. Architecture

The `TvProtocol` seam already exists, so this adds a second implementation beside `JioProtocol`.

### shared (commonMain)

- **Device model:** `SavedBox` becomes `SavedDevice`:
  - **Kind:** JIO or ANDROID_TV.
  - **Fields:** id (the Jio serial, or the TV's certificate fingerprint), name, host, port, and the
    kind‑specific credentials (Jio code; for Android TV the pinned server certificate).
  - **Migration:** the saved Jio box migrates on first run.
- **Store:** `DeviceStore` replaces `BoxStore`. It keeps several devices plus the active one.
- **Pairing:** the interface changes from one‑shot to a session, because Android TV needs a code typed in
  the middle:
  `PairSession.start() → NeedsCode | Paired | Failed`, then `submitCode(code) → Paired | WrongCode | Failed`.
  Jio still answers Paired straight away.
- **Protobuf:** `atv/AtvMessages.kt` is a small hand‑written varint and protobuf codec for only the
  messages we use. It has no protobuf dependency and is unit‑tested in commonTest.
- **Pairing secret:** `atv/AtvPairing.kt` builds the secret and checks the code. SHA‑256 comes in as a
  function, so commonMain stays platform‑free. Tests use fixed vectors.
- **Controller:** `RemoteController` works on the active device. Scan merges Jio UDP results and mDNS
  results into one list, each item tagged with its kind.

### shared (androidMain)

- **TLS:** `AtvTlsLink` uses `SSLSocket`.
  - **Client certificate:** an RSA 2048 key made once in the AndroidKeyStore, which makes a self‑signed
    certificate itself, so there's no BouncyCastle.
  - **Server certificate:** trusted on first use and pinned at pairing; a mismatch later means re‑pair.
- **Discovery:** `AtvDiscovery` uses `NsdManager` for `_androidtvremote2._tcp`, with the multicast lock
  already used for Jio.
- **Session:** `AtvSession` holds one live control connection. It answers pings, reconnects with backoff,
  and exposes power and volume as a flow.

### androidApp

- **KeyService** (widget, tiles, shortcuts): for Android TV it opens the TLS session, sends the key, and
  keeps the session open about 10 s, so fast taps don't redo the handshake. It's the same short foreground
  service, so it still gets past Android 16's background network block.
- **App and mini remote:** one session while on screen, closed on stop, as the Jio link is today.

## 5. UI

- **Connect to TV:**
  - **Discover lists both kinds.** Each card has a kind label ("Jio box" or "Google TV"), the TV's own
    name, and the IP.
  - **Android TV pairing:** tap Pair, the card shows "Enter the code on your TV" with a 6‑character hex
    field. A wrong code shows inline.
  - **Enter IP:** also asks for the kind, or tries Android TV first, then Jio.
- **Several TVs:**
  - The status line at the top becomes a switcher: tap it to pick the active TV.
  - Settings gets a per‑TV list with Forget.
- **Widget:** Customize gets a **TV** choice: "Active TV" (the default) or a fixed TV. Two widgets can then
  drive two TVs.
- **Status:** Android TV shows real power and volume state ("Dining room TV · on · vol 12").
- **Power on Android TV is a real toggle:** the TV reports its state, and a standby TV still accepts the
  wake key.
- **Long‑press:** holding volume or the D‑pad uses the protocol's long‑press start and end, instead of the
  repeat timer the Jio box needs.

## 6. Phases

| Phase | Work | Done when |
|---|---|---|
| A. Spike | Kotlin JVM script on the Mac: TLS to 6467, pair with Dining room TV (code on TV), connect to 6466, answer pings, send DPAD_RIGHT | A key moves the focus on Dining room TV |
| B. Shared core | Device model and store migration, protobuf codec, pairing secret, PairSession; tests | Unit tests green; the Jio tests still green |
| C. Android transport | KeyStore certificate, TLS link, NsdManager discovery, AtvSession with pings and reconnect | The app pairs and sends keys on the phone |
| D. UI | Two‑kind discover list, code entry, TV switcher, per‑TV Forget | Pair and switch between Jio and Dining room TV in the app |
| E. Everywhere else | KeyService session reuse; widget TV choice; tiles, shortcuts and mini remote follow the active TV | Widget keys reach the TV with the app closed |
| F. Extras (optional) | Power and volume in the status line; app launch row; keyboard text input | As chosen |

Phase A comes first on purpose. It proves the protocol against the real TV before any app code changes.

## 7. Risks

- **Undocumented protocol:** Google can change it. Mitigation: keep it behind `TvProtocol`, and pin
  behaviour with tests built from real traffic.
- **Handshake time for the widget:** TLS takes about 200–500 ms on Wi‑Fi. Mitigation: KeyService keeps the
  session warm for a burst, and the first tap shows the press at once.
- **The TV forgets the phone** (after a factory reset or "forget devices"): the certificate is refused.
  Mitigation: detect it and show "Pair again" on the card.
- **AndroidKeyStore keys for TLS client auth:** supported on Android 9+ (minSdk 28). If a phone refuses,
  fall back to a software key in the app's private storage.
- **Background network on Android 16:** the same answer as today, a short foreground service.

## 8. Decisions needed

1. **Several TVs:** remember several TVs with a switcher, or keep one active TV at a time (simpler)?
2. **Extras:** which Phase F items matter: power and volume status, app launch buttons, keyboard text
   input?
3. **Widget:** per‑widget TV choice (two widgets for two TVs), or always the active TV?
