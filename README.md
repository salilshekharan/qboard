# QYN Keyboard

A full-featured Android keyboard with separate number keys, Ctrl/Alt/Esc/Tab,
arrow keys and F-keys, styled to look and feel like the iOS keyboard.

QYN Keyboard is a modified version of
[Hacker's Keyboard](https://github.com/klausw/hackerskeyboard) by Klaus Weidner,
used under the Apache License 2.0. See [NOTICE](NOTICE) and [LICENSE](LICENSE).
The original README is kept in
[README-original-hackerskeyboard.md](README-original-hackerskeyboard.md).

## Themes

Settings → Theme and label settings → Keyboard Theme:

- **Apple Light** / **Apple Dark** — iOS-style rounded keys, gray function keys,
  white preview balloon and blue-highlight long-press popup.
- All original Hacker's Keyboard themes remain available.

## Building

Requires Android SDK (platform 36, NDK 28.2.13676358) and JDK 17+
(Android Studio's bundled JBR works).

```
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

`local.properties` must point `sdk.dir` at the Android SDK and `cmake.dir` at a
CMake 3.22+ installation if the SDK's CMake package isn't installed.
