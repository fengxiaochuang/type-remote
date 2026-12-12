package com.atharok.btremote.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.atharok.btremote.R
import com.atharok.btremote.domain.entities.remoteInput.keyboard.KeyboardKey
import com.atharok.btremote.domain.entities.remoteInput.keyboard.KeyboardMacro
import com.atharok.btremote.domain.entities.remoteInput.keyboard.MacroEvent
import com.atharok.btremote.domain.entities.remoteInput.keyboard.macroKeyboardLayout

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ClipboardHistorySheet(
    entries: List<String>,
    macros: List<KeyboardMacro>?,
    macroLoadFailed: Boolean,
    connected: Boolean,
    sending: Boolean,
    snackbar: SnackbarHostState,
    onPastePhone: () -> Unit,
    onSend: (String) -> Unit,
    onEdit: (String) -> Unit,
    onDeleteEntry: (String, Int) -> Unit,
    onClear: () -> Unit,
    onStartRecording: () -> Unit,
    onPlay: (KeyboardMacro) -> Unit,
    onDeleteMacro: (KeyboardMacro, Int) -> Unit,
    onDismiss: () -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }
    var confirmClear by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = null
    ) {
        Column(Modifier.fillMaxWidth().heightIn(max = 320.dp).padding(horizontal = 16.dp)) {
            PrimaryTabRow(selectedTabIndex = tab) {
                Tab(tab == 0, { tab = 0 }, text = { Text(stringResource(R.string.history_clipboard_tab)) })
                Tab(tab == 1, { tab = 1 }, text = { Text(stringResource(R.string.history_macro_tab)) })
            }
            key(tab) {
                LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth()) {
                    if (tab == 0) {
                        if (entries.isEmpty()) item {
                            Text(stringResource(R.string.pico_empty_history), Modifier.padding(vertical = 16.dp))
                        }
                        itemsIndexed(entries, key = { _, entry -> entry }) { index, entry ->
                            val count = entry.codePointCount(0, entry.length)
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.AutoMirrored.Rounded.Assignment, null, Modifier.size(24.dp))
                                Column(
                                    Modifier.weight(1f).clickable(enabled = !sending) { onEdit(entry) }
                                        .padding(8.dp)
                                ) {
                                    Text(entry, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        pluralStringResource(R.plurals.history_characters, count, count),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                                TextButton(onClick = { onSend(entry) }, enabled = connected && !sending) {
                                    Text(stringResource(R.string.send))
                                }
                                IconButton(onClick = { onEdit(entry) }, enabled = !sending) {
                                    Icon(Icons.Rounded.Edit, stringResource(R.string.history_edit))
                                }
                                IconButton(onClick = { onDeleteEntry(entry, index) }, enabled = !sending) {
                                    Icon(Icons.Rounded.Delete, stringResource(R.string.delete))
                                }
                            }
                        }
                    } else if (macros.isNullOrEmpty()) {
                        item {
                            Column(Modifier.padding(vertical = 16.dp)) {
                                when {
                                    macroLoadFailed -> Text(stringResource(R.string.macro_storage_error))
                                    macros == null -> Text(stringResource(R.string.macro_loading))
                                    else -> {
                                        Text(stringResource(R.string.macro_empty), style = MaterialTheme.typography.titleMedium)
                                        Text(stringResource(R.string.macro_empty_hint))
                                    }
                                }
                            }
                        }
                    } else {
                        itemsIndexed(macros, key = { _, macro -> macro.id }) { index, macro ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Bolt, null, Modifier.size(24.dp))
                                MacroSequence(macro, Modifier.weight(1f).padding(8.dp))
                                TextButton(onClick = { onPlay(macro) }, enabled = connected && !sending) {
                                    Text(stringResource(R.string.macro_play))
                                }
                                IconButton(onClick = { onDeleteMacro(macro, index) }, enabled = !sending) {
                                    Icon(Icons.Rounded.Delete, stringResource(R.string.delete))
                                }
                            }
                        }
                    }
                }
            }
            SnackbarHost(snackbar)
            if (tab == 0) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    IconButton(onClick = onPastePhone, enabled = !sending) {
                        Icon(Icons.AutoMirrored.Rounded.Assignment, stringResource(R.string.pico_paste_phone_clipboard))
                    }
                    if (entries.isNotEmpty()) {
                        TextButton(onClick = { confirmClear = true }, enabled = !sending) {
                            Text(stringResource(R.string.history_clear_all))
                        }
                    }
                }
            } else if (tab == 1) {
                Row(
                    Modifier.padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(onClick = onStartRecording, enabled = connected && macros != null && !sending) {
                        Text(stringResource(R.string.macro_start))
                    }
                    Text(
                        stringResource(R.string.macro_start_hint),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.history_clear_all)) },
            text = { Text(stringResource(R.string.history_clear_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    onClear()
                }) { Text(stringResource(R.string.history_clear_all)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text(stringResource(android.R.string.cancel)) }
            }
        )
    }
}

@Composable
private fun MacroSequence(macro: KeyboardMacro, modifier: Modifier = Modifier) {
    FlowRow(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        for (event in macro.events) {
            when (event) {
                is MacroEvent.Text -> Text(event.value)
                is MacroEvent.Key -> Text(
                    event.label(),
                    Modifier.background(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.shapes.extraSmall)
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    }
}

private fun MacroEvent.Key.label(): String = buildList {
    if (modifiers and 0x11 != 0) add("Ctrl")
    if (modifiers and 0x22 != 0) add("Shift")
    if (modifiers and 0x44 != 0) add("Alt")
    if (modifiers and 0x88 != 0) add("Win")
    when (key) {
        null -> Unit
        KeyboardKey.KEY_ENTER -> add("Enter")
        KeyboardKey.KEY_TAB -> add("Tab")
        KeyboardKey.KEY_DELETE -> add("Backspace")
        KeyboardKey.KEY_FORWARD_DELETE -> add("Delete")
        KeyboardKey.KEY_UP_ARROW -> add("↑")
        KeyboardKey.KEY_DOWN_ARROW -> add("↓")
        KeyboardKey.KEY_LEFT_ARROW -> add("←")
        KeyboardKey.KEY_RIGHT_ARROW -> add("→")
        KeyboardKey.KEY_SPACE_BAR -> add("Space")
        KeyboardKey.KEY_PAGE_UP -> add("PgUp")
        KeyboardKey.KEY_PAGE_DOWN -> add("PgDn")
        else -> {
            val character = (' '..'~').firstOrNull {
                macroKeyboardLayout.getKeyboardKey(it).contentEquals(byteArrayOf(0, key.byte))
            }
            add(character?.uppercase() ?: key.name.removePrefix("KEY_").split('_').joinToString(" ") {
                it.lowercase().replaceFirstChar(Char::uppercaseChar)
            })
        }
    }
}.joinToString("+")
