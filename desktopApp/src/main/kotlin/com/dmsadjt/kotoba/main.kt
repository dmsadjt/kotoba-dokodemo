package com.dmsadjt.kotoba

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import com.dmsadjt.kotoba.db.appModule
import com.dmsadjt.kotoba.db.jvmModule
import com.dmsadjt.kotoba.settings.SettingsStore
import org.koin.compose.koinInject
import org.koin.core.context.startKoin
import java.awt.SystemTray

fun main() {
    startKoin {
        modules(jvmModule, appModule)
    }

    application {
        val ui = koinInject<DesktopUi>()
        val settingsStore = koinInject<SettingsStore>()

        Window(
            onCloseRequest = {
                if (settingsStore.settings.closeToTray && SystemTray.isSupported()) {
                    ui.mainVisible = false
                } else {
                    exitApplication()
                }
            },
            visible = ui.mainVisible,
            title = "Kotoba",
        ) {
            App()
        }

        DesktopOverlays(onQuit = ::exitApplication)
    }
}
