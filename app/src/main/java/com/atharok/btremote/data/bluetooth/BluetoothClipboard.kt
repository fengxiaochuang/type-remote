package com.atharok.btremote.data.bluetooth

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import androidx.annotation.RequiresPermission
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.util.UUID

internal val clipboardServiceId: UUID = UUID.fromString("373dba13-3562-4bf2-8bbb-23a4ce89c9fd")
private const val PROTOCOL_VERSION = 1
private const val MAX_TEXT_BYTES = 128 * 1024
private const val CLIPBOARD_WRITTEN = 1
private const val CLIPBOARD_REJECTED = 0

internal enum class ClipboardTransfer { WRITTEN, REJECTED, UNAVAILABLE, TOO_LONG }

@RequiresPermission("android.permission.BLUETOOTH_CONNECT")
internal suspend fun sendBluetoothClipboard(device: BluetoothDevice, text: String): ClipboardTransfer {
    val bytes = text.toByteArray(Charsets.UTF_8)
    if (bytes.size !in 1..MAX_TEXT_BYTES) return ClipboardTransfer.TOO_LONG
    if (device.bondState != BluetoothDevice.BOND_BONDED) return ClipboardTransfer.UNAVAILABLE
    val socket = try {
        device.createRfcommSocketToServiceRecord(clipboardServiceId)
    } catch (_: IOException) {
        return ClipboardTransfer.UNAVAILABLE
    }
    return socket.exchange(timeoutMs = 6_000) {
        socket.connect()
        val output = DataOutputStream(socket.outputStream)
        writeClipboardText(output, bytes)
        when (DataInputStream(socket.inputStream).read()) {
            CLIPBOARD_WRITTEN -> ClipboardTransfer.WRITTEN
            CLIPBOARD_REJECTED -> ClipboardTransfer.REJECTED
            else -> ClipboardTransfer.UNAVAILABLE
        }
    } ?: ClipboardTransfer.UNAVAILABLE
}

internal suspend fun receiveBluetoothClipboard(socket: BluetoothSocket, writeClipboard: (String) -> Boolean) {
    socket.exchange(timeoutMs = 5_000) {
        val text = readClipboardText(DataInputStream(socket.inputStream))
        val written = text != null && writeClipboard(text)
        socket.outputStream.write(if (written) CLIPBOARD_WRITTEN else CLIPBOARD_REJECTED)
        socket.outputStream.flush()
        written
    }
}

internal fun writeClipboardText(output: DataOutputStream, bytes: ByteArray) {
    require(bytes.size in 1..MAX_TEXT_BYTES)
    output.writeByte(PROTOCOL_VERSION)
    output.writeInt(bytes.size)
    output.write(bytes)
    output.flush()
}

internal fun readClipboardText(input: DataInputStream): String? {
    if (input.read() != PROTOCOL_VERSION) return null
    val size = input.readInt()
    if (size !in 1..MAX_TEXT_BYTES) return null
    val bytes = ByteArray(size)
    input.readFully(bytes)
    return Charsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)
        .decode(ByteBuffer.wrap(bytes)).toString()
}

private suspend fun <T> BluetoothSocket.exchange(timeoutMs: Long, action: () -> T): T? =
    try {
        use {
            withTimeoutOrNull(timeoutMs) {
                suspendCancellableCoroutine { continuation ->
                    continuation.invokeOnCancellation { runCatching { close() } }
                    Dispatchers.IO.dispatch(continuation.context) {
                        if (continuation.isActive) {
                            continuation.resumeWith(runCatching(action))
                        }
                    }
                }
            }
        }
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    }
