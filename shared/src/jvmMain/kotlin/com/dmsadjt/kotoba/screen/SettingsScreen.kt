package com.dmsadjt.kotoba.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dmsadjt.kotoba.DesktopUi
import com.dmsadjt.kotoba.ocr.OcrModels
import com.dmsadjt.kotoba.ocr.ScreenLookup
import com.dmsadjt.kotoba.settings.SettingsStore
import com.dmsadjt.kotoba.theme.VhsCard
import com.dmsadjt.kotoba.theme.VhsColors
import com.dmsadjt.kotoba.theme.hardShadow
import com.dmsadjt.kotoba.theme.stampShape
import org.koin.compose.koinInject
import java.awt.Desktop
import java.io.File

@Composable
fun SettingsScreen(
    store: SettingsStore = koinInject(),
    screenLookup: ScreenLookup = koinInject(),
    ui: DesktopUi = koinInject(),
    models: OcrModels = koinInject()
) {
    val settings = store.settings
    var recording by remember { mutableStateOf(false) }
    // Leaving mid-recording must not swallow the next key pressed elsewhere.
    DisposableEffect(Unit) { onDispose { if (recording) screenLookup.cancelRecording() } }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            "SETTINGS",
            color = VhsColors.Ink,
            fontWeight = FontWeight.Black,
            letterSpacing = 2.sp,
            fontSize = 22.sp
        )

        val progress = models.progress
        SettingRow(
            "Screen lookup",
            when {
                progress != null -> "Downloading the OCR models: $progress%"
                !models.installed -> "The first time, this downloads the OCR models (33 MB) from Hugging Face"
                else -> "Point at a word and press the hotkey"
            }
        ) {
            StampButton(if (settings.screenLookup) "ON" else "OFF", active = settings.screenLookup) {
                store.update { it.copy(screenLookup = !it.screenLookup) }
            }
        }
        SettingRow("Hotkey", if (recording) "Press a key or combination. Esc cancels." else "The app you are using also receives it") {
            StampButton(if (recording) "PRESS A KEY..." else settings.hotkey.label, active = recording) {
                if (!recording) {
                    recording = true
                    screenLookup.recordHotkey { hotkey ->
                        if (hotkey != null) store.update { it.copy(hotkey = hotkey) }
                        recording = false
                    }
                }
            }
        }
        SettingRow(
            "Scan region",
            settings.region?.let { "${it.width} x ${it.height} at ${it.x}, ${it.y}" } ?: "Anywhere on screen"
        ) {
            if (settings.region != null) {
                StampButton("CLEAR") { store.update { it.copy(region = null) } }
            }
            StampButton("SELECT") { ui.selectingRegion = true }
        }
        SettingRow("Popup time", "${settings.popupSeconds} seconds. It stays open while the mouse is on it.") {
            fun change(by: Int) = store.update {
                it.copy(popupSeconds = (it.popupSeconds + by).coerceIn(SettingsStore.POPUP_SECONDS))
            }
            StampButton("−") { change(-1) }
            StampButton("＋") { change(1) }
        }
        SettingRow("Keep running in the tray", "Closing the window hides it. Quit from the tray icon.") {
            StampButton(if (settings.closeToTray) "ON" else "OFF", active = settings.closeToTray) {
                store.update { it.copy(closeToTray = !it.closeToTray) }
            }
        }
        SettingRow("Credits", "Dictionary: JMdict by the EDRDG (CC BY-SA 4.0). OCR: meiki by rtr46.") {
            // Only the installed app has this folder.
            val notices = System.getProperty("compose.application.resources.dir")?.let(::File)
            if (notices?.isDirectory == true && Desktop.isDesktopSupported()) {
                StampButton("LICENSES") { runCatching { Desktop.getDesktop().open(notices) } }
            }
        }
    }
}

@Composable
private fun SettingRow(title: String, detail: String, controls: @Composable () -> Unit) {
    VhsCard(modifier = Modifier.fillMaxWidth(), fill = VhsColors.Cream) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = VhsColors.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(detail, color = VhsColors.Ink.copy(alpha = 0.6f), fontSize = 12.sp)
            }
            controls()
        }
    }
}

@Composable
private fun StampButton(label: String, active: Boolean = false, onClick: () -> Unit) {
    Text(
        label,
        color = if (active) VhsColors.Cream else VhsColors.Ink,
        fontWeight = FontWeight.Black,
        fontSize = 12.sp,
        modifier = Modifier
            .hardShadow(stampShape(6.dp), offset = 3.dp)
            .background(if (active) VhsColors.Teal else VhsColors.Amber, stampShape(6.dp))
            .border(2.dp, VhsColors.Ink, stampShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    )
}
