# Ultra-keyboard

A keyboard app designed for a simple and comfortable typing experience.

Ultra-keyboard is an open-source Android keyboard for Android 8.0 (API 26) and newer. The app bundles its layouts and a Simplified Chinese Pinyin dictionary for offline use.

## Languages and layouts

| Language | Layouts |
| --- | --- |
| English | QWERTY, QWERTZ, Dvorak, Colemak |
| Mandarin Chinese | QWERTY Pinyin with Simplified Chinese candidates |
| Hindi | Devanagari InScript |
| Spanish | QWERTY, QWERTZ |
| Arabic | Standard Arabic with diacritics |
| French | AZERTY, QWERTY, QWERTZ |
| Bengali | Bengali InScript |
| Portuguese | QWERTY, QWERTZ |
| Indonesian | QWERTY, QWERTZ |
| Urdu | Urdu Phonetic |

Open **Ultra-keyboard** after installing it and follow the two setup steps to enable and select the keyboard. The test editor shows which layout is active. Open **Languages and layouts** to preview, enable, and reorder the layouts you want.

While typing, tap the layout name above the keys to choose a layout, or tap the globe on the bottom row to switch to the next enabled layout. Hold a letter to see its alternatives and hold Backspace to clear text continuously. The symbols key opens the number and punctuation page, which includes a second page for additional symbols.

For Simplified Chinese, type full Pinyin syllables and tap a candidate or press Space to select the first one. The bundled dictionary supports everyday phrases and does not learn from what you type.

## Build and verify

Use JDK 17 or newer and install Android SDK Platform 35. Set `ANDROID_HOME` to the SDK directory or set `sdk.dir` in `local.properties`. The Gradle wrapper supplies the required Gradle version.

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

After installation, try switching between Arabic and English in a separate Android app, typing in a numeric field, selecting a Pinyin candidate, and moving the cursor or switching apps during composition. Repeat the typing checks in airplane mode. The debug APK is for testing.

## Architecture and privacy

- `keyboard` holds data for layout rows, shifted keys, and long-press alternatives.
- `ime` adapts keyboard actions to the focused field through Android's `InputMethodService` and `InputConnection`. It keeps in-progress Pinyin and editor state in memory for the current input session.
- `pinyin` ranks candidates from the bundled dictionary on a worker thread.
- `settings` handles activation, the layout picker, theme, key height and haptics. Only keyboard preferences go into persistent storage.

The app requests no Internet permission and has no analytics. It does not store or log typed text. Settings are stored on the device and excluded from Android backup.

## License

The app is licensed under [Apache License 2.0](LICENSE). Third-party sources, exact revisions and license notices are included with the [keyboard layouts](app/src/main/assets/licenses/layouts.txt) and the [Pinyin dictionary](app/src/main/assets/pinyin/NOTICE.txt).
