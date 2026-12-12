package com.atharok.btremote.ui.views.mouse

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.atharok.btremote.R
import com.atharok.btremote.domain.entities.remoteInput.MouseAction
import com.atharok.btremote.ui.components.customButtons.IconSurfaceButton

private data class MouseButton(val label: Int, val icon: Int, val action: MouseAction, val weight: Float)

private val mouseButtons = listOf(
    MouseButton(R.string.pico_mouse_left, R.drawable.ic_mouse_button_left, MouseAction.MOUSE_CLICK_LEFT, 3f),
    MouseButton(R.string.pico_mouse_middle, R.drawable.ic_mouse_button_middle, MouseAction.MOUSE_CLICK_MIDDLE, 2f),
    MouseButton(R.string.pico_mouse_right, R.drawable.ic_mouse_button_right, MouseAction.MOUSE_CLICK_RIGHT, 3f)
)

@Composable
fun MousePadLayout(
    mouseSpeed: Float,
    scrollSpeed: Float,
    shouldInvertMouseScrollingDirection: Boolean,
    useGyroscope: Boolean,
    onGyroscopeChange: (Boolean) -> Unit,
    sendMouseInput: (MouseAction, Float, Float, Float) -> Unit,
    onEnterPressed: () -> Unit,
    onEscPressed: () -> Unit,
    showHint: Boolean,
    onInteraction: () -> Unit,
    modifier: Modifier = Modifier
) {
    var heldButton by remember { mutableStateOf(MouseAction.NONE) }
    val sendInput by rememberUpdatedState(sendMouseInput)
    val view = LocalView.current
    val radius = dimensionResource(R.dimen.card_corner_radius)

    DisposableEffect(Unit) {
        onDispose {
            if (heldButton != MouseAction.NONE) sendInput(MouseAction.NONE, 0f, 0f, 0f)
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        if (heldButton != MouseAction.NONE) {
            heldButton = MouseAction.NONE
            sendInput(MouseAction.NONE, 0f, 0f, 0f)
        }
    }

    if (useGyroscope) {
        MouseGyroscope(mouseSpeed, onMousePositionChange = { x, y ->
            sendInput(heldButton, x, y, 0f)
        })
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.fillMaxWidth().weight(4f)) {
            MousePad(
                mouseSpeed = mouseSpeed,
                scrollSpeed = scrollSpeed,
                onClick = { action ->
                    if (heldButton == MouseAction.NONE) {
                        sendInput(action, 0f, 0f, 0f)
                        sendInput(MouseAction.NONE, 0f, 0f, 0f)
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        true
                    } else false
                },
                sendMousePosition = { x, y -> sendInput(heldButton, x, y, 0f) },
                sendMouseScroll = { wheel ->
                    sendInput(heldButton, 0f, 0f, if (shouldInvertMouseScrollingDirection) -wheel else wheel)
                },
                showHint = showHint,
                onInteraction = onInteraction,
                shape = RoundedCornerShape(topStart = radius, topEnd = radius),
                modifier = Modifier.fillMaxSize()
            )
            Row(
                modifier = Modifier.align(Alignment.TopStart).padding(start = 8.dp, top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = {
                        onEscPressed()
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    },
                    modifier = Modifier.height(48.dp),
                    shape = RoundedCornerShape(8.dp)
                ) { Text("Esc") }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Row(
                        modifier = Modifier.height(48.dp)
                            .toggleable(value = useGyroscope, role = Role.Switch, onValueChange = onGyroscopeChange)
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(stringResource(R.string.pico_gyroscope), style = MaterialTheme.typography.labelMedium)
                        Switch(checked = useGyroscope, onCheckedChange = null)
                    }
                }
            }
            FilledTonalButton(
                onClick = {
                    onEnterPressed()
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                },
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 8.dp)
                    .width(100.dp).height(48.dp),
                shape = RoundedCornerShape(8.dp)
            ) { Text("Enter") }
        }

        Row(
            modifier = Modifier.fillMaxWidth().weight(1f),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            for ((label, icon, action, weight) in mouseButtons) {
                IconSurfaceButton(
                    image = ImageVector.vectorResource(icon),
                    contentDescription = stringResource(label),
                    touchDown = {
                        if (heldButton == MouseAction.NONE) {
                            heldButton = action
                            sendInput(action, 0f, 0f, 0f)
                        }
                    },
                    touchUp = {
                        if (heldButton == action) {
                            heldButton = MouseAction.NONE
                            sendInput(MouseAction.NONE, 0f, 0f, 0f)
                        }
                    },
                    modifier = Modifier.weight(weight).fillMaxHeight(),
                    shape = RoundedCornerShape(
                        bottomStart = if (action == MouseAction.MOUSE_CLICK_LEFT) radius else 0.dp,
                        bottomEnd = if (action == MouseAction.MOUSE_CLICK_RIGHT) radius else 0.dp
                    )
                )
            }
        }
    }
}
