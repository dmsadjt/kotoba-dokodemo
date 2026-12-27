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

It needs two OCR models, which the app does not download yet. Put them in `~/.kotoba/models`:

- `meiki.text.detect.v0.1.960x544.onnx` from [meiki.text.detect.v0](https://huggingface.co/rtr46/meiki.text.detect.v0)
- `meiki.text.rec.v0.960x32.onnx` from [meiki.txt.recognition.v0](https://huggingface.co/rtr46/meiki.txt.recognition.v0)

### Running tests

Use the run button in your IDE's editor gutter, or run tests using Gradle tasks:

- Android tests: `./gradlew :shared:testAndroidHostTest`
- Desktop tests: `./gradlew :shared:jvmTest`

## Credits

The OCR is ported from [meikiocr](https://github.com/rtr46/meikiocr) by rtr46 (Apache License 2.0) and uses the author's models (LGPL-3.0). See [THIRD_PARTY_NOTICES.md](./THIRD_PARTY_NOTICES.md).

---

Learn more about [Kotlin Multiplatform](https://www.jetbrains.com/help/kotlin-multiplatform-dev/get-started.html)…
