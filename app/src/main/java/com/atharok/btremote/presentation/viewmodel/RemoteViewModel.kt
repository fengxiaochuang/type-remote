package com.atharok.btremote.presentation.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import com.atharok.btremote.common.utils.KEYBOARD_REPORT_ID
import com.atharok.btremote.common.utils.MOUSE_REPORT_ID
import com.atharok.btremote.common.utils.REMOTE_REPORT_ID
import com.atharok.btremote.domain.entities.remoteInput.MouseAction
import com.atharok.btremote.data.bluetooth.keyboardMacroReports
import com.atharok.btremote.data.repositories.KeyboardMacroStore
import com.atharok.btremote.domain.entities.remoteInput.keyboard.KeyboardKey
import com.atharok.btremote.domain.entities.remoteInput.keyboard.KeyboardMacro
import com.atharok.btremote.domain.entities.remoteInput.keyboard.MacroRecording
import com.atharok.btremote.domain.entities.remoteInput.keyboard.TextSendResult
import com.atharok.btremote.domain.entities.remoteInput.keyboard.virtualKeyboard.VirtualKeyboardLayout
import com.atharok.btremote.domain.entities.settings.RemoteSettings
import com.atharok.btremote.domain.usecases.RemoteUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.roundToInt
import java.util.UUID

class RemoteViewModel(
    private val useCase: RemoteUseCase,
    context: Context
): ViewModel() {

    // ---- Settings ----

    val remoteSettingsFlow: Flow<RemoteSettings> = useCase.remoteSettingsFlow

    // ---- Connection ----

    fun disconnectDevice(): Boolean = useCase.disconnectDevice()

    // ---- Send ----

    fun sendReport(id: Int, bytes: ByteArray): Boolean {
        return useCase.sendReport(id, bytes)
    }

    // Remote
    val sendRemoteReport: (ByteArray) -> Unit = { bytes -> sendReport(REMOTE_REPORT_ID, bytes) }

    // Mouse：相对位移逐帧取整会丢失亚像素余量，把小数余数累积到后续报告，慢速移动更均匀。
    // 余数只保留小数部分；超出 HID 单帧范围 ±127 的整数位移直接截断，不跨帧补发，避免快速滑动后指针持续漂移。
    private var mouseMoveRemainderX = 0f
    private var mouseMoveRemainderY = 0f

    val sendMouseReport: (MouseAction, Float, Float, Float) -> Unit = { input, x, y, wheel ->
        val xScaled = x + mouseMoveRemainderX
        val yScaled = y + mouseMoveRemainderY
        val xRounded = xScaled.roundToInt()
        val yRounded = yScaled.roundToInt()
        mouseMoveRemainderX = xScaled - xRounded
        mouseMoveRemainderY = yScaled - yRounded
        val bytes: ByteArray = byteArrayOf(
            input.byte,
            xRounded.coerceIn(-127, 127).toByte(),
            yRounded.coerceIn(-127, 127).toByte(),
            wheel.roundToInt().toByte()
        )
        sendReport(MOUSE_REPORT_ID, bytes)
    }

    // Keyboard
    val sendKeyboardReport: (ByteArray) -> Unit = { bytes -> sendReport(KEYBOARD_REPORT_ID, bytes) }

    // Text (Keyboard)
    private val textSendMutex = Mutex()

    suspend fun sendTextReport(
        text: String,
        layout: VirtualKeyboardLayout,
        appendEnter: Boolean
    ): TextSendResult = textSendMutex.withLock {
        withContext(Dispatchers.IO) {
            useCase.sendTextReport(text, layout, appendEnter)
        }
    }

    private val macroStore = KeyboardMacroStore(context)
    private val macroMutex = Mutex()
    private val savedMacros = MutableStateFlow<List<KeyboardMacro>?>(null)
    internal val macros = savedMacros.asStateFlow()
    private var recording: MacroRecording? = null
    private val recordingState = MutableStateFlow(false)
    internal val isRecording = recordingState.asStateFlow()

    internal suspend fun loadMacros(): Boolean = accessMacros {
        if (savedMacros.value == null) savedMacros.value = macroStore.read()
    }

    internal fun startRecording() {
        if (savedMacros.value == null || recording != null) return
        recording = MacroRecording()
        recordingState.value = true
    }

    internal fun recordStroke(key: KeyboardKey?, modifiers: Int) {
        recording?.record(key, modifiers)
    }

    internal suspend fun finishRecording(): Boolean {
        val completed = recording ?: return true
        recording = null
        recordingState.value = false
        val events = completed.finish()
        if (events.isEmpty()) return true
        val macro = KeyboardMacro(UUID.randomUUID().toString(), events)
        return updateMacros { listOf(macro) + it }
    }

    internal suspend fun deleteMacro(macro: KeyboardMacro): Boolean =
        updateMacros { macros -> macros.filterNot { it.id == macro.id } }

    internal suspend fun restoreMacro(macro: KeyboardMacro, index: Int): Boolean =
        updateMacros { macros ->
            if (macros.any { it.id == macro.id }) macros else macros.toMutableList().apply {
                add(index.coerceIn(0, size), macro)
            }
        }

    private suspend fun updateMacros(update: (List<KeyboardMacro>) -> List<KeyboardMacro>): Boolean =
        accessMacros {
            val updated = update(checkNotNull(savedMacros.value))
            macroStore.write(updated)
            savedMacros.value = updated
        }

    private suspend fun accessMacros(action: () -> Unit): Boolean = macroMutex.withLock {
        withContext(Dispatchers.IO) {
            try {
                action()
                true
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                false
            }
        }
    }

    internal suspend fun playMacro(macro: KeyboardMacro): Boolean = textSendMutex.withLock {
        withContext(Dispatchers.IO) {
            val reports = keyboardMacroReports(macro) ?: return@withContext false
            useCase.sendKeyboardSequence(reports, intervalMs = 60)
        }
    }
}
