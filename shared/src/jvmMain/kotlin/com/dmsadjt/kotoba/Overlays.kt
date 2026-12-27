package com.dmsadjt.kotoba

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.ApplicationScope
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.dmsadjt.kotoba.ocr.ScreenLookup
import com.dmsadjt.kotoba.ocr.popupPosition
import com.dmsadjt.kotoba.settings.SettingsStore
import com.dmsadjt.kotoba.theme.VhsColors
import com.dmsadjt.kotoba.viewmodel.LookupPopup
import com.dmsadjt.kotoba.viewmodel.OcrLookupViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import java.awt.Dimension
import java.awt.GraphicsEnvironment
import java.awt.Point
import java.awt.Rectangle
import java.awt.SystemTray
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Everything outside the main window. It belongs to the application, not to the main window's
 * content, so it keeps working while that window is hidden in the tray.
 */
@Composable
fun ApplicationScope.DesktopOverlays(onQuit: () -> Unit) {
    val ui = koinInject<DesktopUi>()
    val settingsStore = koinInject<SettingsStore>()
    val screenLookup = koinInject<ScreenLookup>()
    val viewModel = koinInject<OcrLookupViewModel>()

    val enabled = settingsStore.settings.screenLookup
    LaunchedEffect(enabled) {
        withContext(Dispatchers.IO) { screenLookup.setEnabled(enabled) }
    }

    if (SystemTray.isSupported()) KotobaTray(ui, settingsStore, onQuit)
    viewModel.popup?.let { popup ->
        key(popup) { PopupWindow(popup, settingsStore.settings.popupSeconds, viewModel) }
    }
    if (ui.selectingRegion) {
        RegionSelector(
            onSelected = { region ->
                settingsStore.update { it.copy(region = region) }
                ui.selectingRegion = false
            },
            onCancel = { ui.selectingRegion = false }
        )
    }
}

@Composable
private fun ApplicationScope.KotobaTray(ui: DesktopUi, settingsStore: SettingsStore, onQuit: () -> Unit) {
    val settings = settingsStore.settings
    Tray(
        icon = TapeIcon,
        tooltip = "Kotoba",
        onAction = { ui.open() },
        menu = {
            Item("Open Kotoba", onClick = { ui.open() })
            CheckboxItem(
                "Screen lookup (${settings.hotkey.label})",
                checked = settings.screenLookup,
                onCheckedChange = { on -> settingsStore.update { it.copy(screenLookup = on) } }
            )
            Item("Select region...", onClick = { ui.selectingRegion = true })
            Item(
                "Clear region",
                enabled = settings.region != null,
                onClick = { settingsStore.update { it.copy(region = null) } }
            )
            Item("Settings", onClick = { ui.open("settings") })
            Separator()
            Item("Quit", onClick = onQuit)
        }
    )
}

@Composable
private fun PopupWindow(popup: LookupPopup, seconds: Int, viewModel: OcrLookupViewModel) {
    val size = remember {
        val height = if (popup.entries.isEmpty()) 130 else (140 + popup.entries.size.coerceAtMost(3) * 90)
        Dimension(340, height.coerceAtMost(420))
    }
    val position = remember {
        val devices = GraphicsEnvironment.getLocalGraphicsEnvironment()
        val screens = devices.screenDevices.map { it.defaultConfiguration.bounds }
        val main = devices.defaultScreenDevice.defaultConfiguration.bounds
        val cursor = popup.cursor
        if (cursor == null) {
            Point(main.x + (main.width - size.width) / 2, main.y + (main.height - size.height) / 2)
        } else {
            popupPosition(cursor, size, screens.firstOrNull { it.contains(cursor) } ?: main)
        }
    }
    // Always an absolute position, which the ticket needs for dragging.
    val windowState = rememberWindowState(
        size = DpSize(size.width.dp, size.height.dp),
        position = WindowPosition(position.x.dp, position.y.dp)
    )

    Window(
        onCloseRequest = viewModel::clearResults,
        state = windowState,
        // At the cursor, it must not take focus from the game or video being read.
        focusable = popup.cursor == null,
        alwaysOnTop = true,
        undecorated = true,
        resizable = false,
        title = "Kotoba Lookup"
    ) {
        val interaction = remember { MutableInteractionSource() }
        val hovered by interaction.collectIsHoveredAsState()
        LaunchedEffect(hovered) {
            if (!hovered) {
                delay(seconds * 1000L)
                viewModel.clearResults()
            }
        }
        MaterialTheme {
            Box(Modifier.fillMaxSize().hoverable(interaction)) {
                OcrResultTicket(
                    entries = popup.entries,
                    message = popup.message,
                    onDismiss = viewModel::clearResults,
                    onSave = viewModel::saveMemo,
                    windowState = windowState
                )
            }
        }
    }
}

/** Dims every monitor; drag a box on one of them. Esc, or a tiny box, cancels. */
@Composable
private fun RegionSelector(onSelected: (Rectangle) -> Unit, onCancel: () -> Unit) {
    val screens = remember {
        GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.map { it.defaultConfiguration.bounds }
    }
    screens.forEach { screen ->
        Window(
            onCloseRequest = onCancel,
            state = rememberWindowState(
                position = WindowPosition(screen.x.dp, screen.y.dp),
                size = DpSize(screen.width.dp, screen.height.dp)
            ),
            undecorated = true,
            transparent = true,
            resizable = false,
            alwaysOnTop = true,
            title = "Kotoba Region",
            onKeyEvent = { event -> (event.key == Key.Escape).also { if (it) onCancel() } }
        ) {
            var start by remember { mutableStateOf(Offset.Zero) }
            var end by remember { mutableStateOf(Offset.Zero) }
            val box = Rect(minOf(start.x, end.x), minOf(start.y, end.y), maxOf(start.x, end.x), maxOf(start.y, end.y))

            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)).pointerInput(Unit) {
                    // Not detectDragGestures: it starts the box only after the mouse has moved a bit.
                    awaitEachGesture {
                        start = awaitFirstDown().position
                        end = start
                        drag(currentEvent.changes.first().id) { end = it.position }
                        // Pointer positions are physical pixels; the region is in desktop units.
                        val region = Rectangle(
                            screen.x + (minOf(start.x, end.x) / density).roundToInt(),
                            screen.y + (minOf(start.y, end.y) / density).roundToInt(),
                            (abs(end.x - start.x) / density).roundToInt(),
                            (abs(end.y - start.y) / density).roundToInt()
                        )
                        if (region.width >= MIN_REGION && region.height >= MIN_REGION) onSelected(region) else onCancel()
                    }
                }
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    drawRect(VhsColors.Amber.copy(alpha = 0.25f), box.topLeft, box.size)
                    drawRect(VhsColors.Amber, box.topLeft, box.size, style = Stroke(2.dp.toPx()))
                }
                Text(
                    "Drag over the area to scan. Esc to cancel.",
                    color = VhsColors.Cream,
                    fontSize = 18.sp,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 40.dp)
                )
            }
        }
    }
}

private const val MIN_REGION = 30

/** A small cassette, readable at tray size. */
private object TapeIcon : Painter() {
    override val intrinsicSize = Size(32f, 32f)

    override fun DrawScope.onDraw() {
        val u = size.width / 16f
        drawRect(VhsColors.Red, Offset(0f, 3 * u), Size(16 * u, 10 * u))
        drawRect(VhsColors.Cream, Offset(2 * u, 5 * u), Size(12 * u, 6 * u))
        drawCircle(VhsColors.Ink, 2 * u, Offset(5 * u, 8 * u))
        drawCircle(VhsColors.Ink, 2 * u, Offset(11 * u, 8 * u))
    }
}
