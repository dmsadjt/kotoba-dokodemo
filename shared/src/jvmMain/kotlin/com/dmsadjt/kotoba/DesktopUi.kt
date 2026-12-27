package com.dmsadjt.kotoba

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Window state shared by the main window, the tray menu and the settings screen. */
class DesktopUi {
    var mainVisible by mutableStateOf(true)
    var screen by mutableStateOf("lookup")
    var selectingRegion by mutableStateOf(false)

    fun open(screen: String = this.screen) {
        this.screen = screen
        mainVisible = true
    }
}
