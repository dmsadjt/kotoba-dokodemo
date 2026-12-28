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
import java.io.IOException

/** Hotkey -> capture around the mouse -> OCR -> popup for the word under the mouse. */
class ScreenLookup(
    private val settingsStore: SettingsStore,
    private val viewModel: OcrLookupViewModel,
    private val models: OcrModels
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val scanning = Mutex()
    private val preparing = Mutex()
    private val ocr = lazy { MeikiOcr(models.dir) }
    private val globalHotkey = GlobalHotkey({ settingsStore.settings.hotkey }, ::scanAtCursor)

    fun setEnabled(enabled: Boolean) {
        try {
            globalHotkey.setEnabled(enabled)
        } catch (e: NativeHookException) {
            settingsStore.update { it.copy(screenLookup = false) }
            viewModel.showMessage(hookFailure(e), null)
            return
        }
        if (enabled) scope.launch { prepareModels() }
    }

    private fun prepareModels() {
        if (!preparing.tryLock()) return // already downloading
        try {
            if (!models.installed) {
                models.download()
                viewModel.showMessage(
                    "Screen lookup is ready. Point at a word and press ${settingsStore.settings.hotkey.label}.", null
                )
            }
            // Load the models now so the first press is quick. A failure is shown on that press.
            runCatching { ocr.value }
        } catch (e: IOException) {
            settingsStore.update { it.copy(screenLookup = false) }
            viewModel.showMessage(
                "The OCR models could not be downloaded: ${e.message ?: e}. Turn screen lookup on to try again.", null
            )
        } finally {
            preparing.unlock()
        }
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
        viewModel.showMessage(hookFailure(e), null)
    }

    private fun hookFailure(e: NativeHookException) =
        "The global hotkey could not start: ${e.message}" +
            if (IS_MAC) " Allow Kotoba in System Settings > Privacy & Security > Accessibility, then try again." else ""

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
        models.progress?.let { percent ->
            return viewModel.showMessage("Still downloading the OCR models ($percent%).", cursor)
        }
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
            OcrHit.Nothing -> viewModel.showMessage(
                // Without this permission macOS captures only the wallpaper, and reports no error.
                "No text found under the mouse." +
                    if (IS_MAC) " Kotoba also needs Screen Recording permission in System Settings." else "",
                cursor
            )
        }
    }

    /** In physical pixels: on a scaled display the image is larger than [area]. */
    private fun capture(area: Rectangle): BufferedImage =
        Robot().createMultiResolutionScreenCapture(area).resolutionVariants.last() as BufferedImage

    private companion object {
        const val POPUP_HIDE_MS = 120L
        val IS_MAC = System.getProperty("os.name").startsWith("Mac")
    }
}
