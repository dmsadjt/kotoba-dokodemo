package com.dmsadjt.kotoba.settings

import com.dmsadjt.kotoba.hotkey.Hotkey
import java.awt.Rectangle
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class SettingsStoreTest {
    private val file = File.createTempFile("settings", ".properties")

    @AfterTest
    fun cleanUp() {
        file.delete()
    }

    @Test
    fun settingsSurviveARestart() {
        val changed = Settings(true, Hotkey(30, 2), Rectangle(-1280, 10, 300, 200), 12, false)
        SettingsStore(file).update { changed }
        assertEquals(changed, SettingsStore(file).settings)
    }

    @Test
    fun damagedValuesFallBackToDefaults() {
        file.writeText("hotkey=oops\nregion=1,2\npopupSeconds=x\nscreenLookup=maybe")
        assertEquals(Settings(), SettingsStore(file).settings)
    }
}
