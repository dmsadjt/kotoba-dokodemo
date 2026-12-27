package com.dmsadjt.kotoba.ocr

import java.awt.Rectangle
import kotlin.test.Test
import kotlin.test.assertEquals

class MeikiOcrTest {
    private fun char(text: String, x: Int, width: Int, confidence: Float) =
        OcrChar(text, Rectangle(x, 0, width, 20), confidence)

    @Test
    fun keepsMostConfidentReadingPerSpotInReadingOrder() {
        val result = MeikiOcr.dropOverlaps(
            listOf(char("本", 20, 20, 0.8f), char("目", 1, 20, 0.4f), char("日", 0, 20, 0.9f))
        )
        assertEquals("日本", result.joinToString("") { it.text })
    }

    @Test
    fun keepsNeighboursThatBarelyTouch() {
        val result = MeikiOcr.dropOverlaps(listOf(char("食", 0, 20, 0.9f), char("べ", 16, 20, 0.8f)))
        assertEquals("食べ", result.joinToString("") { it.text })
    }
}
