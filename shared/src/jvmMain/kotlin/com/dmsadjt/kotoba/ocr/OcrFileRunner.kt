package com.dmsadjt.kotoba.ocr

import java.awt.BasicStroke
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.system.exitProcess
import kotlin.system.measureNanoTime

/** Manual OCR check: `gradlew :desktopApp:ocrFile --args="input.png [boxes.png]"`. */
fun main(args: Array<String>) {
    if (args.isEmpty()) fail("Usage: ocrFile --args=\"input.png [boxes.png]\"")
    val input = File(args[0])
    val output = args.getOrNull(1)?.let(::File)
    if (output?.exists() == true) fail("Already exists, not overwriting: $output")
    val image = (if (input.isFile) ImageIO.read(input) else null) ?: fail("Not a readable image: $input")

    var ocr: MeikiOcr
    val loadTime = measureNanoTime { ocr = MeikiOcr() }
    ocr.use {
        var result: OcrResult
        val firstTime = measureNanoTime { result = ocr.read(image) }
        val laterTimes = List(10) { measureNanoTime { ocr.read(image) } }.sorted()

        println("${image.width}x${image.height}, ${result.lines.size} lines, ${result.columns.size} columns")
        println("load ${ms(loadTime)}, first scan ${ms(firstTime)}, median of 10 more ${ms(laterTimes[5])}")
        (result.lines + result.columns).forEach { line ->
            println()
            println("${line.text}   [${line.box.x},${line.box.y} ${line.box.width}x${line.box.height}]")
            println(line.chars.joinToString(" ") { "${it.text}@${it.box.x}-${it.box.x + it.box.width}(${"%.2f".format(it.confidence)})" })
        }
        if (output != null) {
            ImageIO.write(drawBoxes(image, result), "png", output)
            println("\nBoxes drawn to $output")
        }
    }
}

private fun drawBoxes(image: BufferedImage, result: OcrResult): BufferedImage {
    val copy = BufferedImage(image.width, image.height, BufferedImage.TYPE_INT_RGB)
    val g = copy.createGraphics()
    g.drawImage(image, 0, 0, null)
    g.stroke = BasicStroke(1f)
    g.color = Color.RED
    (result.lines + result.columns).forEach { line -> line.chars.forEach { g.draw(it.box) } }
    g.dispose()
    return copy
}

private fun ms(nanos: Long) = "${nanos / 1_000_000} ms"

private fun fail(message: String): Nothing {
    System.err.println(message)
    exitProcess(1)
}
