package com.atharok.btremote.ui.views.mouse

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.atharok.btremote.R
import com.atharok.btremote.common.utils.TAP_DURATION_MAX
import com.atharok.btremote.domain.entities.remoteInput.MouseAction
import com.atharok.btremote.ui.components.DefaultElevatedCard
import kotlinx.coroutines.delay

private const val LONG_PRESS_MILLIS = 450L
private const val SCROLL_STEP_PIXELS = 20f

internal fun mousePadClick(fingers: Int, durationMillis: Long, moved: Boolean): MouseAction? {
    if (moved) return null
    return when (fingers) {
        1 -> if (durationMillis >= LONG_PRESS_MILLIS) MouseAction.MOUSE_CLICK_RIGHT else MouseAction.MOUSE_CLICK_LEFT
        2 -> if (durationMillis < LONG_PRESS_MILLIS) MouseAction.MOUSE_CLICK_RIGHT else null
        3 -> if (durationMillis < TAP_DURATION_MAX) MouseAction.MOUSE_CLICK_MIDDLE else null
        else -> null
    }
}

@Composable
fun MousePad(
    mouseSpeed: Float,
    scrollSpeed: Float,
    onClick: (MouseAction) -> Boolean,
    sendMousePosition: (Float, Float) -> Unit,
    sendMouseScroll: (Float) -> Unit,
    showHint: Boolean,
    onInteraction: () -> Unit,
    shape: Shape,
    modifier: Modifier = Modifier
) {
    val click by rememberUpdatedState(onClick)
    val move by rememberUpdatedState(sendMousePosition)
    val scroll by rememberUpdatedState(sendMouseScroll)
    val interact by rememberUpdatedState(onInteraction)
    var clickSequence by remember { mutableIntStateOf(0) }
    var flash by remember { mutableStateOf(false) }
    LaunchedEffect(clickSequence) {
        if (clickSequence > 0) {
            flash = true
            delay(130)
            flash = false
        }
    }

    DefaultElevatedCard(modifier = modifier, shape = shape) {
        Box(
            modifier = Modifier.fillMaxSize()
                .background(if (flash) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                .pointerInput(mouseSpeed, scrollSpeed) {
                    val driftLimit = 6.dp.toPx()
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        var maxFingers = currentEvent.changes.count { it.pressed }
                        var drift = 0f
                        var scrollRemainder = 0f
                        var moved = false
                        while (true) {
                            val changes = awaitPointerEvent().changes
                            if (changes.any { it.isConsumed }) break
                            val pressed = changes.filter { it.pressed }
                            maxFingers = maxOf(maxFingers, pressed.size)
                            drift += changes.maxOf { it.positionChange().getDistance() }
                            if (!moved && drift > driftLimit) {
                                moved = true
                                interact()
                            }

                            if (pressed.isEmpty()) {
                                val duration = changes.maxOf { it.uptimeMillis } - down.uptimeMillis
                                val action = mousePadClick(maxFingers, duration, moved)
                                if (action != null && click(action)) {
                                    clickSequence++
                                    interact()
                                }
                                changes.forEach { it.consume() }
                                break
                            }

                            // 移动按“当前按下手数”实时响应，单指不等待滑动阈值，避免起步空程。
                            // maxFingers 是整段手势的峰值，只用于抬手时的点击手数判定；不能用它门控移动，
                            // 否则第二指瞬时接触后再抬起，峰值停在 2，单指移动会被一直关闭到抬手。
                            if (pressed.size == 1) {
                                val delta = pressed.single().positionChange()
                                if (delta.x != 0f || delta.y != 0f) move(delta.x * mouseSpeed, delta.y * mouseSpeed)
                            } else if (moved && pressed.size == 2) {
                                scrollRemainder += pressed.map { it.positionChange().y }.average().toFloat()
                                val steps = (scrollRemainder / SCROLL_STEP_PIXELS).toInt()
                                if (steps != 0) {
                                    scroll(steps * scrollSpeed)
                                    scroll(0f)
                                    scrollRemainder -= steps * SCROLL_STEP_PIXELS
                                }
                            }
                            changes.forEach { it.consume() }
                        }
                    }
                }
        ) {
            if (showHint) {
                Surface(
                    modifier = Modifier.align(Alignment.BottomCenter).padding(start = 8.dp, end = 8.dp, bottom = 58.dp),
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Text(
                        text = stringResource(R.string.pico_touchpad_gesture_hint),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
    }
}
