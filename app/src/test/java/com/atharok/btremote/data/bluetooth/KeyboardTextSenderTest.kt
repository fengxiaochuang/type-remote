package com.atharok.btremote.data.bluetooth

import com.atharok.btremote.domain.entities.remoteInput.keyboard.KeyboardKey
import com.atharok.btremote.domain.entities.remoteInput.keyboard.KeyboardMacro
import com.atharok.btremote.domain.entities.remoteInput.keyboard.MacroEvent
import com.atharok.btremote.domain.entities.remoteInput.keyboard.MacroRecording
import com.atharok.btremote.domain.entities.remoteInput.keyboard.virtualKeyboard.EnglishUSVirtualKeyboardLayout
import com.atharok.btremote.ui.views.keyboard.PcKeyboardInput
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardTextSenderTest {
    private val layout = EnglishUSVirtualKeyboardLayout()

    @Test fun sendsUppercasePunctuationAndRepeatedKeysWithReleases() = runBlocking {
        val sent = mutableListOf<List<Byte>>()
        val reports = checkNotNull(keyboardTextReports("AA!\r\n", layout))
        assertTrue(sendKeyboardTextReports(reports, { sent.add(it.toList()) }, {}))
        assertEquals(
            listOf(listOf(2, 4), listOf(0, 0), listOf(2, 4), listOf(0, 0),
                listOf(2, 30), listOf(0, 0), listOf(0, 40), listOf(0, 0)),
            sent.map { it.map(Byte::toInt) }
        )
    }

    @Test fun rejectsUnsupportedTextBeforeSendingAnything() {
        assertNull(keyboardTextReports("PICO 你好", layout))
    }

    @Test fun stopsAfterARejectedReleaseAndTriesToReleaseAgain() = runBlocking {
        val sent = mutableListOf<List<Byte>>()
        val reports = checkNotNull(keyboardTextReports("AB", layout))
        assertFalse(sendKeyboardTextReports(reports, {
            sent.add(it.toList())
            sent.size != 2
        }, {}))
        assertEquals(listOf(listOf(2, 4), listOf(0, 0), listOf(0, 0)), sent.map { it.map(Byte::toInt) })
    }

    @Test fun releasesAKeyWhenSendingIsCancelled() = runBlocking {
        val sent = mutableListOf<List<Byte>>()
        val reports = checkNotNull(keyboardTextReports("A", layout))
        try {
            sendKeyboardTextReports(reports, { sent.add(it.toList()) }, { throw CancellationException() })
        } catch (_: CancellationException) {
            assertEquals(listOf(listOf(2, 4), listOf(0, 0)), sent.map { it.map(Byte::toInt) })
        }
        Unit
    }

    @Test fun recordsFormAsTextAndKeysAndReplaysTheSamePresses() {
        val sent = mutableListOf<List<Byte>>()
        val recording = MacroRecording()
        val input = PcKeyboardInput({ sent.add(it.toList()) }, {}, recording::record)
        "192.168.1.1\t8080\n".forEach { character ->
            val report = checkNotNull(keyboardTextReports(character.toString(), layout)).single()
            val key = KeyboardKey.entries.first { it.byte == report[1] }
            input.tap(key)
        }
        input.combo(1, KeyboardKey.KEY_HOME)
        val events = recording.finish()
        assertEquals(
            listOf(
                MacroEvent.Text("192.168.1.1"),
                MacroEvent.Key(KeyboardKey.KEY_TAB, 0),
                MacroEvent.Text("8080"),
                MacroEvent.Key(KeyboardKey.KEY_ENTER, 0),
                MacroEvent.Key(KeyboardKey.KEY_HOME, 1)
            ),
            events
        )
        val replay = checkNotNull(keyboardMacroReports(KeyboardMacro("test-form", events)))
        assertEquals(sent.filterIndexed { index, _ -> index % 2 == 0 }, replay.map { it.toList() })
    }
}
