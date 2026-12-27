package com.dmsadjt.kotoba.ocr

import java.awt.Dimension
import java.awt.Point
import java.awt.Rectangle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ScreenGeometryTest {
    private val main = Rectangle(0, 0, 1920, 1080)
    private val left = Rectangle(-1280, 0, 1280, 720)
    private val popup = Dimension(340, 410)

    @Test
    fun captureIsCentredOnTheCursor() =
        assertEquals(Rectangle(480, 228, 960, 544), captureArea(Point(960, 500), main, null))

    @Test
    fun captureStaysOnTheCursorsMonitor() =
        assertEquals(Rectangle(-960, 176, 960, 544), captureArea(Point(-1, 719), left, null))

    @Test
    fun captureStaysInsideTheRegion() {
        val region = Rectangle(100, 800, 600, 200)
        assertEquals(region, captureArea(Point(120, 820), main, region))
        assertNull(captureArea(Point(50, 820), main, region))
    }

    @Test
    fun regionOnAnUnpluggedMonitorIsOutside() =
        assertNull(captureArea(Point(10, 10), main, Rectangle(-1000, 0, 500, 500)))

    @Test
    fun popupOpensBelowRightOfTheCursor() =
        assertEquals(Point(116, 128), popupPosition(Point(100, 100), popup, main))

    @Test
    fun popupStaysOnItsMonitorWithoutCoveringTheCursor() {
        for (screen in listOf(main, left)) {
            val cursor = Point(screen.x + screen.width - 1, screen.y + screen.height - 1)
            val box = Rectangle(popupPosition(cursor, popup, screen), popup)
            assertTrue(screen.contains(box), "$box")
            assertTrue(!box.contains(cursor), "$box")
        }
    }
}
