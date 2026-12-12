package com.atharok.btremote.ui.views.keyboard

import com.atharok.btremote.domain.entities.remoteInput.keyboard.KeyboardKey
import org.junit.Assert.assertEquals
import org.junit.Test

class PcKeyboardInputTest {
    private val reports = mutableListOf<List<Int>>()
    private var sticky = 0
    private val input = PcKeyboardInput({ reports.add(it.map(Byte::toInt)) }, { sticky = it })

    @Test fun stickyModifiersStackWithoutSendingStandaloneWin() {
        input.modifierDown(8)
        input.modifierUp(8, longPress = true)
        input.modifierDown(2)
        input.modifierUp(2, longPress = true)
        assertEquals(10, sticky)
        assertEquals(emptyList<List<Int>>(), reports)
        input.tap(KeyboardKey.ROW_3_KEY_02)
        assertEquals(listOf(listOf(10, 7), listOf(0, 0)), reports)
        assertEquals(0, sticky)
    }

    @Test fun shortWinSendsTheStandaloneKey() {
        input.modifierDown(8)
        input.modifierUp(8, longPress = false)
        assertEquals(listOf(listOf(8, 0), listOf(0, 0)), reports)
    }

    @Test fun documentJumpReleasesTheReportEvenWithCtrlHeld() {
        input.modifierDown(1)
        input.combo(1, KeyboardKey.KEY_HOME)
        input.modifierUp(1, longPress = false)
        input.combo(1, KeyboardKey.KEY_END)

        assertEquals(listOf(listOf(1, 74), listOf(0, 0), listOf(1, 77), listOf(0, 0)), reports)
    }

    @Test fun resettingTouchpadEnterReleasesTheReport() {
        input.keyDown(KeyboardKey.KEY_ENTER)
        input.reset()
        input.keyUp(KeyboardKey.KEY_ENTER)

        assertEquals(listOf(listOf(0, 40), listOf(0, 0)), reports)
    }

    @Test fun cursorSelectionKeepsShiftForTheWholeGesture() {
        input.modifierDown(2)
        input.modifierUp(2, longPress = true)
        input.cursorStep(KeyboardKey.KEY_LEFT_ARROW)
        input.cursorStep(KeyboardKey.KEY_RIGHT_ARROW)
        input.finishCursor()
        assertEquals(listOf(listOf(2, 80), listOf(2, 0), listOf(2, 79), listOf(2, 0), listOf(0, 0)), reports)
        assertEquals(0, sticky)
    }

    @Test fun backTabUsesRightShiftAndConsumesPendingRightCtrl() {
        input.modifierDown(0x10)
        input.modifierUp(0x10, longPress = true)
        input.combo(0x20, KeyboardKey.KEY_TAB)
        input.tap(KeyboardKey.KEY_TAB)

        assertEquals(listOf(listOf(0x30, 0x2b), listOf(0, 0), listOf(0, 0x2b), listOf(0, 0)), reports)
        assertEquals(0, sticky)
    }
}
