package com.atharok.btremote.ui.screens

import android.bluetooth.BluetoothHidDevice
import android.content.ClipboardManager
import android.content.Context
import android.content.res.Configuration
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.atharok.btremote.R
import com.atharok.btremote.common.utils.AppIcons
import com.atharok.btremote.common.utils.REMOTE_INPUT_NONE
import com.atharok.btremote.common.utils.getKeyboardLayout
import com.atharok.btremote.domain.entities.DeviceHidConnectionState
import com.atharok.btremote.domain.entities.remoteInput.keyboard.KeyboardKey
import com.atharok.btremote.domain.entities.settings.RemoteSettings
import com.atharok.btremote.presentation.services.BluetoothHidService
import com.atharok.btremote.presentation.viewmodel.RemoteViewModel
import com.atharok.btremote.presentation.viewmodel.SettingsViewModel
import com.atharok.btremote.ui.components.BasicDropdownMenuItem
import com.atharok.btremote.ui.components.LoadingDialog
import com.atharok.btremote.ui.views.keyboard.PcKeyboard
import com.atharok.btremote.ui.views.keyboard.PcKeyboardInput
import com.atharok.btremote.ui.views.keyboard.RemoteTextInput
import com.atharok.btremote.ui.views.keyboard.messageId
import com.atharok.btremote.ui.views.mouse.MousePadLayout
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel

private enum class RemotePanel { KEYBOARD, EXTENDED, TOUCHPAD }

@Composable
fun RemoteScreen(
    bluetoothDeviceHidConnectionState: DeviceHidConnectionState,
    closeApp: () -> Unit,
    navigateToSettings: () -> Unit,
    modifier: Modifier = Modifier,
    remoteViewModel: RemoteViewModel = koinViewModel(),
    context: Context = LocalContext.current
) {
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val remoteSettings by remoteViewModel.remoteSettingsFlow.collectAsStateWithLifecycle(RemoteSettings())
    var selectedPanel by key(landscape) {
        rememberSaveable { mutableStateOf(if (landscape) RemotePanel.KEYBOARD else RemotePanel.TOUCHPAD) }
    }
    var lastKeyboardPanel by rememberSaveable { mutableStateOf(RemotePanel.KEYBOARD) }
    var showTouchpadHint by rememberSaveable { mutableStateOf(true) }
    var showTextInput by rememberSaveable { mutableStateOf(false) }
    var showHistory by rememberSaveable { mutableStateOf(false) }
    var draft by rememberSaveable { mutableStateOf("") }
    var draftMayBeSaved by rememberSaveable { mutableStateOf(true) }
    var entryDraft by rememberSaveable { mutableStateOf<String?>(null) }
    val history = remember(context) { PhoneClipboardHistory(context.applicationContext) }
    var entries by remember(history) { mutableStateOf(history.read()) }
    val macros by remoteViewModel.macros.collectAsStateWithLifecycle()
    val recording by remoteViewModel.isRecording.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var macroLoadFailed by remember { mutableStateOf(false) }
    var clipboardSend by remember { mutableStateOf<Job?>(null) }
    var playbackJob by remember { mutableStateOf<Job?>(null) }
    var playbackSeconds by remember { mutableStateOf<Int?>(null) }
    val connected = bluetoothDeviceHidConnectionState.state == BluetoothHidDevice.STATE_CONNECTED
    fun notify(message: Int) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    suspend fun offerUndo(message: Int, undo: suspend () -> Unit) {
        snackbar.currentSnackbarData?.dismiss()
        val result = snackbar.showSnackbar(
            context.getString(message),
            actionLabel = context.getString(R.string.history_undo),
            duration = SnackbarDuration.Short
        )
        if (result == SnackbarResult.ActionPerformed) undo()
    }

    LaunchedEffect(showHistory) {
        if (showHistory) macroLoadFailed = !remoteViewModel.loadMacros()
        else snackbar.currentSnackbarData?.dismiss()
    }
    LaunchedEffect(connected) {
        if (!connected) {
            playbackJob?.cancel()
            clipboardSend?.cancel()
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        playbackJob?.cancel()
        clipboardSend?.cancel()
    }
    val keyboardLayout = remember(remoteSettings.keyboardLanguage) {
        getKeyboardLayout(remoteSettings.keyboardLanguage)
    }
    fun pastePhoneClipboard(): Boolean {
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        val clip = clipboard?.primaryClip
        val text = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
        if (text.isNullOrEmpty()) {
            notify(R.string.pico_no_clipboard_text)
            return false
        }
        if (entryDraft != null) {
            entryDraft = text
        } else {
            draft = text
            draftMayBeSaved = clip.description.extras?.getBoolean("android.content.extra.IS_SENSITIVE") != true
            if (draftMayBeSaved) entries = history.record(text)
        }
        return true
    }
    val sendShortcut: (KeyboardKey) -> Unit = { key ->
        remoteViewModel.sendKeyboardReport(byteArrayOf(KeyboardKey.KEY_CTRL_LEFT.byte, key.byte))
        remoteViewModel.sendKeyboardReport(REMOTE_INPUT_NONE)
    }

    fun closeTextInput() {
        entryDraft = null
        showTextInput = false
    }
    BackHandler(onBack = {
        when {
            showTextInput -> closeTextInput()
            selectedPanel == RemotePanel.EXTENDED -> selectedPanel = RemotePanel.KEYBOARD
            else -> closeApp()
        }
    })

    Scaffold(
        modifier = modifier,
        topBar = {
            if (showTextInput) {
                RemoteTextInput(
                    draft = entryDraft ?: draft,
                    onDraftChange = {
                        if (entryDraft != null) entryDraft = it else {
                            draft = it
                            if (it.isEmpty()) draftMayBeSaved = true
                        }
                    },
                    onPaste = { pastePhoneClipboard() },
                    onSend = { text ->
                        val sent = remoteViewModel.sendTextReport(text, keyboardLayout, false)
                        if (sent.accepted && entryDraft == null) {
                            if (draftMayBeSaved) entries = history.record(text)
                            if (remoteSettings.mustClearInputField) {
                                draft = ""
                                draftMayBeSaved = true
                            }
                        }
                        sent
                    },
                    onDismiss = ::closeTextInput,
                    modifier = Modifier.windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
                    )
                )
            } else {
                RemoteToolbar(
                    deviceName = bluetoothDeviceHidConnectionState.deviceName,
                    showTouchpad = selectedPanel == RemotePanel.TOUCHPAD,
                    recording = recording,
                    onSettings = navigateToSettings,
                    onDisconnect = { remoteViewModel.disconnectDevice() },
                    onSelectAll = { sendShortcut(KeyboardKey.ROW_3_KEY_00) },
                    onCopy = { sendShortcut(KeyboardKey.ROW_4_KEY_03) },
                    onHostPaste = { sendShortcut(KeyboardKey.ROW_4_KEY_04) },
                    onHistory = {
                        if (recording) scope.launch {
                            if (!remoteViewModel.finishRecording()) notify(R.string.macro_storage_error)
                        } else showHistory = true
                    },
                    onTextInput = { showTextInput = true },
                    onTogglePanel = {
                        if (selectedPanel == RemotePanel.TOUCHPAD) {
                            selectedPanel = lastKeyboardPanel
                        } else {
                            lastKeyboardPanel = selectedPanel
                            selectedPanel = RemotePanel.TOUCHPAD
                        }
                    }
                )
            }
        }
    ) { padding ->
        val panel = Modifier.fillMaxSize().padding(padding).padding(horizontal = 8.dp, vertical = 4.dp)
        if (selectedPanel == RemotePanel.TOUCHPAD && !showTextInput) {
            val settingsViewModel: SettingsViewModel = koinViewModel()
            val touchpadKeyboard = remember(remoteViewModel) {
                PcKeyboardInput(remoteViewModel.sendKeyboardReport, stickyChanged = {})
            }
            DisposableEffect(touchpadKeyboard) { onDispose { touchpadKeyboard.reset() } }
            MousePadLayout(
                mouseSpeed = remoteSettings.mouseSpeed,
                scrollSpeed = remoteSettings.mouseScrollSpeed,
                shouldInvertMouseScrollingDirection = remoteSettings.shouldInvertMouseScrollingDirection,
                useGyroscope = remoteSettings.useGyroscope,
                onGyroscopeChange = { settingsViewModel.saveUseGyroscope(it) },
                sendMouseInput = remoteViewModel.sendMouseReport,
                onEnterPressed = { touchpadKeyboard.tap(KeyboardKey.KEY_ENTER) },
                onEscPressed = { touchpadKeyboard.tap(KeyboardKey.KEY_ESCAPE) },
                showHint = showTouchpadHint,
                onInteraction = { showTouchpadHint = false },
                modifier = panel
            )
        } else if (!showTextInput) {
            PcKeyboard(
                extended = selectedPanel == RemotePanel.EXTENDED,
                onToggleLayout = {
                    selectedPanel = if (selectedPanel == RemotePanel.EXTENDED) RemotePanel.KEYBOARD else RemotePanel.EXTENDED
                },
                sendReport = remoteViewModel.sendKeyboardReport,
                clearKeys = !connected || showHistory || playbackJob != null,
                onStroke = remoteViewModel::recordStroke,
                modifier = panel
            )
        }

        when {
            playbackSeconds != null -> {
                val seconds = checkNotNull(playbackSeconds)
                AlertDialog(
                    onDismissRequest = { playbackJob?.cancel() },
                    title = {
                        Text(
                            if (seconds > 0) stringResource(R.string.macro_countdown, seconds)
                            else stringResource(R.string.macro_playing)
                        )
                    },
                    text = {
                        if (seconds > 0) Text(stringResource(R.string.macro_focus_hint))
                    },
                    confirmButton = {
                        TextButton(onClick = { playbackJob?.cancel() }) {
                            Text(stringResource(if (seconds > 0) android.R.string.cancel else R.string.macro_stop_play))
                        }
                    }
                )
            }
            bluetoothDeviceHidConnectionState.state == BluetoothHidDevice.STATE_DISCONNECTING -> LoadingDialog(
                title = stringResource(R.string.connection),
                message = stringResource(
                    R.string.bluetooth_device_disconnecting_message,
                    bluetoothDeviceHidConnectionState.deviceName
                ),
                buttonText = stringResource(R.string.disconnect),
                onButtonClick = {
                    remoteViewModel.disconnectDevice()
                    BluetoothHidService.stop(context)
                }
            )
            showHistory -> ClipboardHistorySheet(
                entries = entries,
                macros = macros,
                macroLoadFailed = macroLoadFailed,
                connected = connected,
                sending = clipboardSend != null,
                snackbar = snackbar,
                onPastePhone = {
                    if (pastePhoneClipboard()) {
                        showHistory = false
                        showTextInput = true
                    }
                },
                onSend = { text ->
                    if (clipboardSend == null) clipboardSend = scope.launch {
                        try {
                            val sent = remoteViewModel.sendTextReport(text, keyboardLayout, false)
                            notify(sent.messageId)
                        } finally {
                            clipboardSend = null
                        }
                    }
                },
                onEdit = { text ->
                    entryDraft = text
                    showHistory = false
                    showTextInput = true
                },
                onDeleteEntry = { text, index ->
                    entries = history.delete(text)
                    scope.launch {
                        offerUndo(R.string.history_entry_deleted) { entries = history.restore(text, index) }
                    }
                },
                onClear = {
                    snackbar.currentSnackbarData?.dismiss()
                    history.clear()
                    entries = emptyList()
                },
                onStartRecording = {
                    if (selectedPanel == RemotePanel.TOUCHPAD) selectedPanel = lastKeyboardPanel
                    remoteViewModel.startRecording()
                    showHistory = false
                },
                onPlay = { macro ->
                    if (playbackJob == null) {
                        showHistory = false
                        playbackSeconds = 3
                        playbackJob = scope.launch {
                            try {
                                for (seconds in 3 downTo 1) {
                                    playbackSeconds = seconds
                                    delay(1_000)
                                }
                                playbackSeconds = 0
                                val sent = remoteViewModel.playMacro(macro)
                                notify(if (sent) R.string.macro_sent else R.string.macro_play_failed)
                            } finally {
                                playbackSeconds = null
                                playbackJob = null
                            }
                        }
                    }
                },
                onDeleteMacro = { macro, index ->
                    scope.launch {
                        if (remoteViewModel.deleteMacro(macro)) {
                            if (showHistory) offerUndo(R.string.macro_deleted) {
                                if (!remoteViewModel.restoreMacro(macro, index)) notify(R.string.macro_storage_error)
                            }
                        } else notify(R.string.macro_storage_error)
                    }
                },
                onDismiss = {
                    clipboardSend?.cancel()
                    showHistory = false
                }
            )
        }
    }
}

@Composable
private fun RemoteToolbar(
    deviceName: String,
    showTouchpad: Boolean,
    recording: Boolean,
    onSettings: () -> Unit,
    onDisconnect: () -> Unit,
    onSelectAll: () -> Unit,
    onCopy: () -> Unit,
    onHostPaste: () -> Unit,
    onHistory: () -> Unit,
    onTextInput: () -> Unit,
    onTogglePanel: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        FlowRow(
            modifier = Modifier.fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.foundation.layout.Box {
                    ToolIcon(AppIcons.Settings, stringResource(R.string.settings)) { showMenu = true }
                    DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                        BasicDropdownMenuItem(stringResource(R.string.settings), AppIcons.Settings, onClick = {
                            showMenu = false
                            onSettings()
                        })
                        BasicDropdownMenuItem(stringResource(R.string.disconnect), AppIcons.Disconnect, onClick = {
                            showMenu = false
                            onDisconnect()
                        })
                    }
                }
                Icon(AppIcons.Bluetooth, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(
                    deviceName.ifBlank { stringResource(R.string.remote) },
                    modifier = Modifier.padding(start = 4.dp).widthIn(max = 105.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelLarge
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                VerticalDivider(Modifier.padding(end = 6.dp).height(30.dp))
                IconButton(onClick = onSelectAll, modifier = Modifier.size(44.dp)) {
                    Icon(
                        painterResource(R.drawable.ic_select_all_text),
                        contentDescription = stringResource(R.string.pico_select_all),
                        modifier = Modifier.size(20.dp)
                    )
                }
                ToolIcon(Icons.Rounded.ContentCopy, stringResource(R.string.pico_copy), onCopy)
                ToolIcon(Icons.Rounded.ContentPaste, stringResource(R.string.pico_host_paste), onHostPaste)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                VerticalDivider(Modifier.padding(end = 6.dp).height(30.dp))
                if (recording) {
                    TextButton(onClick = onHistory) {
                        Text(stringResource(R.string.macro_finish), color = MaterialTheme.colorScheme.error)
                    }
                } else {
                    ToolIcon(Icons.AutoMirrored.Rounded.Assignment, stringResource(R.string.pico_clipboard_history), onHistory)
                }
                ToolIcon(AppIcons.Input, stringResource(R.string.pico_send_text), onTextInput)
                FilledTonalButton(
                    onClick = onTogglePanel,
                    modifier = Modifier.width(124.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp)
                ) {
                    Icon(
                        if (showTouchpad) AppIcons.Keyboard else AppIcons.Mouse,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        stringResource(if (showTouchpad) R.string.keyboard else R.string.pico_touchpad),
                        modifier = Modifier.padding(start = 4.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun ToolIcon(icon: ImageVector, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(44.dp)) {
        Icon(icon, contentDescription = label, modifier = Modifier.size(20.dp))
    }
}
