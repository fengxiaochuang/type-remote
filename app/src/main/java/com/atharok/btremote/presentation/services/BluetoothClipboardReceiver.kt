package com.atharok.btremote.presentation.services

import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.os.PersistableBundle
import androidx.core.app.NotificationCompat
import com.atharok.btremote.R
import com.atharok.btremote.common.utils.checkBluetoothConnectPermission
import com.atharok.btremote.data.bluetooth.clipboardServiceId
import com.atharok.btremote.data.bluetooth.receiveBluetoothClipboard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.IOException

class BluetoothClipboardReceiver : Service() {
    @Volatile private var listener: BluetoothServerSocket? = null
    @Volatile private var receiveJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            clearSelection(this)
            stopSelf()
            return START_NOT_STICKY
        }
        if (!checkBluetoothConnectPermission(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (receiveJob?.isActive == true) return START_STICKY
        val senderAddress = selectedSender(this) ?: run {
            stopSelf()
            return START_NOT_STICKY
        }
        try {
            val adapter = getSystemService(BluetoothManager::class.java).adapter
            if (adapter == null) {
                fail()
                return START_NOT_STICKY
            }
            showNotification()
            status.value = Status()
            receiveJob = CoroutineScope(Dispatchers.IO).launch(start = CoroutineStart.LAZY) {
                while (isActive) {
                    try {
                        val sender = adapter.bondedDevices.firstOrNull { it.address == senderAddress }
                        if (adapter.isEnabled && sender != null) {
                            val server = adapter.listenUsingRfcommWithServiceRecord(
                                "Bluetooth Remote Clipboard", clipboardServiceId
                            )
                            listener = server
                            try {
                                ensureActive()
                                status.value = Status(sender.name ?: sender.address)
                                while (isActive) {
                                    val socket = server.accept()
                                    socket.use {
                                        if (isActive && socket.remoteDevice == sender &&
                                            socket.remoteDevice.bondState == BluetoothDevice.BOND_BONDED) {
                                            receiveBluetoothClipboard(socket, ::writeClipboard)
                                        }
                                    }
                                }
                            } finally {
                                runCatching { server.close() }
                                listener = null
                            }
                        }
                    } catch (_: IOException) {
                        // The adapter can become unavailable while the server is listening.
                    } catch (_: SecurityException) {
                        if (isActive) fail()
                        break
                    }
                    if (isActive) status.value = Status()
                    delay(2_000)
                }
            }
            receiveJob?.start()
        } catch (_: RuntimeException) {
            fail()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        receiveJob?.cancel()
        listener?.let { runCatching { it.close() } }
        listener = null
        if (!status.value.failed) status.value = Status()
        super.onDestroy()
    }

    private fun writeClipboard(text: String): Boolean {
        if (receiveJob?.isActive != true || getSystemService(KeyguardManager::class.java).isDeviceLocked) return false
        val clipboard = getSystemService(ClipboardManager::class.java)
        val clip = ClipData.newPlainText(getString(R.string.clipboard_receiver_title), text)
        clip.description.extras = PersistableBundle().apply {
            putBoolean("android.content.extra.IS_SENSITIVE", true)
        }
        return try {
            clipboard.setPrimaryClip(clip)
            true
        } catch (_: RuntimeException) {
            false
        }
    }

    private fun fail() {
        status.value = Status(failed = true)
        stopSelf()
    }

    private fun showNotification() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.clipboard_receiver_title), NotificationManager.IMPORTANCE_LOW)
        )
        val stop = PendingIntent.getService(
            this, 0, Intent(this, BluetoothClipboardReceiver::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.notification_icon)
            .setContentTitle(getString(R.string.clipboard_receiver_title))
            .setOngoing(true)
            .addAction(0, getString(R.string.stop), stop)
            .build()
        startForeground(913, notification)
    }

    internal data class Status(val sender: String? = null, val failed: Boolean = false)

    companion object {
        private const val CHANNEL = "bluetooth_clipboard_receiver"
        private const val ACTION_STOP = "clipboard_receiver.stop"
        private const val PREFERENCES = "bluetooth_clipboard_receiver"
        private const val TRUSTED_SENDER = "trusted_sender"
        private val status = MutableStateFlow(Status())
        internal val receiverStatus = status.asStateFlow()
        private val enabled = MutableStateFlow(false)
        internal val receiverEnabled = enabled.asStateFlow()

        private fun preferences(context: Context) = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

        private fun selectedSender(context: Context) = preferences(context).getString(TRUSTED_SENDER, null)

        internal fun isEnabled(context: Context): Boolean = selectedSender(context) != null

        internal fun start(context: Context, senderAddress: String) {
            preferences(context).edit().putString(TRUSTED_SENDER, senderAddress).apply()
            enabled.value = true
            try {
                resumeIfEnabled(context)
                BluetoothHidService.stop(context)
            } catch (error: RuntimeException) {
                clearSelection(context)
                throw error
            }
        }

        internal fun resumeIfEnabled(context: Context) {
            enabled.value = isEnabled(context)
            if (enabled.value && checkBluetoothConnectPermission(context)) {
                context.startForegroundService(Intent(context, BluetoothClipboardReceiver::class.java))
            }
        }

        internal fun stop(context: Context) {
            clearSelection(context)
            context.stopService(Intent(context, BluetoothClipboardReceiver::class.java))
        }

        private fun clearSelection(context: Context) {
            preferences(context).edit().remove(TRUSTED_SENDER).apply()
            enabled.value = false
            status.value = Status()
        }
    }
}
