package com.atharok.btremote.ui.views.keyboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.atharok.btremote.R
import com.atharok.btremote.domain.entities.remoteInput.keyboard.TextSendResult
import kotlinx.coroutines.launch

@Composable
internal fun RemoteTextInput(
    draft: String,
    onDraftChange: (String) -> Unit,
    onPaste: () -> Unit,
    onSend: suspend (String) -> TextSendResult,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(focusRequester) {
        focusRequester.requestFocus()
        withFrameNanos {}
        keyboard?.show()
    }
    val scope = rememberCoroutineScope()
    var isSending by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<TextSendResult?>(null) }
    val canSend = !isSending && draft.isNotEmpty()
    val send: () -> Unit = {
        if (canSend && !isSending) {
            isSending = true
            scope.launch {
                try {
                    result = onSend(draft)
                } finally {
                    isSending = false
                }
            }
        }
    }
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        OutlinedTextField(
            value = draft,
            onValueChange = {
                onDraftChange(it)
                result = null
            },
            placeholder = { Text(stringResource(R.string.pico_send_text)) },
            leadingIcon = {
                IconButton(onClick = {
                    keyboard?.hide()
                    onDismiss()
                }) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.close))
                }
            },
            trailingIcon = {
                Row {
                    IconButton(enabled = !isSending, onClick = {
                        onPaste()
                        result = null
                    }) {
                        Icon(Icons.Rounded.ContentPaste, stringResource(R.string.pico_paste_phone_clipboard))
                    }
                    IconButton(onClick = send, enabled = canSend) {
                        Icon(Icons.AutoMirrored.Rounded.Send, stringResource(R.string.send))
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
            readOnly = isSending,
            minLines = 1,
            maxLines = 3,
            isError = result?.accepted == false,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { send() })
        )
        val message = if (isSending) R.string.pico_sending_text else result?.messageId
        if (message != null) {
            Text(
                stringResource(message),
                color = if (!isSending && result?.accepted == false) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

internal val TextSendResult.messageId: Int
    get() = when (this) {
        TextSendResult.KEYSTROKES_SENT -> R.string.pico_text_sent
        TextSendResult.PASTE_KEY_SENT -> R.string.clipboard_paste_key_sent
        TextSendResult.KEYBOARD_SEND_FAILED -> R.string.pico_text_send_failed
        TextSendResult.RECEIVER_UNAVAILABLE -> R.string.clipboard_receiver_unavailable
        TextSendResult.CLIPBOARD_REJECTED -> R.string.clipboard_receiver_rejected
        TextSendResult.TEXT_TOO_LONG -> R.string.clipboard_text_too_long
        TextSendResult.PASTE_KEY_FAILED -> R.string.clipboard_paste_key_failed
    }
