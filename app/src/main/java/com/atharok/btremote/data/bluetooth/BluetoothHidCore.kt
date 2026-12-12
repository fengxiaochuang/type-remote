package com.atharok.btremote.data.bluetooth

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothProfile.ServiceListener
import android.content.Context
import android.util.Log
import androidx.annotation.RequiresPermission
import com.atharok.btremote.common.utils.DELAY_BETWEEN_KEY_PRESSES_IN_MILLIS
import com.atharok.btremote.common.utils.KEYBOARD_REPORT_ID
import com.atharok.btremote.common.utils.checkBluetoothConnectPermission
import com.atharok.btremote.common.utils.isMacAddress
import com.atharok.btremote.domain.entities.DeviceHidConnectionState
import com.atharok.btremote.domain.entities.remoteInput.keyboard.KeyboardKey
import com.atharok.btremote.domain.entities.remoteInput.keyboard.TextSendResult
import com.atharok.btremote.domain.entities.remoteInput.keyboard.virtualKeyboard.VirtualKeyboardLayout
import kotlinx.coroutines.delay
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

class BluetoothHidCore(
    private val context: Context,
    private val adapter: BluetoothAdapter?,
    private val hidSettings: BluetoothHidDeviceAppSdpSettings
) {
    @Volatile private var bluetoothHidDevice: BluetoothHidDevice? = null
    private class HidSession(val device: BluetoothDevice, val profile: BluetoothHidDevice)
    @Volatile private var hidSession: HidSession? = null

    private val _isBluetoothServiceRunning: MutableStateFlow<Boolean> = MutableStateFlow(false)
    val isBluetoothServiceRunning: StateFlow<Boolean> = _isBluetoothServiceRunning

    private val _isBluetoothHidProfileRegistered: MutableStateFlow<Boolean> = MutableStateFlow(false)
    val isBluetoothHidProfileRegistered: StateFlow<Boolean> = _isBluetoothHidProfileRegistered

    private var autoConnectDeviceAddress: String = ""
    private val connectionCounts by lazy { context.getSharedPreferences("hid_connection_counts", Context.MODE_PRIVATE) }
    private val connectedAddresses = mutableSetOf<String>()

    internal fun successfulConnections(address: String): Long =
        connectionCounts.getLong(address.uppercase(Locale.ROOT), 0)

    // ---- HID Profile ----

    fun startBluetoothHidProfile(autoConnectDeviceAddress: String) {
        this.autoConnectDeviceAddress = autoConnectDeviceAddress
        adapter?.getProfileProxy(context, serviceListener, BluetoothProfile.HID_DEVICE)
    }

    fun stopBluetoothHidProfile() {
        bluetoothHidDevice?.let { hidDevice ->
            if (checkBluetoothConnectPermission(context)) {
                disconnectDevice(hidDevice)
                hidDevice.unregisterApp()
            }
            adapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, hidDevice)
        }
        bluetoothHidDevice = null
        bluetoothDevice = null
        hidSession = null
        synchronized(connectedAddresses) { connectedAddresses.clear() }
        _deviceHidConnectionState.value = DeviceHidConnectionState()
        _isBluetoothServiceRunning.value = false
    }

    // ---- BluetoothProfile.ServiceListener implementation ----

    private val serviceListener = object : ServiceListener {
        override fun onServiceConnected(i: Int, bluetoothProfile: BluetoothProfile?) {
            if(i == BluetoothProfile.HID_DEVICE) {
                bluetoothHidDevice = bluetoothProfile as? BluetoothHidDevice?
                bluetoothHidDevice?.let { hidDevice ->
                    if (checkBluetoothConnectPermission(context)) {
                        _isBluetoothHidProfileRegistered.value = hidDevice.registerApp(hidSettings, null, null, Runnable::run, callback)
                    }
                }
            }
            _isBluetoothServiceRunning.value = true
        }

        override fun onServiceDisconnected(i: Int) {
            if (i == BluetoothProfile.HID_DEVICE) {
                bluetoothHidDevice = null
                bluetoothDevice = null
                hidSession = null
                synchronized(connectedAddresses) { connectedAddresses.clear() }
                _deviceHidConnectionState.value = DeviceHidConnectionState()
                _isBluetoothHidProfileRegistered.value = false
                _isBluetoothServiceRunning.value = false
            }
        }
    }

    // ---- BluetoothHidDevice.Callback implementation ----

    private val callback = object : BluetoothHidDevice.Callback() {

        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
            super.onAppStatusChanged(pluggedDevice, registered)
            _isBluetoothHidProfileRegistered.value = registered
            if (!registered) {
                hidSession = null
                synchronized(connectedAddresses) { connectedAddresses.clear() }
            }
            if(registered && isMacAddress(autoConnectDeviceAddress)) {
                connectDevice(autoConnectDeviceAddress)
            }
        }

        override fun onConnectionStateChanged(device: BluetoothDevice?, state: Int) {
            super.onConnectionStateChanged(device, state)
            if (checkBluetoothConnectPermission(context)) {
                if (state == BluetoothHidDevice.STATE_CONNECTED && device != null) {
                    bluetoothDevice = device
                    val profile = bluetoothHidDevice
                    val session = hidSession
                    if (profile != null && (session == null || session.device != device || session.profile !== profile)) {
                        hidSession = HidSession(device, profile)
                    }
                } else if (state == BluetoothHidDevice.STATE_DISCONNECTED && bluetoothDevice == device) {
                    bluetoothDevice = null
                }
                if (state == BluetoothHidDevice.STATE_DISCONNECTED && hidSession?.device == device) {
                    hidSession = null
                }
                device?.address?.uppercase(Locale.ROOT)?.let { address ->
                    synchronized(connectedAddresses) {
                        if (state == BluetoothHidDevice.STATE_CONNECTED && connectedAddresses.add(address)) {
                            val count = successfulConnections(address)
                            connectionCounts.edit().putLong(address, count + 1).apply()
                        } else if (state == BluetoothHidDevice.STATE_DISCONNECTED) {
                            connectedAddresses.remove(address)
                        }
                    }
                }
                _deviceHidConnectionState.value = DeviceHidConnectionState(state, device?.name ?: "")
            }
        }
    }

    // ---- Device Connection ----

    @Volatile private var bluetoothDevice: BluetoothDevice? = null

    fun connectDevice(deviceAddress: String): Boolean {
        if (checkBluetoothConnectPermission(context)) {
            bluetoothHidDevice?.let {
                return connectDevice(it, deviceAddress)
            }
        }
        return false
    }

    fun disconnectDevice(): Boolean {
        if (checkBluetoothConnectPermission(context)) {
            bluetoothHidDevice?.let {
                return disconnectDevice(it)
            }
        }
        return false
    }

    @RequiresPermission(value = "android.permission.BLUETOOTH_CONNECT")
    private fun connectDevice(hidDevice: BluetoothHidDevice, deviceAddress: String): Boolean {
        var isConnected = false
        bluetoothDevice = adapter?.getRemoteDevice(deviceAddress.uppercase(Locale.getDefault()))
        bluetoothDevice?.let {
            isConnected = hidDevice.connect(it)
        }
        return isConnected
    }

    @RequiresPermission(value = "android.permission.BLUETOOTH_CONNECT")
    private fun disconnectDevice(hidDevice: BluetoothHidDevice): Boolean {
        var isDisconnected = false
        bluetoothDevice?.let {
            // disconnect() is called twice because, during my tests on a Pixel 3a, the state
            // changes to DISCONNECTING but never to DISCONNECTED if the call is made only once.
            // This error occurs only on this device and not on the others I tested. It seems to
            // be due to a bug in the library or the device.
            hidDevice.disconnect(it)
            isDisconnected = hidDevice.disconnect(it)
        }
        bluetoothDevice = null
        hidSession = null
        return isDisconnected
    }

    // ---- StateFlow ----

    private val _deviceHidConnectionState: MutableStateFlow<DeviceHidConnectionState> = MutableStateFlow(
        DeviceHidConnectionState()
    )
    val deviceHidConnectionState: StateFlow<DeviceHidConnectionState> = _deviceHidConnectionState

    // ---- Send Report ----

    private fun sendAndroidReport(
        hidDevice: BluetoothHidDevice,
        device: BluetoothDevice,
        id: Int,
        bytes: ByteArray
    ): Boolean {
        return try {
            hidDevice.sendReport(device, id, bytes)
        } catch (_: SecurityException) {
            false
        }
    }

    fun sendReport(id: Int, bytes: ByteArray): Boolean {
        var success = false
        bluetoothDevice?.let { device ->
            bluetoothHidDevice?.let { hidDevice ->
                if (checkBluetoothConnectPermission(context)) {
                    success = sendAndroidReport(hidDevice, device, id, bytes)
                }
            }
        }
        return success
    }

    suspend fun sendTextReport(
        text: String,
        virtualKeyboardLayout: VirtualKeyboardLayout,
        shouldSendEnter: Boolean
    ): TextSendResult {
        val reports = if (text.any { it == '\r' || it == '\n' || it == '\t' }) null
            else keyboardTextReports(text, virtualKeyboardLayout, shouldSendEnter)
        if (reports == null) return pasteBluetoothClipboard(text)
        val accepted = sendKeyboardSequence(reports, DELAY_BETWEEN_KEY_PRESSES_IN_MILLIS)
        Log.d("BtRemoteText", "Text send: ${reports.size} keyboard presses, accepted=$accepted")
        return if (accepted) TextSendResult.KEYSTROKES_SENT else TextSendResult.KEYBOARD_SEND_FAILED
    }

    suspend fun sendKeyboardSequence(reports: List<ByteArray>, intervalMs: Long): Boolean {
        val session = hidSession ?: return false
        if (deviceHidConnectionState.value.state != BluetoothHidDevice.STATE_CONNECTED) return false
        return sendKeyboardSequence(session, reports, intervalMs)
    }

    private suspend fun pasteBluetoothClipboard(text: String): TextSendResult {
        val session = hidSession ?: return TextSendResult.KEYBOARD_SEND_FAILED
        if (deviceHidConnectionState.value.state != BluetoothHidDevice.STATE_CONNECTED ||
            !checkBluetoothConnectPermission(context)) return TextSendResult.KEYBOARD_SEND_FAILED
        val transfer = try {
            sendBluetoothClipboard(session.device, text)
        } catch (_: SecurityException) {
            ClipboardTransfer.UNAVAILABLE
        }
        Log.d("BtRemoteText", "Clipboard transfer: $transfer")
        when (transfer) {
            ClipboardTransfer.UNAVAILABLE -> return TextSendResult.RECEIVER_UNAVAILABLE
            ClipboardTransfer.REJECTED -> return TextSendResult.CLIPBOARD_REJECTED
            ClipboardTransfer.TOO_LONG -> return TextSendResult.TEXT_TOO_LONG
            ClipboardTransfer.WRITTEN -> Unit
        }
        // The target acknowledges its local clipboard. Leave time for the remote session to sync it.
        delay(1_000)
        currentCoroutineContext().ensureActive()
        if (deviceHidConnectionState.value.state != BluetoothHidDevice.STATE_CONNECTED) {
            return TextSendResult.PASTE_KEY_FAILED
        }
        val paste = byteArrayOf(KeyboardKey.KEY_CTRL_LEFT.byte, KeyboardKey.ROW_4_KEY_04.byte)
        return if (sendKeyboardSequence(session, listOf(paste), DELAY_BETWEEN_KEY_PRESSES_IN_MILLIS)) {
            TextSendResult.PASTE_KEY_SENT
        } else TextSendResult.PASTE_KEY_FAILED
    }

    private suspend fun sendKeyboardSequence(
        session: HidSession,
        reports: List<ByteArray>,
        intervalMs: Long
    ): Boolean {
        return sendKeyboardTextReports(reports, send = { report ->
            hidSession === session && bluetoothHidDevice === session.profile &&
                checkBluetoothConnectPermission(context) &&
                sendAndroidReport(session.profile, session.device, KEYBOARD_REPORT_ID, report)
        }, pause = { delay(intervalMs) })
    }
}
