package com.dmsadjt.kotoba.ocr

import java.awt.Color
import java.awt.Rectangle
import java.awt.image.BufferedImage
import kotlin.test.Test
import kotlin.test.assertEquals

class VerticalTextTest {
    @Test
    fun dropsFuriganaAndReadsRightToLeft() {
        val left = Rectangle(100, 0, 26, 700)
        val right = Rectangle(150, 0, 27, 500)
        val furigana = List(5) { Rectangle(130, it * 100, 13, 60) }
        assertEquals(listOf(right, left), VerticalText.mainColumns(furigana + left + right))
    }

    @Test
    fun dropsColumnsReportedTwice() {
        val column = Rectangle(805, 22, 25, 936)
        assertEquals(listOf(column), VerticalText.mainColumns(listOf(column, Rectangle(805, 23, 24, 935))))
    }

    @Test
    fun tellsBracketsFrom一() {
        fun read(vararg ink: Rectangle): String {
            val image = BufferedImage(24, 24, BufferedImage.TYPE_INT_RGB)
            val g = image.createGraphics()
            g.color = Color.WHITE
            g.fillRect(0, 0, 24, 24)
            g.color = Color.BLACK
            ink.forEach { g.fillRect(it.x, it.y, it.width, it.height) }
            return VerticalText.fixByShape("一", image, Rectangle(0, 0, 24, 24), 24.0)
        }
        assertEquals("「", read(Rectangle(8, 14, 13, 1), Rectangle(20, 14, 1, 8)))
        assertEquals("」", read(Rectangle(3, 9, 13, 1), Rectangle(3, 2, 1, 8)))
        assertEquals("一", read(Rectangle(1, 11, 22, 3)))
    }

    @Test
    fun keepsCharactersWithInnerGapsWhole() {
        // Three 20 px characters; the middle one is like 二, with a blank band inside.
        val profile = DoubleArray(60) { row ->
            when (row % 20) {
                0, 1, 18, 19 -> 0.0
                in 7..12 -> if (row / 20 == 1) 0.0 else 0.5
                else -> 0.5
            }
        }
        val cells = VerticalText.split(profile, 20.0)
        assertEquals(listOf(0, 1, 2), cells.map { (it.first + it.last) / 2 / 20 })
    }

    @Test
    fun findsNoCharactersInBlankColumn() {
        assertEquals(emptyList(), VerticalText.split(DoubleArray(60), 20.0))
    }

    @Test
    fun keepsCharactersInsideTheImage() {
        val image = Rectangle(0, 0, 100, 60)
        val column = Rectangle(90, 0, 10, 60)
        val cells = VerticalText.cellBoxes(column, listOf(0 until 26, 26 until 52), 26.0, image)
        assertEquals(cells, cells.map { it.intersection(image) })
    }
}
