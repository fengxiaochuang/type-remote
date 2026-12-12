package com.atharok.btremote.ui.views.keyboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.LastPage
import androidx.compose.material.icons.rounded.FirstPage
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.atharok.btremote.R
import com.atharok.btremote.domain.entities.remoteInput.keyboard.KeyboardKey
import com.atharok.btremote.domain.entities.remoteInput.keyboard.virtualKeyboard.EnglishUSVirtualKeyboardLayout
import kotlin.math.abs

private data class PcKey(
    val label: String,
    val code: KeyboardKey,
    val width: Float = 1f,
    val shifted: Char? = null,
    val modifierMask: Int = 0,
    val comboMask: Int = 0,
    val icon: ImageVector? = null,
    val description: String? = null
)

private fun modifierKey(label: String, code: KeyboardKey, width: Float = 1f) =
    PcKey(label, code, width, modifierMask = code.byte.toInt() and 0xff)

private val shift = modifierKey("Shift ⇧", KeyboardKey.KEY_SHIFT_LEFT, 1.45f)
private val ctrl = modifierKey("Ctrl ⌃", KeyboardKey.KEY_CTRL_LEFT, 1.25f)
private val meta = modifierKey("Win ⌘", KeyboardKey.KEY_META_LEFT, 1.55f)
private val alt = modifierKey("Alt ⌥", KeyboardKey.KEY_ALT, 1.15f)
private val rightCtrl = modifierKey("Ctrl ⌃", KeyboardKey.KEY_CTRL_RIGHT)
private val rightAlt = modifierKey("Alt ⌥", KeyboardKey.KEY_ALT_GR)
private val rightShift = modifierKey("Shift ⇧", KeyboardKey.KEY_SHIFT_RIGHT)
private val shiftMask = shift.modifierMask or rightShift.modifierMask

private val upArrow = PcKey("↑", KeyboardKey.KEY_UP_ARROW)
private val downArrow = PcKey("↓", KeyboardKey.KEY_DOWN_ARROW)
private val leftArrow = PcKey("←", KeyboardKey.KEY_LEFT_ARROW)
private val rightArrow = PcKey("→", KeyboardKey.KEY_RIGHT_ARROW)
private val arrows = listOf(leftArrow, downArrow, rightArrow)

private val enter = PcKey("Enter", KeyboardKey.KEY_ENTER, 1.7f)
private val escape = PcKey("Esc", KeyboardKey.KEY_ESCAPE, 1.2f)
private val tab = PcKey("Tab", KeyboardKey.KEY_TAB, 1.25f)
private val backspace = PcKey("⌫", KeyboardKey.KEY_DELETE, 1.45f)

private val documentStart = PcKey(
    label = "",
    code = KeyboardKey.KEY_HOME,
    comboMask = 1,
    icon = Icons.Rounded.FirstPage,
    description = "Ctrl+Home"
)
private val documentEnd = PcKey(
    label = "",
    code = KeyboardKey.KEY_END,
    comboMask = 1,
    icon = Icons.AutoMirrored.Rounded.LastPage,
    description = "Ctrl+End"
)
private val pageUp = PcKey("PgUp", KeyboardKey.KEY_PAGE_UP)
private val pageDown = PcKey("PgDn", KeyboardKey.KEY_PAGE_DOWN)
private const val SYMBOL_WIDTH = 0.58f

private val pcLayout = EnglishUSVirtualKeyboardLayout()
private val keyCodes = KeyboardKey.entries.takeWhile { it != KeyboardKey.KEY_SHIFT_LEFT }
    .associateBy(KeyboardKey::byte)

private fun characterKeys(
    characters: String,
    shifted: String? = null,
    width: Float = 1f
): List<PcKey> {
    require(shifted == null || shifted.length == characters.length)
    return characters.mapIndexed { index, character ->
        PcKey(
            character.toString(),
            keyCodes.getValue(pcLayout.getKeyboardKey(character.lowercaseChar())[1]),
            width = width,
            shifted = shifted?.get(index)
        )
    }
}

private val leftRows = listOf(
    listOf(escape) +
        characterKeys(96.toChar().toString() + "12345", "~!@#\$%"),
    listOf(tab) + characterKeys("QWERT"),
    listOf(PcKey("Caps ⇪", KeyboardKey.KEY_CAPS_LOCK, 1.35f)) + characterKeys("ASDFG"),
    listOf(shift) + characterKeys("ZXCV")
)

private val middleRows = listOf(
    listOf(documentStart, documentEnd),
    listOf(leftArrow, rightArrow),
    listOf(upArrow, pageUp),
    listOf(downArrow, pageDown)
)

private val rightRows = listOf(
    characterKeys("67890-=", "^&*()_+") + backspace,
    characterKeys("YUIOP") + characterKeys("[]", "{}", SYMBOL_WIDTH),
    characterKeys("HJKL") + characterKeys(";'", ":\""),
    characterKeys("BNM") + characterKeys(",./\\", "<>?|", SYMBOL_WIDTH)
)

private val functionKeys = KeyboardKey.entries
    .subList(KeyboardKey.KEY_F1.ordinal, KeyboardKey.KEY_F12.ordinal + 1)
    .map { PcKey(it.name.removePrefix("KEY_"), it) }
private val insertRow = listOf(PcKey("Insert", KeyboardKey.KEY_INSERT), PcKey("Home", KeyboardKey.KEY_HOME), pageUp)
private val deleteRow = listOf(PcKey("Delete", KeyboardKey.KEY_FORWARD_DELETE), PcKey("End", KeyboardKey.KEY_END), pageDown)
private val wideZero = characterKeys("0").single()
private val decimal = characterKeys(".").single()
private val minus = characterKeys("-").single()
private const val KEYBOARD_CONTENT_WEIGHT = 7.8f // Ctrl, Win, Alt and Space
private const val LAYER_WEIGHT = 1.8f

private data class ExtendedKeyRow(
    val navigation: List<PcKey>, val digits: List<PcKey>, val action: PcKey?, val last: PcKey
)

private val extendedRows = listOf(
    ExtendedKeyRow(insertRow, characterKeys("789"), backspace, rightCtrl),
    ExtendedKeyRow(deleteRow, characterKeys("456"), minus, rightAlt),
    ExtendedKeyRow(
        listOf(escape.copy(width = 1f), upArrow, PcKey("⇧ Tab", KeyboardKey.KEY_TAB, comboMask = rightShift.modifierMask)),
        characterKeys("123"), tab, rightShift
    ),
    ExtendedKeyRow(arrows, listOf(wideZero, decimal), null, enter)
)

@Composable
internal fun PcKeyboard(
    extended: Boolean,
    onToggleLayout: () -> Unit,
    sendReport: (ByteArray) -> Unit,
    clearKeys: Boolean,
    onStroke: (KeyboardKey?, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val send by rememberUpdatedState(sendReport)
    val record by rememberUpdatedState(onStroke)
    var sticky by remember(extended) { mutableIntStateOf(0) }
    val input = remember(extended) { PcKeyboardInput({ send(it) }, { sticky = it }, { key, mask -> record(key, mask) }) }
    DisposableEffect(input) { onDispose { input.reset() } }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { input.reset() }
    LaunchedEffect(clearKeys) { if (clearKeys) input.reset() }
    val spaceLabel = stringResource(R.string.pico_space_key)

    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (extended) {
            Column(Modifier.weight(4f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                KeyRow(Modifier.weight(1f)) {
                    functionKeys.forEach { KeyButton(it, sticky, input) }
                }
                extendedRows.dropLast(1).forEach { row ->
                    ExtendedRow(row, sticky, input, onToggleLayout, Modifier.weight(1f))
                }
            }
            ExtendedRow(extendedRows.last(), sticky, input, onToggleLayout, Modifier.weight(1f))
        } else {
            Row(Modifier.weight(4f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                keyColumn(Modifier.weight(1f).fillMaxHeight(), leftRows, sticky, input)
                Box(Modifier.weight(0.34f).fillMaxHeight().border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))) {
                    keyColumn(Modifier.fillMaxSize().padding(1.dp), middleRows, sticky, input)
                }
                keyColumn(Modifier.weight(1f).fillMaxHeight(), rightRows, sticky, input)
            }
            KeyRow(Modifier.weight(1f)) {
                Row(Modifier.weight(KEYBOARD_CONTENT_WEIGHT).fillMaxHeight(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(ctrl, meta, alt).forEach { KeyButton(it, sticky, input) }
                    KeyButton(PcKey(spaceLabel, KeyboardKey.KEY_SPACE_BAR, 3.85f), sticky, input)
                }
                LayerButton(stringResource(R.string.pico_extended_keys), onToggleLayout)
                KeyButton(enter, sticky, input)
            }
        }
    }
}

@Composable
private fun ExtendedRow(
    row: ExtendedKeyRow,
    sticky: Int,
    input: PcKeyboardInput,
    onToggleLayout: () -> Unit,
    modifier: Modifier
) {
    KeyRow(modifier) {
        Row(Modifier.weight(KEYBOARD_CONTENT_WEIGHT).fillMaxHeight(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.weight(1.12f).fillMaxHeight(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.navigation.forEach { KeyButton(it, sticky, input) }
            }
            Row(Modifier.weight(1f).fillMaxHeight(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (row.digits.size == 2) {
                    // Assign the extra gap between the merged columns to the zero key.
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        val digitWidth = (maxWidth - 8.dp) / 3
                        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            KeyButton(row.digits[0], sticky, input, fixedWidth = digitWidth * 2 + 4.dp)
                            KeyButton(row.digits[1], sticky, input, fixedWidth = digitWidth)
                        }
                    }
                } else {
                    row.digits.forEach { KeyButton(it, sticky, input) }
                }
            }
        }
        if (row.action == null) LayerButton(stringResource(R.string.pico_letter_keys), onToggleLayout)
        else KeyButton(row.action.copy(width = LAYER_WEIGHT), sticky, input)
        KeyButton(row.last.copy(width = enter.width), sticky, input)
    }
}

@Composable
private fun keyColumn(
    modifier: Modifier,
    rows: List<List<PcKey>>,
    sticky: Int,
    input: PcKeyboardInput
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        rows.forEach { row ->
            KeyRow(Modifier.weight(1f)) {
                row.forEach { KeyButton(it, sticky, input) }
            }
        }
    }
}

@Composable
private fun KeyRow(modifier: Modifier, content: @Composable RowScope.() -> Unit) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), content = content)
}

@Composable
private fun RowScope.LayerButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier.weight(LAYER_WEIGHT).fillMaxHeight().clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 12.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun RowScope.KeyButton(key: PcKey, sticky: Int, input: PcKeyboardInput, fixedWidth: Dp = Dp.Unspecified) {
    var pressed by remember(key) { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    val pending = sticky and key.modifierMask != 0
    val pendingDescription = stringResource(R.string.pico_modifier_pending)
    val description = when {
        key.label == "⇧ Tab" -> stringResource(R.string.pico_previous_field)
        else -> key.description ?: key.label
    }
    val shifted = key.shifted
    val shiftedDescription = shifted?.let { stringResource(R.string.pico_upper_character, it.toString()) }
    val widthModifier = if (fixedWidth == Dp.Unspecified) Modifier.weight(key.width) else Modifier.width(fixedWidth)
    Box(
        modifier = widthModifier.fillMaxHeight().clip(shape)
            .background(
                when {
                    pressed -> MaterialTheme.colorScheme.primary
                    pending -> MaterialTheme.colorScheme.primaryContainer
                    key.width > 1f -> MaterialTheme.colorScheme.secondaryContainer
                    else -> MaterialTheme.colorScheme.surfaceContainerHigh
                }
            )
            .then(if (pending && !pressed) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
            .semantics {
                role = Role.Button
                contentDescription = description
                if (pending) stateDescription = pendingDescription
                if (shiftedDescription != null) {
                    customActions = listOf(CustomAccessibilityAction(shiftedDescription) {
                        input.combo(shift.modifierMask, key.code)
                        true
                    })
                }
                onClick {
                    when {
                        key.modifierMask != 0 -> {
                            input.modifierDown(key.modifierMask)
                            input.modifierUp(key.modifierMask, longPress = key.code != meta.code)
                        }
                        key.comboMask != 0 -> input.combo(key.comboMask, key.code)
                        else -> input.tap(key.code)
                    }
                    true
                }
            }
            .pointerInput(key, input) {
                val stepPx = 14.dp.toPx()
                val swipeThreshold = 16.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    pressed = true
                    try {
                        when {
                            key.modifierMask != 0 -> {
                                input.modifierDown(key.modifierMask)
                                var released = false
                                try {
                                    val up = waitForUpOrCancellation()
                                    if (up != null) {
                                        released = true
                                        input.modifierUp(key.modifierMask, key.code != meta.code || up.uptimeMillis - down.uptimeMillis >= 450)
                                    }
                                } finally {
                                    if (!released) input.modifierUp(key.modifierMask, false, cancelled = true)
                                }
                            }
                            key.code == KeyboardKey.KEY_SPACE_BAR -> {
                                var distance = 0f
                                var moved = false
                                try {
                                    while (true) {
                                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                        if (change.isConsumed) break
                                        if (!change.pressed) {
                                            if (!moved && change.position.isInside(size)) input.tap(key.code)
                                            break
                                        }
                                        distance += change.position.x - change.previousPosition.x
                                        while (abs(distance) >= stepPx) {
                                            val right = distance > 0
                                            input.cursorStep(if (right) KeyboardKey.KEY_RIGHT_ARROW else KeyboardKey.KEY_LEFT_ARROW)
                                            distance += if (right) -stepPx else stepPx
                                            moved = true
                                        }
                                        change.consume()
                                    }
                                } finally {
                                    if (moved) input.finishCursor()
                                }
                            }
                            shifted != null -> {
                                while (true) {
                                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                    if (change.isConsumed) break
                                    if (!change.pressed) {
                                        val offset = change.position - down.position
                                        if (-offset.y >= swipeThreshold && -offset.y > abs(offset.x) * 1.25f) {
                                            input.combo(shift.modifierMask, key.code)
                                        } else if (change.position.isInside(size)) {
                                            input.tap(key.code)
                                        }
                                        change.consume()
                                        break
                                    }
                                    change.consume()
                                }
                            }
                            key.code in repeatingKeys -> {
                                val up = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                    waitForUpOrCancellation() ?: down
                                }
                                if (up == null) {
                                    input.keyDown(key.code)
                                    try {
                                        waitForUpOrCancellation()
                                    } finally {
                                        input.keyUp(key.code)
                                    }
                                } else if (up !== down && up.position.isInside(size)) {
                                    input.tap(key.code)
                                }
                            }
                            else -> {
                                val up = waitForUpOrCancellation()
                                if (up != null && up.position.isInside(size)) {
                                    if (key.comboMask != 0) input.combo(key.comboMask, key.code) else input.tap(key.code)
                                }
                            }
                        }
                    } finally {
                        pressed = false
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        val keyColor = if (pressed) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
        if (key.icon != null) {
            Icon(key.icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = keyColor)
        } else {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                if (key.shifted != null) {
                    val shiftSelected = sticky and shiftMask != 0
                    Text(
                        key.shifted.toString(),
                        color = if (shiftSelected || pressed) keyColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        maxLines = 1
                    )
                }
                Text(
                    key.label,
                    color = keyColor,
                    fontSize = (if (key.label.length > 3) 11 else 14).sp,
                    textAlign = TextAlign.Center,
                    maxLines = 2
                )
            }
        }
    }
}

private val repeatingKeys = setOf(
    backspace.code, KeyboardKey.KEY_FORWARD_DELETE, upArrow.code, downArrow.code,
    leftArrow.code, rightArrow.code, pageUp.code, pageDown.code
)

private fun Offset.isInside(size: IntSize): Boolean =
    x >= 0f && x < size.width && y >= 0f && y < size.height
