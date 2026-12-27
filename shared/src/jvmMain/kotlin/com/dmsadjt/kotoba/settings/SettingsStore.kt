package com.dmsadjt.kotoba.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dmsadjt.kotoba.hotkey.Hotkey
import java.awt.Rectangle
import java.io.File
import java.util.Properties

data class Settings(
    val screenLookup: Boolean = false,
    val hotkey: Hotkey = Hotkey.DEFAULT,
    /** Only scan inside this area (desktop coordinates); null scans anywhere. */
    val region: Rectangle? = null,
    val popupSeconds: Int = 6,
    val closeToTray: Boolean = true
)

class SettingsStore(
    private val file: File = File(System.getProperty("user.home"), ".kotoba/settings.properties")
) {
    var settings by mutableStateOf(load())
        private set

    @Synchronized
    fun update(change: (Settings) -> Settings) {
        settings = change(settings)
        save(settings)
    }

    private fun load(): Settings {
        val p = Properties()
        if (file.isFile) file.inputStream().use(p::load)
        val defaults = Settings()
        val hotkey = p.ints("hotkey", 2)?.let { Hotkey(it[0], it[1]) }
        val region = p.ints("region", 4)?.let { Rectangle(it[0], it[1], it[2], it[3]) }
        return Settings(
            screenLookup = p.getProperty("screenLookup")?.toBooleanStrictOrNull() ?: defaults.screenLookup,
            hotkey = hotkey ?: defaults.hotkey,
            region = region?.takeIf { it.width > 0 && it.height > 0 },
            popupSeconds = p.getProperty("popupSeconds")?.toIntOrNull()?.coerceIn(POPUP_SECONDS)
                ?: defaults.popupSeconds,
            closeToTray = p.getProperty("closeToTray")?.toBooleanStrictOrNull() ?: defaults.closeToTray
        )
    }

    private fun save(s: Settings) {
        val p = Properties()
        p["screenLookup"] = s.screenLookup.toString()
        p["hotkey"] = "${s.hotkey.keyCode},${s.hotkey.modifiers}"
        s.region?.let { p["region"] = "${it.x},${it.y},${it.width},${it.height}" }
        p["popupSeconds"] = s.popupSeconds.toString()
        p["closeToTray"] = s.closeToTray.toString()
        file.absoluteFile.parentFile.mkdirs()
        file.outputStream().use { p.store(it, null) }
    }

    /** Null when missing or damaged, so a bad file falls back to the default. */
    private fun Properties.ints(key: String, count: Int): List<Int>? =
        getProperty(key)?.split(",")?.mapNotNull { it.trim().toIntOrNull() }?.takeIf { it.size == count }

    companion object {
        val POPUP_SECONDS = 2..30
    }
}
