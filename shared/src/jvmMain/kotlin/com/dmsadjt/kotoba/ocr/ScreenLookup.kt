package com.dmsadjt.kotoba.ocr

import com.dmsadjt.kotoba.hotkey.GlobalHotkey
import com.dmsadjt.kotoba.hotkey.Hotkey
import com.dmsadjt.kotoba.settings.SettingsStore
import com.dmsadjt.kotoba.viewmodel.OcrLookupViewModel
import com.github.kwhat.jnativehook.NativeHookException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import java.awt.MouseInfo
import java.awt.Point
import java.awt.Rectangle
import java.awt.Robot
import java.awt.image.BufferedImage

/** Hotkey -> capture around the mouse -> OCR -> popup for the word under the mouse. */
class ScreenLookup(
    private val settingsStore: SettingsStore,
    private val viewModel: OcrLookupViewModel
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val scanning = Mutex()
    private val ocr = lazy { MeikiOcr() }
    private val globalHotkey = GlobalHotkey({ settingsStore.settings.hotkey }, ::scanAtCursor)

    fun setEnabled(enabled: Boolean) {
        try {
            globalHotkey.setEnabled(enabled)
        } catch (e: NativeHookException) {
            settingsStore.update { it.copy(screenLookup = false) }
            viewModel.showMessage("The global hotkey could not start: ${e.message}", null)
            return
        }
        // Load the models now so the first press is quick. A failure is shown on that press.
        if (enabled) scope.launch { runCatching { ocr.value } }
    }

    fun recordHotkey(onDone: (Hotkey?) -> Unit) = try {
        globalHotkey.record { hotkey ->
            scope.launch {
                globalHotkey.updateHook()
                onDone(hotkey)
            }
        }
    } catch (e: NativeHookException) {
        globalHotkey.cancelRecording()
        onDone(null)
        viewModel.showMessage("The global hotkey could not start: ${e.message}", null)
    }

    fun cancelRecording() = globalHotkey.cancelRecording()

    private fun scanAtCursor() {
        if (!scanning.tryLock()) return // still busy with the previous press
        scope.launch {
            var cursor: Point? = null
            try {
                val pointer = MouseInfo.getPointerInfo() ?: return@launch
                cursor = pointer.location
                scan(pointer.location, pointer.device.defaultConfiguration.bounds)
            } catch (e: Exception) {
                viewModel.showMessage("Screen lookup failed: ${e.message}", cursor)
            } finally {
                scanning.unlock()
            }
        }
    }

    private suspend fun scan(cursor: Point, screen: Rectangle) {
        if (viewModel.popup != null) {
            viewModel.clearResults()
            delay(POPUP_HIDE_MS) // or the old popup would be in the capture
        }
        val area = captureArea(cursor, screen, settingsStore.settings.region)
            ?: return viewModel.showMessage("The mouse is outside the selected region.", cursor)

        val image = capture(area)
        val x = (cursor.x - area.x) * image.width / area.width
        val y = (cursor.y - area.y) * image.height / area.height
        when (val hit = ocr.value.readAt(image, x, y)) {
            is OcrHit.Text -> viewModel.showWordAt(
                hit.line.text, hit.line.chars.take(hit.charIndex).sumOf { it.text.length }, cursor
            )
            OcrHit.Nothing -> viewModel.showMessage("No text found under the mouse.", cursor)
        }
    }

    /** In physical pixels: on a scaled display the image is larger than [area]. */
    private fun capture(area: Rectangle): BufferedImage =
        Robot().createMultiResolutionScreenCapture(area).resolutionVariants.last() as BufferedImage

    private companion object {
        const val POPUP_HIDE_MS = 120L
    }
}
