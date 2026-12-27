package com.dmsadjt.kotoba.hotkey

import com.github.kwhat.jnativehook.GlobalScreen
import com.github.kwhat.jnativehook.NativeInputEvent
import com.github.kwhat.jnativehook.keyboard.NativeKeyEvent
import com.github.kwhat.jnativehook.keyboard.NativeKeyListener
import java.io.File
import java.util.logging.Level
import java.util.logging.Logger

/** [keyCode] and [modifiers] use JNativeHook's values, with left and right modifiers treated alike. */
data class Hotkey(val keyCode: Int, val modifiers: Int = 0) {
    val label: String
        get() = listOf(NativeInputEvent.getModifiersText(modifiers), NativeKeyEvent.getKeyText(keyCode))
            .filter { it.isNotEmpty() }
            .joinToString("+")

    companion object {
        val DEFAULT = Hotkey(NativeKeyEvent.VC_F8)

        private val MODIFIERS = listOf(
            NativeInputEvent.CTRL_MASK, NativeInputEvent.SHIFT_MASK,
            NativeInputEvent.ALT_MASK, NativeInputEvent.META_MASK
        )

        /** Folds left/right into one, and ignores Caps Lock, Num Lock and mouse buttons. */
        fun of(keyCode: Int, rawModifiers: Int) =
            Hotkey(keyCode, MODIFIERS.filter { rawModifiers and it != 0 }.sum())
    }
}

/**
 * Listens for one hotkey while any app has focus. The hook is only installed while needed, and
 * keys other than the hotkey are ignored. The focused app still receives the key too.
 */
class GlobalHotkey(private val hotkey: () -> Hotkey, private val onPressed: () -> Unit) {
    private var enabled = false
    @Volatile private var recorder: ((Hotkey?) -> Unit)? = null
    private var heldKey: Int? = null

    private val listener = object : NativeKeyListener {
        override fun nativeKeyPressed(event: NativeKeyEvent) {
            if (event.keyCode == heldKey) return // key repeat
            heldKey = event.keyCode
            val pressed = Hotkey.of(event.keyCode, event.modifiers)
            val record = recorder
            when {
                record == null -> if (enabled && pressed == hotkey()) onPressed()
                event.keyCode in MODIFIER_KEYS -> Unit // wait for the main key
                else -> {
                    recorder = null
                    record(pressed.takeIf { it.keyCode != NativeKeyEvent.VC_ESCAPE })
                }
            }
        }

        override fun nativeKeyReleased(event: NativeKeyEvent) {
            if (event.keyCode == heldKey) heldKey = null
        }
    }

    /** Throws NativeHookException if the system refuses the hook. */
    @Synchronized
    fun setEnabled(value: Boolean) {
        enabled = value
        updateHook()
    }

    /** Passes the next key combination to [onDone], or null for Esc. Call [updateHook] afterwards. */
    @Synchronized
    fun record(onDone: (Hotkey?) -> Unit) {
        recorder = onDone
        updateHook()
    }

    @Synchronized
    fun cancelRecording() {
        recorder = null
        updateHook()
    }

    /** Must not be called from the hook's own thread. */
    @Synchronized
    fun updateHook() {
        val needed = enabled || recorder != null
        if (needed == GlobalScreen.isNativeHookRegistered()) return
        if (needed) {
            // JNativeHook reuses its old dispatcher after a restart, although unregistering has shut it
            // down, and every key is lost. It only creates a new one when there is none.
            GlobalScreen.setEventDispatcher(null)
            GlobalScreen.registerNativeHook()
            GlobalScreen.addNativeKeyListener(listener)
        } else {
            GlobalScreen.removeNativeKeyListener(listener)
            GlobalScreen.unregisterNativeHook()
            heldKey = null
        }
    }

    private companion object {
        init {
            // The default is next to the jar, which is read-only once installed.
            val dir = File(System.getProperty("user.home"), ".kotoba/native").apply { mkdirs() }
            System.setProperty("jnativehook.lib.path", dir.path)
            Logger.getLogger("com.github.kwhat.jnativehook").level = Level.WARNING
        }

        val MODIFIER_KEYS = setOf(
            NativeKeyEvent.VC_CONTROL, NativeKeyEvent.VC_SHIFT, NativeKeyEvent.VC_ALT, NativeKeyEvent.VC_META
        )
    }
}
