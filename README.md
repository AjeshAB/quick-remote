# Quick Remote

A small Android TV remote for your phone, built around a home screen widget. It works over Wi‑Fi with
**Google TV / Android TV** and **Jio set-top boxes**: no cloud, no account, nothing leaves your network.

[![Build](https://github.com/AjeshAB/quick-remote/actions/workflows/build.yml/badge.svg)](https://github.com/AjeshAB/quick-remote/actions/workflows/build.yml)

<p>
  <img src="docs/screenshots/remote-dark.webp" width="200" alt="The remote in dark mode">
  <img src="docs/screenshots/remote-light.webp" width="200" alt="The remote in light mode">
  <img src="docs/screenshots/widget.webp" width="111" alt="The home screen widget">
  <img src="docs/screenshots/mini-remote.webp" width="200" alt="The mini remote over another app">
</p>

## Features

- **Home screen widget.** A full remote (D-pad, OK, Back, Home, Play/Pause, volume, mute, power) that works with
  the app closed. Resizes from a D-pad alone up to the full remote. Metal, Glass and Dot styles, light and dark.
- **Google TV and Android TV.** Pairs with the code shown on the TV, then shows the TV's volume, mute and standby
  state in the status line.
- **Jio set-top boxes.** Pairs with nothing to type.
- **Several TVs.** Tap the status line to switch. Each widget can follow the active TV or stay on one TV, so two
  widgets can control two TVs.
- **One-hand layout.** The remote sits at the bottom of the screen in reach of your thumb (or centred, if you
  prefer).
- **Quick Settings tiles.** A remote tile that opens the mini remote over any app, plus Play/Pause, Mute and Power
  tiles.
- **Shortcuts.** Long-press the app icon for the mini remote or single keys, use Android's accessibility
  shortcut, or turn on the "Mini Remote" app-list entry to open it with a side-button double press or back tap.
- **Accessible.** TalkBack labels, keyboard and switch access, live status announcements.
- **Small.** The release APK is about 1.9 MB.

## Screenshots

| Connect to TV | Switch TV | Settings | Customize widget |
|---|---|---|---|
| <img src="docs/screenshots/connect.webp" width="180" alt="Connect to TV: TVs found on the Wi‑Fi"> | <img src="docs/screenshots/switch-tv.webp" width="180" alt="Switching between paired TVs"> | <img src="docs/screenshots/settings.webp" width="180" alt="Settings: widget, Quick Settings, paired TVs, layout and theme"> | <img src="docs/screenshots/customize-widget.webp" width="180" alt="Customize a widget: theme, background, status line and TV"> |

## Supported TVs

| TV | How it connects | Pairing |
|---|---|---|
| Google TV, Android TV (Android TV Remote Service v2) | TLS on ports 6466 and 6467, found by mDNS (`_androidtvremote2._tcp`) | Type the 6-character code the TV shows |
| Jio set-top box | UDP on port 4445, found by broadcast | Automatic |

The phone and the TV must be on the same Wi‑Fi. Older Android TVs that only have the v1 remote service are not
supported.

## Install

Download the APK from the latest [release](https://github.com/AjeshAB/quick-remote/releases) or from the
artifacts of a [Build](https://github.com/AjeshAB/quick-remote/actions/workflows/build.yml) run, and open it on
your phone. Android 9 or newer.

## Build

Needs JDK 17 and the Android SDK (compileSdk 36).

```sh
./gradlew :shared:testDebugUnitTest      # unit tests
./gradlew :androidApp:installDebug       # debug build on a connected phone
./gradlew :androidApp:assembleRelease    # small release APK (R8 + resource shrinking)
```

The release build is signed with your key when `WR_KEYSTORE`, `WR_KEYSTORE_PASSWORD`, `WR_KEY_ALIAS` and
`WR_KEY_PASSWORD` are set (as environment variables or Gradle properties). Without them it uses the debug key.

### CI and releases

[`.github/workflows/build.yml`](.github/workflows/build.yml) runs the tests and builds the signed release APK on
every push and pull request, and uploads it as an artifact.

**Releasing is automatic:** a push to `main` publishes a GitHub release when the app's `versionName` in
[`androidApp/build.gradle.kts`](androidApp/build.gradle.kts) has no release yet. To ship a new version, raise
`versionName` and `versionCode` and push. Pushes with an already released version only build.

CI signs with the release key from the repository secrets `RELEASE_KEYSTORE_BASE64` (the keystore, base64-encoded),
`RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS` and `RELEASE_KEY_PASSWORD`. Without them nothing is released.

## How it works

- `shared/` (Kotlin Multiplatform, Android target today) holds the protocols and the app logic, with no Android
  code in `commonMain`:
  - `remote/jio`: the Jio UDP messages.
  - `remote/atv`: the Android TV messages (a small hand-written protobuf codec), pairing (the secret is SHA-256
    over both RSA keys and the code, checked against the code before sending) and the control session (answers the
    TV's pings, tracks power and volume).
  - `app/RemoteController`: discovery, pairing, the saved TVs and key presses, with unit tests against fake TVs.
- `shared/androidMain`: UDP sockets, TLS with a client certificate kept in the Android KeyStore (the TV's key is
  pinned at pairing), and mDNS discovery with `NsdManager`.
- `androidApp/`: the Compose app, the Glance widget, Quick Settings tiles and shortcuts. Widget and tile keys go
  through a short foreground service, since Android 16 cuts network access for apps in the background.

Design notes and the protocol plan: [`docs/ANDROID_TV_PLAN.md`](docs/ANDROID_TV_PLAN.md) and [`PLAN.md`](PLAN.md).

## Privacy

Quick Remote talks only to TVs on your local network. It has no analytics, no ads and no internet servers.

---

Not affiliated with Google or Jio. Google TV and Android TV are trademarks of Google LLC; Jio is a trademark of
Reliance Jio Infocomm Ltd.
