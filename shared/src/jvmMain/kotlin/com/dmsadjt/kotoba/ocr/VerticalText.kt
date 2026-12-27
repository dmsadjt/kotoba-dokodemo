package com.dmsadjt.kotoba.ocr

import java.awt.Color
import java.awt.Graphics2D
import java.awt.Point
import java.awt.Rectangle
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Turns columns of vertical text into horizontal strips, because the recognizer only reads
 * left to right. Japanese characters stay upright in vertical text, so a column can be cut into
 * single characters and laid side by side.
 */
internal object VerticalText {
    const val CELLS_PER_STRIP = 24
    private const val FURIGANA_RATIO = 0.7
    private const val PUNCTUATION_RATIO = 0.45
    private const val SMALL_KANA_RATIO = 0.74
    private const val LARGE_KANA = "つやゆよツヤユヨ"
    private const val FLAT_MARKS = "一二―ー_"
    private const val SOLID = 0.98
    private const val SMALL_KANA = "っゃゅょッャュョ"
    private const val INK_THRESHOLD = 40
    private const val SIZE_PENALTY = 2.0

    /**
     * Drops furigana, which is about half the size of the text it sits beside, and columns the
     * detector reported twice.
     */
    fun mainColumns(boxes: List<Rectangle>): List<Rectangle> {
        // Weighted by height, so many short furigana can't outvote a few long columns.
        val byWidth = boxes.sortedBy { it.width }
        val half = boxes.sumOf { it.height } / 2
        var seen = 0
        val typical = byWidth.firstOrNull { seen += it.height; seen > half }?.width ?: return emptyList()
        val kept = mutableListOf<Rectangle>()
        for (box in boxes.sortedByDescending { it.height }) {
            if (box.width < typical * FURIGANA_RATIO) continue
            val repeated = kept.any { other ->
                val shared = box.intersection(other)
                !shared.isEmpty && shared.width * shared.height > box.width * box.height / 2
            }
            if (!repeated) kept += box
        }
        return kept.sortedByDescending { it.centerX }
    }

    /** The detector clips brackets and full stops at the ends of a column, so look a little further. */
    fun withEnds(box: Rectangle, imageHeight: Int): Rectangle {
        val top = max(0, box.y - box.width / 2)
        val bottom = min(imageHeight, box.y + box.height + box.width / 2)
        return Rectangle(box.x, top, box.width, bottom - top)
    }

    /** Cuts off a toolbar or page edge that the column runs into: rows of solid ink from the end. */
    fun withoutBars(image: BufferedImage, box: Rectangle): Rectangle {
        val profile = inkProfile(image, box)
        val top = profile.indexOfFirst { it < SOLID }.takeIf { it >= 0 } ?: return Rectangle()
        val bottom = profile.indexOfLast { it < SOLID } + 1
        return Rectangle(box.x, box.y + top, box.width, bottom - top)
    }

    /** How much of each pixel row in [box] is ink, from 0 to 1. */
    fun inkProfile(image: BufferedImage, box: Rectangle, paper: Int = paperColor(image, box)): DoubleArray {
        return DoubleArray(box.height) { y ->
            (0 until box.width).count { x ->
                abs(luminance(image.getRGB(box.x + x, box.y + y)) - luminance(paper)) > INK_THRESHOLD
            }.toDouble() / box.width
        }
    }

    /** The most common colour in [box], which is the background even on dense text. */
    fun paperColor(image: BufferedImage, box: Rectangle): Int =
        image.getRGB(box.x, box.y, box.width, box.height, null, 0, box.width)
            .toList().groupingBy { it }.eachCount().maxBy { it.value }.key

    private fun luminance(rgb: Int) =
        ((rgb shr 16 and 0xFF) * 299 + (rgb shr 8 and 0xFF) * 587 + (rgb and 0xFF) * 114) / 1000

    /** The character size that best fits all columns: the one whose grid lines cross the least ink. */
    fun characterSize(image: BufferedImage, columns: List<Rectangle>): Double {
        val profiles = columns.map { inkProfile(image, it) }
        val columnWidth = columns.map { it.width }.sorted()[columns.size / 2].toDouble()
        val sizes = generateSequence(columnWidth * 0.85) { it + 0.25 }.takeWhile { it <= columnWidth * 1.25 }
        return sizes.minBy { size ->
            profiles.sumOf { profile ->
                (0 until size.toInt()).minOf { start ->
                    generateSequence(start.toDouble()) { it + size }
                        .takeWhile { it < profile.size }
                        .sumOf { profile[it.toInt()] }
                }
            } * size // larger sizes make fewer cuts, so compare ink per cut
        }
    }

    /**
     * Cuts a column into characters, as pixel rows from its top. Prefers cuts through blank rows
     * and characters close to [size], since 二 and い have blank rows of their own.
     */
    fun split(profile: DoubleArray, size: Double): List<IntRange> {
        val shortest = (size * 0.5).toInt().coerceAtLeast(1)
        val longest = (size * 1.3).toInt().coerceAtLeast(shortest)
        val cost = DoubleArray(profile.size + 1) { Double.MAX_VALUE }
        val previous = IntArray(profile.size + 1)
        cost[0] = 0.0
        for (end in 1..profile.size) {
            val ink = if (end < profile.size) min(profile[end], profile[end - 1]) else 0.0
            for (length in 1..min(longest, end)) {
                val start = end - length
                // The box can cut off the first and last character, or their blank margin.
                val atEdge = start == 0 || end == profile.size
                if (length < shortest && !atEdge || cost[start] == Double.MAX_VALUE) continue
                val off = if (atEdge && length < size) 0.0 else (length - size) / size
                val total = cost[start] + ink + SIZE_PENALTY * off * off + if (atEdge) 0.0 else 0.01
                if (total < cost[end]) {
                    cost[end] = total
                    previous[end] = start
                }
            }
        }
        val cells = mutableListOf<IntRange>()
        var end = profile.size
        while (end > 0) {
            cells += previous[end] until end
            end = previous[end]
        }
        return cells.reversed().filter { rows -> rows.any { profile[it] > 0 } }
    }

    /** Lays [cells] out left to right, [CELLS_PER_STRIP] per row, each in a [size] square. */
    fun layOut(image: BufferedImage, cells: List<Rectangle>, size: Int, turned: Boolean): BufferedImage {
        val rows = (cells.size + CELLS_PER_STRIP - 1) / CELLS_PER_STRIP
        val strips = BufferedImage(size * CELLS_PER_STRIP, size * rows, BufferedImage.TYPE_INT_RGB)
        val g = strips.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
        val paper = paperColor(image, cells.reduce(Rectangle::union))
        g.color = Color(paper)
        g.fillRect(0, 0, strips.width, strips.height)
        cells.forEachIndexed { i, cell ->
            val tile = g.create(i % CELLS_PER_STRIP * size, i / CELLS_PER_STRIP * size, size, size) as Graphics2D
            // Brackets and dashes are turned clockwise in vertical text, so turn them back.
            if (turned) tile.rotate(-Math.PI / 2, size / 2.0, size / 2.0)
            val move = if (turned) Point(0, 0) else horizontalOffset(image, cell, paper, size)
            tile.drawImage(
                image.getSubimage(cell.x, cell.y, cell.width, cell.height),
                (size - cell.width) / 2 + move.x, (size - cell.height) / 2 + move.y, null
            )
            tile.dispose()
        }
        g.dispose()
        return strips
    }

    /**
     * 、 and 。 sit in the top right of their square in vertical text, but in the bottom left in
     * horizontal text. Returns how far to move them; other characters stay put.
     */
    private fun horizontalOffset(image: BufferedImage, cell: Rectangle, paper: Int, size: Int): Point {
        val ink = inkBounds(image, cell, paper)
        val margin = size / 10
        if (ink == null || max(ink.width, ink.height) > size * PUNCTUATION_RATIO) return Point(0, 0)
        if (ink.centerX <= cell.centerX || ink.centerY >= cell.y + size / 2.0) return Point(0, 0)
        val left = (size - cell.width) / 2 + ink.x - cell.x
        val bottom = (size - cell.height) / 2 + ink.y + ink.height - cell.y
        return Point(margin - left, size - margin - bottom)
    }

    /** Corrects characters that the recognizer mixes up but that differ in size or shape. */
    fun fixByShape(text: String, image: BufferedImage, cell: Rectangle, size: Double): String {
        val paper = paperColor(image, cell)
        // The stroke of a bracket can fall just outside the square.
        val margin = if (text in FLAT_MARKS) (size * 0.12).roundToInt() else 0
        val area = Rectangle(cell).apply { grow(margin, 0) }.intersection(Rectangle(0, 0, image.width, image.height))
        val ink = inkBounds(image, area, paper) ?: return text
        val small = LARGE_KANA.indexOf(text)
        return when {
            small >= 0 && max(ink.width, ink.height) < size * SMALL_KANA_RATIO -> SMALL_KANA[small].toString()
            // Only a dash is this thin and runs through the whole square.
            ink.width < size * 0.18 && ink.height > size * 0.9 -> "―"
            // A corner bracket, not a flat 一: it is taller, and has a stroke down one side.
            text in FLAT_MARKS && ink.height > size * 0.2 && ink.height < size * 0.6 && ink.width > size * 0.35 -> {
                val side = max(1, ink.width / 4)
                val left = inkProfile(image, Rectangle(ink.x, ink.y, side, ink.height), paper).sum()
                val right = inkProfile(image, Rectangle(ink.x + ink.width - side, ink.y, side, ink.height), paper).sum()
                if (right > left) "「" else "」"
            }
            else -> text
        }
    }

    private fun inkBounds(image: BufferedImage, cell: Rectangle, paper: Int): Rectangle? {
        var ink: Rectangle? = null
        for (y in cell.y until cell.y + cell.height) for (x in cell.x until cell.x + cell.width) {
            if (abs(luminance(image.getRGB(x, y)) - luminance(paper)) <= INK_THRESHOLD) continue
            ink = ink?.apply { add(x, y); add(x + 1, y + 1) } ?: Rectangle(x, y, 1, 1)
        }
        return ink
    }

    /** A square around each character. Columns at the edge of the image get narrower ones. */
    fun cellBoxes(box: Rectangle, rows: List<IntRange>, size: Double, image: Rectangle): List<Rectangle> {
        val width = max(size.roundToInt(), 1)
        return rows.map {
            Rectangle((box.centerX - width / 2.0).roundToInt(), box.y + it.first, width, it.last - it.first + 1)
                .intersection(image)
        }
    }
}
