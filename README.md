# Kotoba Dokodemo

A Japanese dictionary lookup app built with Kotlin Multiplatform, targeting Android and Desktop (JVM).

- Look up words from the Android share sheet or a desktop clipboard/OCR pipeline.
- Shared dictionary logic and database (SQLDelight) live in one codebase across both platforms.

## Prerequisites

- JDK 17 or newer (required by Gradle 9 / AGP 9). The Gradle wrapper handles the Gradle version itself.
- Android SDK with API level 36 installed, only if building the Android app (`compileSdk`/`targetSdk` 36, `minSdk` 24).

## Project structure

- [`shared/src/commonMain`](./shared/src/commonMain/kotlin) — code shared across all targets (dictionary lookup, database, view models, theming).
- [`shared/src/androidMain`](./shared/src/androidMain) — Android-specific implementations.
- [`shared/src/jvmMain`](./shared/src/jvmMain) — Desktop (JVM)-specific implementations, including the clipboard/OCR pipeline.
- [`androidApp`](./androidApp) — Android application module.
- [`desktopApp`](./desktopApp) — Desktop application module.

### Running the apps

Use the run configurations provided by the run widget in your IDE's toolbar, or these Gradle commands:

- Android app: `./gradlew :androidApp:assembleDebug`
- Desktop app:
  - Hot reload: `./gradlew :desktopApp:hotRun --auto`
  - Standard run: `./gradlew :desktopApp:run`

### Screen lookup (desktop)

Point at a Japanese word and press F8 to see its definition next to the mouse. It reads horizontal and vertical text. Turn on **SCREEN** in the sidebar first; the hotkey can be changed in Settings.

The first time you turn it on, Kotoba downloads two OCR models (33 MB) from Hugging Face to `~/.kotoba/models`. After that it works offline, and screenshots never leave your computer.

- **Windows:** tested. If a game shows no text in exclusive fullscreen, use borderless.
- **macOS:** not tested yet. Needs the Accessibility and Screen Recording permissions in System Settings. Apple silicon only.
- **Linux:** not tested yet. Needs an X11 session; the global hotkey does not work on Wayland.

### Running tests

Use the run button in your IDE's editor gutter, or run tests using Gradle tasks:

- Android tests: `./gradlew :shared:testAndroidHostTest`
- Desktop tests: `./gradlew :shared:jvmTest`

## Credits

- Dictionary: [JMdict](https://www.edrdg.org/wiki/index.php/JMdict-EDICT_Dictionary_Project) by the [EDRDG](https://www.edrdg.org/edrdg/licence.html) (CC BY-SA 4.0).
- OCR: ported from [meikiocr](https://github.com/rtr46/meikiocr) by rtr46 (Apache-2.0), using the author's models (LGPL-3.0).

See [THIRD_PARTY_NOTICES.md](./THIRD_PARTY_NOTICES.md) for the full list and licenses.

---

Learn more about [Kotlin Multiplatform](https://www.jetbrains.com/help/kotlin-multiplatform-dev/get-started.html)…
