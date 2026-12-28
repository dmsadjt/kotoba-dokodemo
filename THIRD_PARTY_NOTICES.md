# Third-party notices

Kotoba includes or uses the work below. The license texts are in the [`licenses`](./licenses) folder.

## Dictionary data

Kotoba uses the [JMdict](https://www.edrdg.org/wiki/index.php/JMdict-EDICT_Dictionary_Project) dictionary file. It is the property of the [Electronic Dictionary Research and Development Group](https://www.edrdg.org/) (EDRDG) and is used in conformance with the Group's [licence](https://www.edrdg.org/edrdg/licence.html), [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/). The data was converted to an SQLite database.

## Desktop OCR

The OCR code in `MeikiOcr.kt` is ported from [meikiocr](https://github.com/rtr46/meikiocr) by rtr46 ([Apache License 2.0](./licenses/Apache-2.0.txt)). Changes from the original: rewritten in Kotlin, reads only the text near the mouse, and rearranges vertical text before reading it.

It uses two models by rtr46, licensed under [LGPL-3.0](./licenses/LGPL-3.0.txt). They are not included; the desktop app downloads them, unmodified, when screen lookup is first turned on.

- [meiki.text.detect.v0](https://huggingface.co/rtr46/meiki.text.detect.v0)
- [meiki.txt.recognition.v0](https://huggingface.co/rtr46/meiki.txt.recognition.v0)

## Libraries

| Library | License |
|---|---|
| [JNativeHook](https://github.com/kwhat/jnativehook) 2.2.2 (desktop) | [LGPL-3.0](./licenses/LGPL-3.0.txt), which extends the [GPL-3.0](./licenses/GPL-3.0.txt) |
| [ONNX Runtime](https://github.com/microsoft/onnxruntime) (desktop) | [MIT](./licenses/onnxruntime-MIT.txt); its own third-party notices are inside its jar |
| [Kuromoji](https://github.com/atilika/kuromoji) with the IPADIC dictionary (desktop) | [Apache-2.0](./licenses/Apache-2.0.txt) and [notice](./licenses/kuromoji-NOTICE.md) |
| [SQLite JDBC](https://github.com/xerial/sqlite-jdbc) (desktop) | [Apache-2.0](./licenses/Apache-2.0.txt) |
| [Skia](https://skia.org), through [Skiko](https://github.com/JetBrains/skiko) (desktop) | [BSD-3-Clause](./licenses/skia-BSD-3-Clause.txt), [Apache-2.0](./licenses/Apache-2.0.txt) |
| [SLF4J](https://www.slf4j.org) (desktop) | [MIT](./licenses/slf4j-MIT.txt) |
| Kotlin, kotlinx, Compose Multiplatform, AndroidX, SQLDelight, Koin, Stately | [Apache-2.0](./licenses/Apache-2.0.txt) |

JNativeHook is used unmodified. In the installed app it is a separate jar in the `app` folder, so it can be replaced with your own build.
