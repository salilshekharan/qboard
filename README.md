<h1 align="center">Qboard</h1>

<p align="center">
  <b>A real keyboard for your phone.</b><br>
  Number row, Ctrl, Alt, Esc, Tab and arrow keys, with smart suggestions and themes you choose.<br>
  No internet permission. What you type never leaves your phone.
</p>

<p align="center">
  <a href="https://github.com/salilshekharan/qboard/releases/latest"><b>⬇ Download the latest APK</b></a>
  &nbsp;·&nbsp; Android 5.0 and newer &nbsp;·&nbsp; Free and open source
</p>

<p align="center">
  Built on <a href="https://github.com/klausw/hackerskeyboard">Hacker's Keyboard</a> by Klaus Weidner, with thanks.
  <a href="#standing-on-hackers-keyboard">Read more</a>
</p>

<p align="center">
  <img src="docs/demo-typing.gif" alt="Typing with Qboard: autocorrect, next-word suggestions, adding a word and removing a suggestion" width="330">
  &nbsp;&nbsp;
  <img src="docs/demo-themes.gif" alt="Browsing Qboard themes and switching to the dark theme" width="262">
</p>

<p align="center">
  <img src="docs/screens.png" alt="Qboard home screen, theme gallery and settings in light and dark" width="860">
</p>

## Standing on Hacker's Keyboard

Qboard exists because of [Hacker's Keyboard](https://github.com/klausw/hackerskeyboard), created by **Klaus Weidner**. For years it has been the keyboard people reach for when a phone needed real keys: a number row, Ctrl, Alt, Esc, Tab and arrows that worked in terminals and remote sessions, when few other keyboards offered them. It is the inspiration for this project.

Qboard is a modified version of Hacker's Keyboard, used under the Apache License 2.0. The full key layouts, the modifier-key handling, the long-press popups, the language layouts and the core of the typing engine are Klaus Weidner's work and that of the Hacker's Keyboard contributors and translators, who in turn built on the Android Open Source Project keyboard. Qboard adds a new look, themes, the Q Bar, a built-in dictionary and redesigned settings on top of that foundation.

Thank you, Klaus, and everyone who contributed to Hacker's Keyboard.

- Original project: [github.com/klausw/hackerskeyboard](https://github.com/klausw/hackerskeyboard)
- Its original README is kept here unchanged: [README-original-hackerskeyboard.md](README-original-hackerskeyboard.md)
- Full attribution: [NOTICE](NOTICE) and [LICENSE](LICENSE)

## Install in a minute

1. Download the APK from the [latest release](https://github.com/salilshekharan/qboard/releases/latest) and open it.
2. Open **Qboard** and tap **Turn on**, then **Switch**.
3. Type. The field at the bottom of every Qboard screen is there to try it.

Updating from an older Qboard or QYN Keyboard? Install over it. Your settings stay.

## What you get

| | |
|---|---|
| ⌨️ **Every key** | A full 5-row layout with numbers, Ctrl, Alt, Esc, Tab, arrows and F-keys. Works in terminals and remote desktops. |
| ✨ **Suggestions** | A built-in English dictionary of about 166,000 words. It corrects typos, predicts your next word and learns how you write. |
| 🅠 **Q Bar** | Suggestions while you type. Emoji, paste, autocorrect on/off, layout switch and media controls the rest of the time. Tap **Q** to switch. |
| 🎨 **Themes** | Qboard Light and Dark, six community themes, or import your own. The settings screens take on the colours of your theme. |
| 📱 **Fits your screen** | Keys keep their proportions on tall, narrow and foldable phones. |
| 🔒 **Private** | No internet permission, no accounts, no tracking. Everything it learns stays on the device. |

## Three things worth knowing

- **Teach it a word.** A word Qboard doesn't know shows a small blue **+**. Tap the word, then tap **Add to dictionary**. Or touch and hold it to add it in one go.
- **Remove a suggestion.** Touch and hold any suggestion, then tap **Remove**. Qboard won't offer it again. Change your mind under *Settings → Suggestions and corrections → Your words*.
- **Fix a word you already typed.** Tap it. The bar offers other spellings; pick one to replace the whole word.

Two quick spaces end a sentence with a full stop. Backspace straight after gives the spaces back.

## Themes

Open **Qboard → Themes** for a gallery with live previews. Tap one and the keyboard and settings change together.

Want your own? A theme is one small JSON file. Start from any file in [themes/](themes/), read the [theme format](themes/README.md), and import it with **Import theme file**. Pull requests with new themes are welcome.

## Privacy

Qboard does not request the internet permission, so it cannot send anything anywhere. The dictionary ships inside the app. Words you add, word pairs it learns and your settings are stored on your phone only. Contact names are used for suggestions only if you switch that on. Nothing is learned in password fields or incognito tabs.

---

## For developers

### Build

You need the Android SDK (platform 36, NDK 28.2.13676358) and JDK 17 or newer. Android Studio's bundled JBR works.

```
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

`local.properties` must point `sdk.dir` at the Android SDK, and `cmake.dir` at CMake 3.22+ if the SDK's CMake package isn't installed. For a signed release build, copy `keystore.properties.example` to `keystore.properties` and run `./gradlew assembleRelease`.

The app uses only the Android framework and `androidx.core`. There is no AppCompat, Material or Compose dependency, and the minimum SDK is 21.

### Where things are

Source lives in `app/src/main/java/org/pocketworkstation/pckeyboard/`. The package name is kept from Hacker's Keyboard because the native dictionary code depends on it.

| Area | Files |
|---|---|
| Keyboard service: key handling, autocorrect, learning | `LatinIME.java` |
| Suggestion ranking and next-word prediction | `Suggest.java`, `BinaryDictionary.java`, `UserBigramDictionary.java`, `AutoDictionary.java` |
| Words the user added or removed | `QWords.java`, `UserDictionary.java` |
| Suggestion bar and its add/remove prompts | `CandidateView.java` |
| Q Bar (tools, emoji, media controls) | `QBarView.java` |
| Themes: engine, key drawing, gallery | `QTheme.java`, `ThemeManager.java`, `QKeyDrawable.java`, `ThemeGalleryActivity.java` |
| Settings design system: colours, switch, slider, bottom sheet, page scaffold | `QUi.java`, `QSwitch.java`, `QSlider.java`, `QSheet.java`, `QActivity.java` |
| Settings pages | `LatinIMESettings.java`, `InputLanguageSelection.java` |
| Key layouts | `app/src/main/res/xml/kbd_*.xml` |
| Dictionary source and build tools | [dictionaries/](dictionaries/README.md), `tools/dictionary/` |

A new settings screen extends `QActivity` and builds its rows with `section()`, `toggle()`, `slider()`, `choice()` and `link()`. Colours come from `QUi`, which derives them from the active keyboard theme, so new screens match every theme without extra work.

### Contributing

Bug reports and pull requests are welcome. Good first contributions:

- a new theme in [themes/](themes/)
- translations of the new settings text in `app/src/main/res/values/q_strings.xml`
- fixes for a specific app or device, with steps to reproduce

Two rules keep Qboard what it is: it must never request the internet permission, and anything it learns must stay on the device.

### Project status

Qboard is a community-maintained continuation of [Hacker's Keyboard](https://github.com/klausw/hackerskeyboard), which is no longer maintained upstream. It is maintained on a best-effort basis, with no guaranteed response time or release schedule, and is provided as-is without warranty (see [LICENSE](LICENSE)).

## Credits, licence and trademarks

Qboard is a modified version of [Hacker's Keyboard](https://github.com/klausw/hackerskeyboard) by Klaus Weidner, which builds on the Android Open Source Project keyboard. See [Standing on Hacker's Keyboard](#standing-on-hackers-keyboard) above.

The source code is licensed under the [Apache License 2.0](LICENSE); see [NOTICE](NOTICE). Dictionary data is CC BY-SA 4.0; see [dictionaries/README.md](dictionaries/README.md). The bundled Gugi font is under the SIL Open Font License 1.1 ([Gugi-OFL.txt](app/src/main/assets/fonts/Gugi-OFL.txt)).

The **QYN** and **Qboard** names and the **Q** logo and app icon are trademarks of their owner and are not licensed under Apache 2.0. You are welcome to fork and redistribute the code, but forks must use a different name and icon so users can tell them apart from official Qboard releases.
