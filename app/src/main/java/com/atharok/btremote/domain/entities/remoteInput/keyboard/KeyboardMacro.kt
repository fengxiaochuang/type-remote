package com.atharok.btremote.domain.entities.remoteInput.keyboard

import com.atharok.btremote.domain.entities.remoteInput.keyboard.virtualKeyboard.EnglishUSVirtualKeyboardLayout

internal data class KeyboardMacro(val id: String, val events: List<MacroEvent>)

internal sealed interface MacroEvent {
    data class Text(val value: String) : MacroEvent
    data class Key(val key: KeyboardKey?, val modifiers: Int) : MacroEvent
}

internal val macroKeyboardLayout = EnglishUSVirtualKeyboardLayout()

private val macroCharacters = ("abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ" +
    "0123456789`-=[]\\;',./~!@#\$%^&*()_+{}|:\"<>? ").associateBy { character ->
    val report = macroKeyboardLayout.getKeyboardKey(character)
    val key = KeyboardKey.entries.takeWhile { it != KeyboardKey.KEY_SHIFT_LEFT }
        .first { it.byte == report[1] }
    MacroEvent.Key(key, report[0].toInt())
}

internal class MacroRecording {
    private val events = mutableListOf<MacroEvent>()
    private val text = StringBuilder()

    fun record(key: KeyboardKey?, modifiers: Int) {
        val stroke = MacroEvent.Key(key, modifiers)
        val character = macroCharacters[stroke]
        if (character != null) {
            text.append(character)
        } else {
            flushText()
            events.add(stroke)
        }
    }

    fun finish(): List<MacroEvent> {
        flushText()
        return events.toList()
    }

    private fun flushText() {
        if (text.isEmpty()) return
        events.add(MacroEvent.Text(text.toString()))
        text.clear()
    }
}
