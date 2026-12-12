package com.atharok.btremote.data.bluetooth

import com.atharok.btremote.common.utils.REMOTE_INPUT_NONE
import com.atharok.btremote.domain.entities.remoteInput.keyboard.KeyboardKey
import com.atharok.btremote.domain.entities.remoteInput.keyboard.KeyboardMacro
import com.atharok.btremote.domain.entities.remoteInput.keyboard.MacroEvent
import com.atharok.btremote.domain.entities.remoteInput.keyboard.macroKeyboardLayout
import com.atharok.btremote.domain.entities.remoteInput.keyboard.virtualKeyboard.VirtualKeyboardLayout

internal fun keyboardTextReports(
    text: String,
    layout: VirtualKeyboardLayout,
    appendEnter: Boolean = false
): List<ByteArray>? = buildList {
    text.replace("\r\n", "\n").replace('\r', '\n').forEach { character ->
        val report = when (character) {
            '\n' -> byteArrayOf(0, KeyboardKey.KEY_ENTER.byte)
            '\t' -> byteArrayOf(0, KeyboardKey.KEY_TAB.byte)
            else -> layout.getKeyboardKey(character)
        }
        if (report.contentEquals(REMOTE_INPUT_NONE)) return null
        add(report)
    }
    if (appendEnter) add(byteArrayOf(0, KeyboardKey.KEY_ENTER.byte))
}

internal fun keyboardMacroReports(macro: KeyboardMacro): List<ByteArray>? = buildList {
    for (event in macro.events) {
        when (event) {
            is MacroEvent.Text -> addAll(keyboardTextReports(event.value, macroKeyboardLayout) ?: return null)
            is MacroEvent.Key -> add(byteArrayOf(event.modifiers.toByte(), event.key?.byte ?: 0))
        }
    }
}

internal suspend fun sendKeyboardTextReports(
    reports: List<ByteArray>,
    send: (ByteArray) -> Boolean,
    pause: suspend () -> Unit
): Boolean {
    if (reports.isEmpty()) return false
    var releaseNeeded = false
    try {
        for (report in reports) {
            releaseNeeded = true
            if (!send(report)) return false
            pause()
            if (!send(REMOTE_INPUT_NONE)) return false
            releaseNeeded = false
            pause()
        }
        return true
    } finally {
        if (releaseNeeded) send(REMOTE_INPUT_NONE)
    }
}
