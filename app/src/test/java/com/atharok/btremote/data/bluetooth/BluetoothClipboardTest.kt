package com.atharok.btremote.data.bluetooth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.nio.charset.CharacterCodingException

class BluetoothClipboardTest {
    @Test fun preservesUnicodeAndWhitespace() {
        val text = "你好，PICO 123！\r\n😀"
        val frame = ByteArrayOutputStream()
        writeClipboardText(DataOutputStream(frame), text.toByteArray(Charsets.UTF_8))

        assertEquals(text, readClipboardText(input(frame.toByteArray())))
    }

    @Test fun rejectsUnknownVersionAndOversizedFrame() {
        assertNull(readClipboardText(input(byteArrayOf(2))))
        assertNull(readClipboardText(input(byteArrayOf(1, 0, 3, 0, 0))))
    }

    @Test(expected = CharacterCodingException::class)
    fun rejectsInvalidUtf8WithoutReplacingIt() {
        val frame = ByteArrayOutputStream()
        writeClipboardText(DataOutputStream(frame), byteArrayOf(0xc3.toByte()))

        readClipboardText(input(frame.toByteArray()))
    }

    private fun input(bytes: ByteArray) = DataInputStream(ByteArrayInputStream(bytes))
}
