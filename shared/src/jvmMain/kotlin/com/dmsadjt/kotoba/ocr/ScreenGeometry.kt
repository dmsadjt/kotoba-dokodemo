package com.dmsadjt.kotoba.ocr

import java.awt.Dimension
import java.awt.Point
import java.awt.Rectangle

// Everything here is in AWT desktop coordinates, which already account for display scaling. Only the
// captured image is in physical pixels; see ScreenCapture.

private const val CAPTURE_W = 960
private const val CAPTURE_H = 544

/** The area to scan around [cursor], kept on its monitor. Null if the cursor is outside [region]. */
internal fun captureArea(cursor: Point, screen: Rectangle, region: Rectangle?): Rectangle? {
    val limit = if (region == null) screen else screen.intersection(region)
    if (!limit.contains(cursor)) return null
    val w = minOf(CAPTURE_W, limit.width)
    val h = minOf(CAPTURE_H, limit.height)
    return Rectangle(
        (cursor.x - w / 2).coerceIn(limit.x, limit.x + limit.width - w),
        (cursor.y - h / 2).coerceIn(limit.y, limit.y + limit.height - h),
        w, h
    )
}

/** Below and right of the cursor, flipped to the other side where it would leave the monitor. */
internal fun popupPosition(cursor: Point, size: Dimension, screen: Rectangle): Point {
    fun place(at: Int, gap: Int, length: Int, start: Int, end: Int): Int {
        val after = at + gap
        val position = if (after + length <= end) after else at - gap - length
        return position.coerceIn(start, maxOf(start, end - length))
    }
    return Point(
        place(cursor.x, 16, size.width, screen.x, screen.x + screen.width),
        place(cursor.y, 28, size.height, screen.y, screen.y + screen.height)
    )
}
