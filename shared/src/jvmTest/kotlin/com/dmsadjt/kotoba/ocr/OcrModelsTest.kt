package com.dmsadjt.kotoba.ocr

import com.sun.net.httpserver.HttpServer
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.file.Files
import java.security.MessageDigest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OcrModelsTest {
    private val content = ByteArray(200_000) { it.toByte() }
    private val dir = Files.createTempDirectory("models").toFile()
    private var requests = 0
    private val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0).apply {
        createContext("/model") { exchange ->
            requests++
            exchange.sendResponseHeaders(200, content.size.toLong())
            exchange.responseBody.use { it.write(content) }
        }
        start()
    }

    @AfterTest
    fun cleanUp() {
        server.stop(0)
        dir.deleteRecursively()
    }

    private fun models(path: String = "/model", expected: ByteArray = content): OcrModels {
        val sha256 = MessageDigest.getInstance("SHA-256").digest(expected).joinToString("") { "%02x".format(it) }
        val url = "http://127.0.0.1:${server.address.port}$path"
        return OcrModels(dir, listOf(OcrModelFile("a.onnx", url, content.size.toLong(), sha256)))
    }

    @Test
    fun downloadsMissingModelsOnce() {
        val models = models()
        assertFalse(models.installed)
        models.download()
        assertTrue(models.installed)
        assertNull(models.progress)
        assertContentEquals(content, File(dir, "a.onnx").readBytes())

        models().download()
        assertEquals(1, requests)
    }

    @Test
    fun keepsNothingWhenTheFileIsWrong() {
        val models = models(expected = byteArrayOf(1))
        assertFailsWith<IOException> { models.download() }
        assertFalse(models.installed)
        assertNull(models.progress)
        assertEquals(emptyList(), dir.list()!!.toList())
    }

    @Test
    fun failsWhenTheServerRefuses() {
        assertFailsWith<IOException> { models(path = "/gone").download() }
        assertEquals(emptyList(), dir.list()!!.toList())
    }
}
