package com.atharok.btremote.presentation.services

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

class ClipboardReceiverRestart : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            try {
                BluetoothClipboardReceiver.resumeIfEnabled(context)
            } catch (_: RuntimeException) {
                Log.w("BtRemoteText", "Clipboard receiver restart deferred until the app opens")
            }
        }
    }
}
