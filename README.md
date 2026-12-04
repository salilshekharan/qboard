# QYN Keyboard

A full-featured Android keyboard with separate number keys, Ctrl/Alt/Esc/Tab,
arrow keys and F-keys, styled to look and feel like the iOS keyboard.

<img src="docs/screenshot-qyn-light.png" alt="QYN Keyboard with the QYN Light theme" width="420">

QYN Keyboard is a modified version of
[Hacker's Keyboard](https://github.com/klausw/hackerskeyboard) by Klaus Weidner,
used under the Apache License 2.0. See [NOTICE](NOTICE) and [LICENSE](LICENSE).
The original README is kept in
[README-original-hackerskeyboard.md](README-original-hackerskeyboard.md).

## Project status

QYN Keyboard is a community-maintained continuation of Hacker's Keyboard, which
is no longer maintained upstream. It is maintained on a best-effort basis:
bug reports and pull requests are welcome, but there is no guaranteed response
time or release schedule. The app is provided as-is, without warranty (see
[LICENSE](LICENSE)).

QYN Keyboard has no internet permission and does not collect, store or send
what you type anywhere.

## Themes

Settings → Theme and label settings → Keyboard Theme:

- **Classic** (default) — the original Hacker's Keyboard look.
- **QYN Light** / **QYN Dark** — iOS-inspired rounded keys, gray function keys,
  white preview balloon and blue-highlight long-press popup.
- All other original Hacker's Keyboard themes remain available.

## Voice input

The microphone key switches to an enabled voice typing keyboard (for example
Google voice typing). Enable one under the system keyboard settings to use it.

## Building

Requires Android SDK (platform 36, NDK 28.2.13676358) and JDK 17+
(Android Studio's bundled JBR works).

```
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

`local.properties` must point `sdk.dir` at the Android SDK and `cmake.dir` at a
CMake 3.22+ installation if the SDK's CMake package isn't installed.

## License and trademarks

The source code is licensed under the [Apache License 2.0](LICENSE). Credit for
the original work goes to Klaus Weidner and the Hacker's Keyboard contributors,
and to the Android Open Source Project; see [NOTICE](NOTICE).

The bundled Gugi font is licensed under the SIL Open Font License 1.1
([app/src/main/assets/fonts/Gugi-OFL.txt](app/src/main/assets/fonts/Gugi-OFL.txt)).

The **QYN** name and the **Q** logo/app icon are trademarks of their owner and
are not licensed under Apache 2.0. You are welcome to fork and redistribute the
code, but forks must use a different name and icon so users can tell them apart
from official QYN Keyboard releases.
