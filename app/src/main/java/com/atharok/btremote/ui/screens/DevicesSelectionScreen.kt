package com.atharok.btremote.ui.screens

import android.bluetooth.BluetoothHidDevice
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.atharok.btremote.R
import com.atharok.btremote.common.utils.AppIcons
import com.atharok.btremote.common.utils.isMacAddress
import com.atharok.btremote.domain.entities.DeviceEntity
import com.atharok.btremote.domain.entities.DeviceHidConnectionState
import com.atharok.btremote.presentation.services.BluetoothHidService
import com.atharok.btremote.presentation.viewmodel.DeviceSelectionViewModel
import com.atharok.btremote.ui.components.AppScaffold
import com.atharok.btremote.ui.components.BasicDropdownMenuItem
import com.atharok.btremote.ui.components.BasicOverflowMenu
import com.atharok.btremote.ui.components.DefaultElevatedCard
import com.atharok.btremote.ui.components.HelpIconButton
import com.atharok.btremote.ui.components.LoadingDialog
import com.atharok.btremote.ui.components.SettingsIconButton
import com.atharok.btremote.ui.components.SimpleDialog
import com.atharok.btremote.ui.components.TemplateDialog
import com.atharok.btremote.ui.components.TextLarge
import com.atharok.btremote.ui.components.TextMedium
import com.atharok.btremote.ui.components.TextNormal
import com.atharok.btremote.ui.components.TextNormalSecondary
import com.atharok.btremote.ui.views.DeviceItemView
import com.atharok.btremote.ui.views.DevicesSelectionScreenHelpModalBottomSheet
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel

private data class InternalDevice(val name: String, val macAddress: String)

@Composable
fun DevicesSelectionScreen(
    isBluetoothEnabled: Boolean,
    isBluetoothServiceRunning: Boolean,
    isBluetoothHidProfileRegistered: Boolean,
    bluetoothDeviceHidConnectionState: DeviceHidConnectionState,
    closeApp: () -> Unit,
    navigateToRemoteScreen: (deviceName: String) -> Unit,
    navigateToDeviceDiscoveryScreen: () -> Unit,
    navigateToDistantDevicePairScreen: () -> Unit,
    navigateToSettings: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DeviceSelectionViewModel = koinViewModel(),
    context: Context = LocalContext.current
) {
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState: SnackbarHostState = remember { SnackbarHostState() }

    val devices: List<DeviceEntity> by viewModel.devicesFlow.collectAsStateWithLifecycle()
    val autoConnectDeviceAddress: String by viewModel.getAutoConnectDeviceAddressFlow().collectAsStateWithLifecycle("")
    val favoriteDevices: List<String> by viewModel.getFavoriteDevices().collectAsStateWithLifecycle(emptyList())

    var showBluetoothAddressDialog: Boolean by remember { mutableStateOf(false) }
    var showHelpBottomSheet: Boolean by remember { mutableStateOf(false) }
    var deviceToAutoConnect: InternalDevice? by remember { mutableStateOf(null) }
    var deviceToUnpair: InternalDevice? by remember { mutableStateOf(null) }

    BackHandler(enabled = true, onBack = closeApp)

    // If the service isn't started and Bluetooth is enabled, we start the service.
    LaunchedEffect(isBluetoothServiceRunning) {
        if(!isBluetoothServiceRunning && isBluetoothEnabled) {
            BluetoothHidService.start(context)
        }
    }

    // If a connection has been established with a remote device, we open the remote control view.
    LaunchedEffect(bluetoothDeviceHidConnectionState.state) {
        if(bluetoothDeviceHidConnectionState.state == BluetoothHidDevice.STATE_CONNECTED) {
            navigateToRemoteScreen(bluetoothDeviceHidConnectionState.deviceName)
        }
    }

    // Fetch the device's paired Bluetooth devices.
    LaunchedEffect(bluetoothDeviceHidConnectionState.state) {
        if (bluetoothDeviceHidConnectionState.state == BluetoothHidDevice.STATE_DISCONNECTED) {
            viewModel.findBondedDevices()
        }
    }

    StatelessDevicesSelectionScreen(
        snackbarHostState = snackbarHostState,
        isBluetoothServiceRunning = isBluetoothServiceRunning,

        connectDevice = {
            if(!viewModel.connectDevice(macAddress = it)) {
                viewModel.disconnectDevice()
                viewModel.connectDevice(macAddress = it)
            }
        },
        devices = devices,
        favoriteAddresses = favoriteDevices,
        saveFavoriteDevice = {
            if(favoriteDevices.contains(it)) {
                viewModel.saveFavoriteDevices(favoriteDevices - it)
            } else {
                viewModel.saveFavoriteDevices(favoriteDevices + it)
            }
        },
        autoConnectDeviceAddress = autoConnectDeviceAddress,
        onDeviceToAutoConnectChanged = { deviceToAutoConnect = it },
        onDeviceToUnpairChanged = { deviceToUnpair = it },

        topBarActions = {
            TopBarActions(
                navigateToDeviceDiscoveryScreen = navigateToDeviceDiscoveryScreen,
                navigateToDistantDevicePairScreen = navigateToDistantDevicePairScreen,
                navigateToSettings = navigateToSettings,
                onShowBluetoothAddressDialogChanged = { showBluetoothAddressDialog = it },
                showHelpBottomSheet = showHelpBottomSheet,
                onShowHelpBottomSheetChanged = { showHelpBottomSheet = it }
            )
        },

        overlayView = {
            // Dialog / ModalBottomSheet
            when {
                isBluetoothServiceRunning && !isBluetoothHidProfileRegistered -> {
                    SimpleDialog(
                        confirmButtonText = stringResource(id = R.string.retry),
                        dismissButtonText = stringResource(id = R.string.close),
                        onConfirmation = {
                            BluetoothHidService.stop(context) // isBluetoothServiceRunning becomes false, so the service will be restarted via LaunchedEffect(isBluetoothServiceRunning)
                        },
                        onDismissRequest = closeApp,
                        dialogTitle = stringResource(id = R.string.error),
                        dialogText = stringResource(id = R.string.bluetooth_failed_to_register_app_message)
                    )
                }
                bluetoothDeviceHidConnectionState.state == BluetoothHidDevice.STATE_CONNECTING -> {
                    LoadingDialog(
                        title = stringResource(id = R.string.connection),
                        message = stringResource(id = R.string.bluetooth_device_connecting_message, bluetoothDeviceHidConnectionState.deviceName),
                        buttonText = stringResource(id = android.R.string.cancel),
                        onButtonClick = {
                            viewModel.disconnectDevice()
                        }
                    )
                }
                showHelpBottomSheet -> {
                    DevicesSelectionScreenHelpModalBottomSheet(
                        onDismissRequest = { showHelpBottomSheet = false }
                    )
                }
                showBluetoothAddressDialog -> {
                    BluetoothAddressDialog(
                        connectDevice = {
                            showBluetoothAddressDialog = false
                            viewModel.connectDevice(it)
                        },
                        close = {
                            showBluetoothAddressDialog = false
                        }
                    )
                }
                deviceToUnpair != null -> {
                    UnpairDeviceDialog(
                        title = deviceToUnpair?.name ?: "",
                        unpairDevice = {
                            val result = viewModel.unpairDevice(deviceToUnpair?.macAddress)
                            coroutineScope.launch { snackbarHostState.showSnackbar(result.message) }
                            deviceToUnpair = null
                        },
                        onDismissRequest = {
                            deviceToUnpair = null
                        }
                    )
                }
                deviceToAutoConnect != null -> {
                    AutoConnectDeviceDialog(
                        deviceName = deviceToAutoConnect?.name ?: "",
                        deviceAddress = deviceToAutoConnect?.macAddress ?: "",
                        currentAutoConnectDeviceAddress = autoConnectDeviceAddress,
                        saveAutoConnectDeviceAddress = {
                            viewModel.saveAutoConnectDeviceAddress(it)
                            deviceToAutoConnect = null
                        },
                        onDismissRequest = {
                            deviceToAutoConnect = null
                        }
                    )
                }
            }
        },

        modifier = modifier
    )
}

@Composable
private fun StatelessDevicesSelectionScreen(
    snackbarHostState: SnackbarHostState,
    isBluetoothServiceRunning: Boolean,

    connectDevice: (String) -> Unit,
    devices: List<DeviceEntity>,
    favoriteAddresses: List<String>,
    saveFavoriteDevice: (String) -> Unit,
    autoConnectDeviceAddress: String,
    onDeviceToAutoConnectChanged: (InternalDevice) -> Unit,
    onDeviceToUnpairChanged: (InternalDevice) -> Unit,

    topBarActions: @Composable (RowScope.() -> Unit),
    overlayView: @Composable () -> Unit,

    modifier: Modifier = Modifier
) {
    AppScaffold(
        title = stringResource(id = R.string.devices),
        modifier = modifier,
        topBarActions = topBarActions,
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState)
        }
    ) { innerPadding ->
        DevicesListView(
            devices = devices,
            favoriteAddresses = favoriteAddresses,
            connectDevice = connectDevice,
            autoConnectDeviceAddress = autoConnectDeviceAddress,
            autoConnect = onDeviceToAutoConnectChanged,
            saveFavoriteDevice = saveFavoriteDevice,
            unpairDevice = onDeviceToUnpairChanged,
            isBluetoothServiceRunning = isBluetoothServiceRunning,
            modifier = Modifier,
            contentPadding = innerPadding
        )

        // Dialog / ModalBottomSheet
        overlayView()
    }
}

@Composable
private fun DevicesListView(
    devices: List<DeviceEntity>,
    favoriteAddresses: List<String>,
    connectDevice: (String) -> Unit,
    autoConnectDeviceAddress: String,
    autoConnect: (InternalDevice) -> Unit,
    saveFavoriteDevice: (String) -> Unit,
    unpairDevice: (InternalDevice) -> Unit,
    isBluetoothServiceRunning: Boolean,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp)
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = contentPadding
    ) {
        item {
            InfoView(
                isBluetoothServiceRunning = isBluetoothServiceRunning,
                modifier = Modifier.padding(
                    horizontal = dimensionResource(R.dimen.padding_max),
                    vertical = dimensionResource(R.dimen.padding_large)
                )
            )
        }

        if (devices.isNotEmpty()) {
            item {
                TextNormalSecondary(
                    text = stringResource(id = R.string.paired_devices),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = dimensionResource(id = R.dimen.padding_max),
                            vertical = dimensionResource(id = R.dimen.padding_normal)
                        )
                )
            }
            items(devices, key = { it.macAddress }) { device ->
                DeviceItemView(
                    name = device.name,
                    macAddress = device.macAddress,
                    icon = device.imageVector,
                    isAutoConnectDeviceAddress = autoConnectDeviceAddress == device.macAddress,
                    autoConnect = { autoConnect(InternalDevice(device.name, device.macAddress)) },
                    isFavoriteDevice = device.macAddress in favoriteAddresses,
                    onFavoriteDeviceChanged = {
                        saveFavoriteDevice(device.macAddress)
                    },
                    unpair = { unpairDevice(InternalDevice(device.name, device.macAddress)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { connectDevice(device.macAddress) }
                        .padding(dimensionResource(id = R.dimen.padding_max))
                )
            }
        }

        if (devices.isEmpty()) {
            item {
                TextNormalSecondary(
                    text = stringResource(id = R.string.no_device_registered),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = dimensionResource(id = R.dimen.padding_max),
                            vertical = dimensionResource(id = R.dimen.padding_normal)
                        )
                )
            }
        }
    }
}

@Composable
private fun InfoView(
    isBluetoothServiceRunning: Boolean,
    modifier: Modifier = Modifier
) {
    DefaultElevatedCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(dimensionResource(id = R.dimen.padding_max)),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.Start
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = dimensionResource(id = R.dimen.padding_medium)),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dimensionResource(id = R.dimen.padding_normal))
            ) {
                Icon(
                    imageVector = AppIcons.Info,
                    contentDescription = stringResource(R.string.information)
                )
                TextMedium(
                    text = stringResource(R.string.information),
                    maxLines = 1
                )
            }
            if(!isBluetoothServiceRunning) {
                TextNormalSecondary(
                    text = stringResource(R.string.help_info_hid_service_not_initialized_message),
                    color = MaterialTheme.colorScheme.error
                )
            } else {
                TextNormalSecondary(text = stringResource(R.string.help_info_message))
            }
        }
    }
}

@Composable
private fun TopBarActions(
    navigateToDeviceDiscoveryScreen: () -> Unit,
    navigateToDistantDevicePairScreen: () -> Unit,
    navigateToSettings: () -> Unit,
    onShowBluetoothAddressDialogChanged: (Boolean) -> Unit,
    showHelpBottomSheet: Boolean,
    onShowHelpBottomSheetChanged: (Boolean) -> Unit,
) {
    BasicOverflowMenu(
        icon = AppIcons.BluetoothPairing,
        contentDescription = stringResource(id = R.string.pairing_a_device)
    ) { closeDropdownMenu: () -> Unit ->

        // Device Discovery
        BasicDropdownMenuItem(
            text = stringResource(id = R.string.pairing_a_device),
            icon = AppIcons.BluetoothPairing,
            onClick = {
                closeDropdownMenu()
                navigateToDeviceDiscoveryScreen()
            }
        )

        // Distant Device Pair
        BasicDropdownMenuItem(
            text = stringResource(id = R.string.pairing_from_the_remote_device),
            icon = AppIcons.BluetoothPairing,
            onClick = {
                closeDropdownMenu()
                navigateToDistantDevicePairScreen()
            }
        )

        // Show Bluetooth Address Dialog
        BasicDropdownMenuItem(
            text = stringResource(id = R.string.enter_bluetooth_address_manually),
            icon = AppIcons.Keyboard,
            onClick = {
                closeDropdownMenu()
                onShowBluetoothAddressDialogChanged(true)
            }
        )
    }

    HelpIconButton(onClick = { onShowHelpBottomSheetChanged(!showHelpBottomSheet) })
    SettingsIconButton(navigateToSettings)
}

@Composable
private fun BluetoothAddressDialog(
    connectDevice: (String) -> Unit,
    close: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusRequester = remember { FocusRequester() }
    val textState = remember { mutableStateOf("") }
    val showError = remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    TemplateDialog(
        title = {
            TextLarge(text = stringResource(id = R.string.bluetooth_address))
        },
        content = {
            Column {
                TextNormal(text = stringResource(id = R.string.bluetooth_address_prompt))
                OutlinedTextField(
                    value = textState.value,
                    onValueChange = { textState.value = it },
                    modifier = Modifier
                        .padding(vertical = dimensionResource(id = R.dimen.padding_medium))
                        .focusRequester(focusRequester),
                    keyboardOptions = KeyboardOptions.Default.copy(
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if(isMacAddress(textState.value)) {
                                connectDevice(textState.value)
                            } else {
                                showError.value = true
                            }
                        }
                    ),
                    singleLine = true
                )
                if(showError.value) {
                    TextNormal(
                        text = stringResource(id = R.string.bluetooth_address_wrong_format),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        modifier = modifier,
        confirmButtonText = stringResource(id = R.string.connection),
        onConfirmation = {
            if(isMacAddress(textState.value)) {
                connectDevice(textState.value)
            } else {
                showError.value = true
            }
        },
        dismissButtonText = stringResource(id = R.string.close),
        onDismissRequest = close
    )
}

@Composable
private fun UnpairDeviceDialog(
    title: String,
    unpairDevice: () -> Unit,
    onDismissRequest: () -> Unit
) {
    SimpleDialog(
        confirmButtonText = stringResource(id = R.string.unpair),
        dismissButtonText = stringResource(id = android.R.string.cancel),
        onConfirmation = unpairDevice,
        onDismissRequest = onDismissRequest,
        dialogTitle = title,
        dialogText = stringResource(id = R.string.unpair_device_warning_message)
    )
}

@Composable
private fun AutoConnectDeviceDialog(
    deviceName: String,
    deviceAddress: String,
    currentAutoConnectDeviceAddress: String,
    saveAutoConnectDeviceAddress: (String) -> Unit,
    onDismissRequest: () -> Unit
) {
    val macAddressToAutoConnect: String
    @StringRes val messageRes: Int

    if(deviceAddress == currentAutoConnectDeviceAddress) {
        // Disabled auto connect
        macAddressToAutoConnect = ""
        messageRes = R.string.disabled_automatic_connection_message
    } else {
        // Enabled/Replaced auto connect
        macAddressToAutoConnect = deviceAddress
        messageRes = R.string.enabled_automatic_connection_message
    }

    SimpleDialog(
        confirmButtonText = stringResource(id = android.R.string.ok),
        dismissButtonText = stringResource(id = android.R.string.cancel),
        onConfirmation = {
            saveAutoConnectDeviceAddress(macAddressToAutoConnect)
        },
        onDismissRequest = onDismissRequest,
        dialogTitle = deviceName,
        dialogText = stringResource(messageRes)
    )
}
