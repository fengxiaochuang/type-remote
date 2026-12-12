package com.atharok.btremote.ui.views.mouse

import android.view.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.atharok.btremote.presentation.viewmodel.GyroscopeSensorViewModel
import org.koin.androidx.compose.koinViewModel

private const val OFFSET = 10

@Composable
fun MouseGyroscope(
    mouseSpeed: Float,
    onMousePositionChange: (Float, Float) -> Unit,
    gyroscopeSensorViewModel: GyroscopeSensorViewModel = koinViewModel()
) {
    val remoteView = LocalView.current
    DisposableEffect(Unit) {
        gyroscopeSensorViewModel.startListening()
        onDispose {
            gyroscopeSensorViewModel.stopListening()
        }
    }

    val positions: Triple<Float, Float, Float> = gyroscopeSensorViewModel.positions.collectAsStateWithLifecycle().value

    LaunchedEffect(positions, remoteView, mouseSpeed) {
        val rotation = remoteView.display?.rotation ?: return@LaunchedEffect
        val (x, y, z) = positions
        val (dx, dy) = calculateMouseDirection(x, y, z, rotation, mouseSpeed)
        if (dx != 0f || dy != 0f) onMousePositionChange(dx, dy)
    }
}

internal fun calculateMouseDirection(
    x: Float, y: Float, z: Float,
    rotation: Int,
    speed: Float
): Pair<Float, Float> {
    val factor: Float = OFFSET * speed * -1
    return when (rotation) {
        Surface.ROTATION_0 -> z * factor to x * factor
        Surface.ROTATION_180 -> z * factor to x * factor * -1
        Surface.ROTATION_270 -> z * factor to y * factor
        Surface.ROTATION_90 -> z * factor to y * factor * -1
        else -> 0f to 0f
    }
}
