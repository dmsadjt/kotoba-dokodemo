# Third-party notices

## meikiocr

The desktop OCR code in [`MeikiOcr.kt`](./shared/src/jvmMain/kotlin/com/dmsadjt/kotoba/ocr/MeikiOcr.kt) is ported from [meikiocr](https://github.com/rtr46/meikiocr) by rtr46, licensed under the [Apache License 2.0](./licenses/meikiocr-APACHE-2.0.txt).

Changes from the original: rewritten in Kotlin, reads only the text near the mouse, and rearranges vertical text before reading it.

## meiki OCR models

Screen lookup uses two models by rtr46, licensed under LGPL-3.0. They are not included in this repository.

- [meiki.text.detect.v0](https://huggingface.co/rtr46/meiki.text.detect.v0)
- [meiki.txt.recognition.v0](https://huggingface.co/rtr46/meiki.txt.recognition.v0)
