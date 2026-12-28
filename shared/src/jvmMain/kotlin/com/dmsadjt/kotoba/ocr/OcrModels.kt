package com.dmsadjt.kotoba.ocr

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/** [url] is pinned to one version, so the file always matches [sha256]. */
class OcrModelFile(val name: String, val url: String, val size: Long, val sha256: String)

/** Gets the OCR models, which are too large and separately licensed to ship with the app. */
class OcrModels(
    val dir: File = MeikiOcr.defaultModelDir,
    private val files: List<OcrModelFile> = MEIKI
) {
    /** From 0 to 100 while downloading, otherwise null. */
    var progress by mutableStateOf<Int?>(null)
        private set

    var installed by mutableStateOf(missing().isEmpty())
        private set

    private fun missing() = files.filter { !File(dir, it.name).isFile }

    /** Blocks until every missing model is in place. Throws IOException if one can't be downloaded. */
    @Synchronized
    fun download() {
        val missing = missing()
        val total = missing.sumOf { it.size }
        var done = 0L
        try {
            dir.mkdirs()
            for (file in missing) {
                progress = (done * 100 / total).toInt()
                fetch(file) { received -> progress = ((done + received) * 100 / total).toInt().coerceAtMost(100) }
                done += file.size
            }
            installed = true
        } finally {
            progress = null
        }
    }

    private fun fetch(file: OcrModelFile, onProgress: (Long) -> Unit) {
        val part = File(dir, "${file.name}.part")
        val connection = URI(file.url).toURL().openConnection() as HttpURLConnection
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS
        try {
            if (connection.responseCode != 200) throw IOException("the server answered ${connection.responseCode}")
            val digest = MessageDigest.getInstance("SHA-256")
            connection.inputStream.use { input ->
                part.outputStream().use { output ->
                    val buffer = ByteArray(1 shl 16)
                    var received = 0L
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        digest.update(buffer, 0, n)
                        received += n
                        if (received > file.size) break // not the expected file
                        onProgress(received)
                    }
                }
            }
            val sha256 = digest.digest().joinToString("") { "%02x".format(it) }
            if (sha256 != file.sha256) throw IOException("${file.name} arrived incomplete or changed")
            // Only a checked file gets its real name, so a stopped download is never mistaken for one.
            Files.move(part.toPath(), File(dir, file.name).toPath(), StandardCopyOption.REPLACE_EXISTING)
        } finally {
            connection.disconnect()
            part.delete()
        }
    }

    private companion object {
        const val TIMEOUT_MS = 20_000
        const val HUGGING_FACE = "https://huggingface.co/rtr46"

        val MEIKI = listOf(
            OcrModelFile(
                MeikiOcr.DETECT_MODEL,
                "$HUGGING_FACE/meiki.text.detect.v0/resolve/a9cffa4f60cbf72ddb87edf19c6f98a01cd042e6/${MeikiOcr.DETECT_MODEL}",
                14_503_825,
                "40b6a016667745cae7d3055929ae3b8b1e7716aac795f5904cd3c2c7c3b8404b"
            ),
            OcrModelFile(
                MeikiOcr.RECOGNIZE_MODEL,
                "$HUGGING_FACE/meiki.txt.recognition.v0/resolve/a28cf5874dc2438ebb1c86336be26bcec51e3375/${MeikiOcr.RECOGNIZE_MODEL}",
                18_593_254,
                "3e96bc772fbee9717e536a6353032bb944c3382dd2f6960ef4890decda43b000"
            )
        )
    }
}
