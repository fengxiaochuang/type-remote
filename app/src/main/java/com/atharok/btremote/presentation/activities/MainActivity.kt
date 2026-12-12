package com.atharok.btremote.presentation.activities

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.atharok.btremote.presentation.services.BluetoothClipboardReceiver
import com.atharok.btremote.ui.app.BtRemoteApp

class MainActivity : ComponentActivity() {
    override fun onStart() {
        super.onStart()
        runCatching { BluetoothClipboardReceiver.resumeIfEnabled(this) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BtRemoteApp()
        }
    }
}
