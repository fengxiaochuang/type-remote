package com.atharok.btremote.ui.views.keyboard

import com.atharok.btremote.domain.entities.remoteInput.keyboard.KeyboardKey

internal class PcKeyboardInput(
    private val send: (ByteArray) -> Unit,
    private val stickyChanged: (Int) -> Unit,
    var onStroke: (KeyboardKey?, Int) -> Unit = { _, _ -> }
) {
    private var held = 0
    private var used = 0
    private var sticky = 0
    private var activeModifiers = 0
    private var activeKey: KeyboardKey? = null
    private var movingCursor = false

    fun modifierDown(mask: Int) {
        held = held or mask
        used = used and mask.inv()
        activeKey?.let {
            used = used or mask
            emit(held or activeModifiers, it.byte)
        }
    }

    fun modifierUp(mask: Int, longPress: Boolean, cancelled: Boolean = false) {
        if (held and mask == 0) return
        held = held and mask.inv()
        val wasUsed = used and mask != 0
        used = used and mask.inv()
        if (activeKey != null) {
            emit(held or activeModifiers, activeKey?.byte ?: 0)
        } else if (!cancelled && !wasUsed) {
            if (longPress) updateSticky(sticky xor mask)
            else {
                onStroke(null, held or mask)
                emit(held or mask, 0)
                emit(held, 0)
            }
        }
    }

    fun keyDown(key: KeyboardKey) {
        if (movingCursor) return
        used = used or held
        if (activeKey != null) emit(0, 0)
        activeKey = key
        activeModifiers = sticky
        updateSticky(0)
        onStroke(key, held or activeModifiers)
        emit(held or activeModifiers, key.byte)
    }

    fun keyUp(key: KeyboardKey) {
        if (activeKey != key) return
        activeKey = null
        activeModifiers = 0
        emit(0, 0)
    }

    fun tap(key: KeyboardKey) {
        keyDown(key)
        keyUp(key)
    }

    fun combo(mask: Int, key: KeyboardKey) {
        if (movingCursor) return
        activeKey?.let(::keyUp)
        used = used or held
        val modifiers = held or sticky or mask
        onStroke(key, modifiers)
        emit(modifiers, key.byte)
        emit(0, 0)
        updateSticky(0)
    }

    fun cursorStep(key: KeyboardKey) {
        if (activeKey != null) return
        if (!movingCursor) {
            movingCursor = true
            activeModifiers = sticky
        }
        used = used or held
        val modifiers = held or activeModifiers
        onStroke(key, modifiers)
        emit(modifiers, key.byte)
        emit(modifiers, 0)
    }

    fun finishCursor() {
        if (!movingCursor) return
        movingCursor = false
        activeModifiers = 0
        updateSticky(0)
        emit(0, 0)
    }

    fun reset() {
        if (activeKey != null || movingCursor) emit(0, 0)
        activeKey = null
        activeModifiers = 0
        movingCursor = false
        held = 0
        used = 0
        updateSticky(0)
    }

    private fun updateSticky(mask: Int) {
        sticky = mask
        stickyChanged(mask)
    }

    private fun emit(modifiers: Int, key: Byte) {
        send(byteArrayOf(modifiers.toByte(), key))
    }
}
