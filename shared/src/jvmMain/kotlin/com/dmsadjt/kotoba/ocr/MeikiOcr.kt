package com.dmsadjt.kotoba.ocr

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.awt.Rectangle
import java.awt.image.BufferedImage
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class OcrChar(val text: String, val box: Rectangle, val confidence: Float)

data class OcrLine(val box: Rectangle, val chars: List<OcrChar>) {
    val text: String get() = chars.joinToString("") { it.text }
}

/** What is under a point on the image. */
sealed interface OcrHit {
    data class Text(val line: OcrLine, val charIndex: Int) : OcrHit
    data object Nothing : OcrHit
}

/** [columns] holds vertical text, from right to left. */
data class OcrResult(val lines: List<OcrLine>, val columns: List<OcrLine>)

/**
 * Finds Japanese text in an image, with one box per character (image pixels).
 *
 * Ported to Kotlin from meikiocr (https://github.com/rtr46/meikiocr, Apache License 2.0),
 * which reads horizontal text only. Vertical text is rearranged first, see [VerticalText].
 */
class MeikiOcr(modelDir: File = defaultModelDir) : AutoCloseable {
    private val env = OrtEnvironment.getEnvironment()
    private val detector = openSession(File(modelDir, DETECT_MODEL))
    private val recognizer = openSession(File(modelDir, RECOGNIZE_MODEL))

    fun read(image: BufferedImage): OcrResult {
        val pixels = image.getRGB(0, 0, image.width, image.height, null, 0, image.width)
        val source = Pixels(pixels, image.width)

        val (vertical, horizontal) = detect(source, image.bounds())
            .partition { it.isVertical() }

        val lines = horizontal.chunked(MAX_BATCH)
            .flatMap { recognize(source, it) }
            .filter { it.chars.isNotEmpty() }
        val columns = VerticalText.mainColumns(vertical)
        if (columns.isEmpty()) return OcrResult(lines, emptyList())
        return OcrResult(lines, readColumns(
            image, columns.map { VerticalText.withEnds(it, image.height) }, VerticalText.characterSize(image, columns)
        ))
    }

    /**
     * Reads only the line or column under ([x], [y]), and only the part of it near the point. That
     * is faster than [read], and long lines keep their full resolution instead of being squeezed.
     */
    fun readAt(image: BufferedImage, x: Int, y: Int): OcrHit {
        val pixels = image.getRGB(0, 0, image.width, image.height, null, 0, image.width)
        val source = Pixels(pixels, image.width)

        // On dense pages the detector can miss a column, but finds it in a smaller area.
        for (area in listOf(image.bounds(), nearbyArea(image, x, y))) {
            val (vertical, horizontal) = detect(source, area).partition { it.isVertical() }
            val columns = VerticalText.mainColumns(vertical)
            val box = (horizontal + columns)
                .filter { Rectangle(it).apply { grow(reach(it), reach(it)) }.contains(x, y) }
                .minByOrNull { if (it.isVertical()) abs(it.centerX - x) else abs(it.centerY - y) }
                ?: continue
            return if (box.isVertical()) readColumnAt(image, box, columns, area, y) else readLineAt(source, box, x)
        }
        return OcrHit.Nothing
    }

    /** How far beside a box still counts as on it. For a column that includes its furigana. */
    private fun reach(box: Rectangle) = if (box.isVertical()) box.width / 2 else box.height / 4

    private fun nearbyArea(image: BufferedImage, x: Int, y: Int): Rectangle {
        val w = image.width * 2 / 3
        val h = image.height * 3 / 5
        return Rectangle((x - w / 2).coerceIn(0, image.width - w), (y - h / 2).coerceIn(0, image.height - h), w, h)
    }

    private fun readLineAt(source: Pixels, box: Rectangle, x: Int): OcrHit {
        val left = max(box.x, x - box.height * CHARS_BEFORE)
        val right = min(box.x + box.width, left + box.height * (LINE_W / LINE_H))
        val line = recognize(source, listOf(Rectangle(left, box.y, right - left, box.height))).single()
        return hit(line) { x < it.box.x + it.box.width }
    }

    private fun readColumnAt(
        image: BufferedImage, box: Rectangle, columns: List<Rectangle>, area: Rectangle, y: Int
    ): OcrHit {
        // Neighbours of the same size help measure the characters; a heading would not.
        val similar = columns.filter { abs(it.width - box.width) <= box.width / 5 }
        val size = VerticalText.characterSize(image, similar)
        val reach = (size * CHARS_BEFORE).toInt()
        val ends = VerticalText.withEnds(box, image.height)
        // A column that runs into the edge of the scanned area goes on beyond it.
        val top = if (box.y <= area.y + size) 0 else ends.y
        val bottom = if (box.y + box.height >= area.y + area.height - size) image.height else ends.y + ends.height
        val from = max(top, y - reach)
        val part = Rectangle(box.x, from, box.width, min(bottom, y + reach) - from)
        val line = readColumns(image, listOf(part), size).firstOrNull() ?: return OcrHit.Nothing
        return hit(line) { y < it.box.y + it.box.height }
    }

    private fun hit(line: OcrLine, isUnderPoint: (OcrChar) -> Boolean): OcrHit {
        if (line.chars.isEmpty()) return OcrHit.Nothing
        val index = line.chars.indexOfFirst(isUnderPoint)
        return OcrHit.Text(line, if (index < 0) line.chars.lastIndex else index)
    }

    private fun readColumns(image: BufferedImage, areas: List<Rectangle>, size: Double): List<OcrLine> {
        val boxes = areas.map { VerticalText.withoutBars(image, it) }.filter { !it.isEmpty }
        val cells = boxes.map { box ->
            VerticalText.cellBoxes(box, VerticalText.split(VerticalText.inkProfile(image, box), size), size, image.bounds())
        }
        val all = cells.flatten()
        if (all.isEmpty()) return emptyList()
        val upright = readCells(image, all, size.roundToInt(), turned = false)
        val turned = readCells(image, all, size.roundToInt(), turned = true)

        var next = 0
        return boxes.mapIndexed { i, box ->
            OcrLine(box, cells[i].mapNotNull { cell ->
                val index = next++
                pickReading(upright[index], turned[index])?.let {
                    it.copy(text = VerticalText.fixByShape(it.text, image, cell, size), box = cell)
                }
            })
        }.filter { it.chars.isNotEmpty() }
    }

    /** Turned upright, a bracket or dash looks like another thin mark, but a letter does not. */
    private fun pickReading(upright: OcrChar?, turned: OcrChar?): OcrChar? {
        if (turned == null || turned.text !in TURNED_CHARS) return upright
        if (upright == null || upright.text in THIN_MARKS) return turned
        // 一 is a real word as well as what a dash looks like.
        return if (upright.text == "一" && turned.confidence > upright.confidence) turned else upright
    }

    /** The best reading of each cell, or null where there is none. */
    private fun readCells(image: BufferedImage, cells: List<Rectangle>, size: Int, turned: Boolean): List<OcrChar?> {
        val strips = VerticalText.layOut(image, cells, size, turned)
        val source = Pixels(strips.getRGB(0, 0, strips.width, strips.height, null, 0, strips.width), strips.width)
        val rows = List(strips.height / size) { Rectangle(0, it * size, strips.width, size) }
        val chars = rows.chunked(MAX_BATCH).flatMap { recognize(source, it) }
        return cells.indices.map { i ->
            chars[i / VerticalText.CELLS_PER_STRIP].chars
                .filter { it.box.centerX.toInt() / size == i % VerticalText.CELLS_PER_STRIP }
                .maxByOrNull { it.confidence }
        }
    }

    private fun BufferedImage.bounds() = Rectangle(0, 0, width, height)

    private fun Rectangle.isVertical() = height > width * VERTICAL_RATIO

    private fun detect(source: Pixels, area: Rectangle): List<Rectangle> {
        val width = area.width
        val height = area.height
        val scale = min(DETECT_W.toDouble() / width, DETECT_H.toDouble() / height)
        val input = FloatArray(3 * DETECT_W * DETECT_H)
        source.resizeInto(
            input, 0, DETECT_W, DETECT_H, area,
            max(1, (width * scale).toInt()), max(1, (height * scale).toInt())
        )

        // The model scales its boxes back to image pixels using this size.
        val size = longArrayOf((DETECT_W / scale).toLong(), (DETECT_H / scale).toLong())
        val output = run(detector, input, longArrayOf(1, 3, DETECT_H.toLong(), DETECT_W.toLong()), size)

        return output.boxes[0].indices
            .filter { output.scores[0][it] > DETECT_THRESHOLD }
            .map { i ->
                val b = output.boxes[0][i]
                val x1 = b[0].toInt().coerceIn(0, width)
                val y1 = b[1].toInt().coerceIn(0, height)
                val x2 = b[2].toInt().coerceIn(0, width)
                val y2 = b[3].toInt().coerceIn(0, height)
                Rectangle(area.x + x1, area.y + y1, x2 - x1, y2 - y1)
            }
            .filter { it.width > 0 && it.height > 0 }
            .sortedBy { it.y }
    }

    private fun recognize(source: Pixels, boxes: List<Rectangle>): List<OcrLine> {
        val stride = 3 * LINE_W * LINE_H
        val input = FloatArray(boxes.size * stride)
        // Size of the real content inside each padded 960x32 input.
        val contentSizes = boxes.mapIndexed { i, box ->
            var w = (box.width * LINE_H.toDouble() / box.height).roundToInt().coerceAtLeast(1)
            var h = LINE_H
            if (w > LINE_W) {
                h = (LINE_H * LINE_W.toDouble() / w).roundToInt().coerceAtLeast(1)
                w = LINE_W
            }
            source.resizeInto(input, i * stride, LINE_W, LINE_H, box, w, h)
            w to h
        }

        val output = run(
            recognizer, input,
            longArrayOf(boxes.size.toLong(), 3, LINE_H.toLong(), LINE_W.toLong()),
            longArrayOf(LINE_W.toLong(), LINE_H.toLong())
        )

        @Suppress("UNCHECKED_CAST")
        val codePoints = output.labels as Array<IntArray>
        return boxes.mapIndexed { i, box ->
            val (w, h) = contentSizes[i]
            val candidates = output.scores[i].indices.mapNotNull { j ->
                val b = output.boxes[i][j]
                if (output.scores[i][j] < CHAR_THRESHOLD || b[0] >= w) return@mapNotNull null
                val x1 = box.x + (b[0].coerceIn(0f, w.toFloat()) / w * box.width).toInt()
                val x2 = box.x + (b[2].coerceIn(0f, w.toFloat()) / w * box.width).toInt()
                val y1 = box.y + (b[1].coerceIn(0f, h.toFloat()) / h * box.height).toInt()
                val y2 = box.y + (b[3].coerceIn(0f, h.toFloat()) / h * box.height).toInt()
                OcrChar(
                    String(Character.toChars(codePoints[i][j])),
                    Rectangle(x1, y1, x2 - x1, y2 - y1),
                    output.scores[i][j]
                )
            }
            OcrLine(box, dropOverlaps(candidates))
        }
    }

    private class Output(
        val labels: Any, // the detector returns 64-bit labels, the recognizer 32-bit
        val boxes: Array<Array<FloatArray>>,
        val scores: Array<FloatArray>
    )

    @Suppress("UNCHECKED_CAST")
    private fun run(session: OrtSession, images: FloatArray, shape: LongArray, size: LongArray): Output =
        OnnxTensor.createTensor(env, FloatBuffer.wrap(images), shape).use { imageTensor ->
            OnnxTensor.createTensor(env, LongBuffer.wrap(size), longArrayOf(1, 2)).use { sizeTensor ->
                val names = session.inputNames.toList()
                session.run(mapOf(names[0] to imageTensor, names[1] to sizeTensor)).use { result ->
                    Output(
                        result[0].value,
                        result[1].value as Array<Array<FloatArray>>,
                        result[2].value as Array<FloatArray>
                    )
                }
            }
        }

    private fun openSession(model: File): OrtSession {
        require(model.isFile) { "OCR model not found: $model (get it from https://huggingface.co/rtr46)" }
        return OrtSession.SessionOptions().use { options ->
            // Otherwise idle worker threads busy-wait and burn CPU between scans.
            options.addConfigEntry("session.intra_op.allow_spinning", "0")
            env.createSession(model.path, options)
        }
    }

    override fun close() {
        detector.close()
        recognizer.close()
    }

    companion object {
        val defaultModelDir = File(System.getProperty("user.home"), ".kotoba/models")
        const val DETECT_MODEL = "meiki.text.detect.v0.1.960x544.onnx"
        const val RECOGNIZE_MODEL = "meiki.text.rec.v0.960x32.onnx"

        private const val DETECT_W = 960
        private const val DETECT_H = 544
        private const val LINE_W = 960
        private const val LINE_H = 32
        private const val MAX_BATCH = 8
        private const val CHARS_BEFORE = 10
        private const val DETECT_THRESHOLD = 0.5f
        private const val CHAR_THRESHOLD = 0.1f
        private const val VERTICAL_RATIO = 1.5
        private const val MAX_OVERLAP = 0.3
        private const val TURNED_CHARS = "ー…―「」『』（）〈〉《》【】〔〕～〜"
        private const val THIN_MARKS = "ー―_|:;・…、,!1lI「」"

        /** The model proposes several readings per spot: keep the most confident, in reading order. */
        internal fun dropOverlaps(candidates: List<OcrChar>): List<OcrChar> {
            val kept = mutableListOf<OcrChar>()
            for (c in candidates.sortedByDescending { it.confidence }) {
                val overlaps = kept.any { k ->
                    val shared = min(c.box.x + c.box.width, k.box.x + k.box.width) - max(c.box.x, k.box.x)
                    shared > 0 && shared.toDouble() / min(c.box.width, k.box.width) > MAX_OVERLAP
                }
                if (!overlaps) kept += c
            }
            return kept.sortedBy { it.box.x }
        }
    }
}

private class Pixels(private val argb: IntArray, private val stride: Int) {
    /**
     * Bilinear resize of [region] to [w] x [h], written to the top-left of a planar B, G, R image
     * of [outW] x [outH] at [offset]. The rest stays 0 (black padding). Samples like OpenCV's
     * INTER_LINEAR, which the reference code uses.
     */
    fun resizeInto(out: FloatArray, offset: Int, outW: Int, outH: Int, region: Rectangle, w: Int, h: Int) {
        val plane = outW * outH
        for (y in 0 until h) {
            val sy = ((y + 0.5) * region.height / h - 0.5).coerceIn(0.0, region.height - 1.0)
            val y0 = floor(sy).toInt()
            val y1 = min(y0 + 1, region.height - 1)
            val fy = (sy - y0).toFloat()
            for (x in 0 until w) {
                val sx = ((x + 0.5) * region.width / w - 0.5).coerceIn(0.0, region.width - 1.0)
                val x0 = floor(sx).toInt()
                val x1 = min(x0 + 1, region.width - 1)
                val fx = (sx - x0).toFloat()

                val p00 = argb[(region.y + y0) * stride + region.x + x0]
                val p01 = argb[(region.y + y0) * stride + region.x + x1]
                val p10 = argb[(region.y + y1) * stride + region.x + x0]
                val p11 = argb[(region.y + y1) * stride + region.x + x1]
                for (channel in 0..2) { // 0 = blue, 1 = green, 2 = red
                    val shift = channel * 8
                    val top = (p00 shr shift and 0xFF) * (1 - fx) + (p01 shr shift and 0xFF) * fx
                    val bottom = (p10 shr shift and 0xFF) * (1 - fx) + (p11 shr shift and 0xFF) * fx
                    out[offset + channel * plane + y * outW + x] = (top * (1 - fy) + bottom * fy) / 255f
                }
            }
        }
    }
}
