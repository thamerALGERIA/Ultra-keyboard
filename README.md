# Ultra-keyboard

Ultra-keyboard is an open-source Android keyboard built on [HeliBoard 4.2](https://github.com/HeliBorg/HeliBoard/tree/v4.2) (upstream commit `0c60dffb03a4e2e7a37cb82210f5299f93c03979`). It uses the upstream keyboard, suggestion strip, dictionaries and layout system.

## Try the keyboard

Open Ultra-keyboard and follow the two steps to enable it and select it in Android. Use the test field to check the active keyboard, then open **Languages and layouts** to enable the layouts you want. Use the keyboard's language key or language picker to switch while typing.

The launch languages are English, Mandarin Chinese, Hindi, Spanish, Arabic, French, Bengali, Portuguese, Indonesian and Urdu. Latin choices include QWERTY, AZERTY, QWERTZ, Dvorak and Colemak. For Simplified Chinese, enable the **Pinyin** subtype, type a spelling such as `nihao`, and tap `你好` in the suggestion strip. The dictionary is bundled and works in airplane mode.

## Build

Use JDK 17 or newer, Android SDK Platform 37, and NDK `28.0.13004108`. Configure your SDK in `local.properties` or through `ANDROID_HOME`, then build from the repository root.

```sh
./gradlew :app:assembleDebugNoMinify
./gradlew :app:testRunTestsUnitTest
```

The APK is written under `app/build/outputs/apk/debugNoMinify/`. The production application ID is `io.github.thameralgeria.ultrakeyboard`. The debug variants append `.debug`.

## Privacy and source

The app requests no Internet or contacts permission. Clipboard history, clipboard suggestions and personalized dictionaries are off by default. The keyboard uses the bundled open-source native library and disables experimental gesture data collection.

The application is distributed under [GPL-3.0](LICENSE). Retained code and assets also carry their original notices, including [Apache 2.0](LICENSE-Apache-2.0) and [CC BY-SA 4.0](LICENSE-CC-BY-SA-4.0). The [Pinyin dictionary notice](app/src/main/assets/pinyin/NOTICE.txt) identifies its source and revision.

The original HeliBoard artwork retained in the source is by [Fabian OvrWrt](https://github.com/FabianOvrWrt) with contributions from [The Eclectic Dyslexic](https://github.com/the-eclectic-dyslexic). HeliBoard credits OpenBoard, AOSP Keyboard, LineageOS, Simple Keyboard, Indic Keyboard, FlorisBoard, and its contributors. See the [upstream credits](https://github.com/HeliBorg/HeliBoard/tree/v4.2#credits).
