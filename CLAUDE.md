# Ultra-keyboard

Ultra-keyboard is an offline Android input method written in Kotlin. The app uses native Android Views and a single Gradle module, `:app`. Its minimum supported Android version is API 26.

## Build and verify

Use JDK 17 or newer and Android SDK Platform 35. Use the checked-in Gradle wrapper. Point `ANDROID_HOME` or `sdk.dir` in `local.properties` to your Android SDK.

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

The debug APK is at `app/build/outputs/apk/debug/app-debug.apk`. Use `adb install -r` on an available test device or emulator. `README.md` lists the supported languages and the setup steps.

## Project layout

The Kotlin code lives under `app/src/main/java/io/github/thameralgeria/ultrakeyboard/`.

- `ime/` handles the Android input service, editor actions, and the keyboard view.
- `keyboard/` defines layout IDs, rows, shifted outputs, and long-press alternatives.
- `pinyin/` ranks candidates from the bundled Simplified Chinese dictionary.
- `settings/` handles activation and stores layout and appearance preferences.
- `app/src/main/res/` contains Android resources, including English, Arabic, and French UI strings.

## Project constraints

Keep typing offline. The app uses no Internet permission or analytics and keeps typed text out of storage and logs. Only keyboard preferences are persisted.

Preserve the notices for imported layouts and dictionary data in `app/src/main/assets/licenses/` and `app/src/main/assets/pinyin/`. Record the source revision and license when updating third-party data.
