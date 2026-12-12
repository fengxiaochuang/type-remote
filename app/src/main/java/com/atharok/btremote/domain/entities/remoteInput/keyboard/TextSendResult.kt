package com.atharok.btremote.domain.entities.remoteInput.keyboard

enum class TextSendResult {
    KEYSTROKES_SENT,
    PASTE_KEY_SENT,
    KEYBOARD_SEND_FAILED,
    RECEIVER_UNAVAILABLE,
    CLIPBOARD_REJECTED,
    TEXT_TOO_LONG,
    PASTE_KEY_FAILED;

    val accepted: Boolean get() = this == KEYSTROKES_SENT || this == PASTE_KEY_SENT
}
