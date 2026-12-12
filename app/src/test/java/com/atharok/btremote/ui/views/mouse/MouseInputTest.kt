package com.atharok.btremote.ui.views.mouse

import android.view.Surface
import com.atharok.btremote.domain.entities.remoteInput.MouseAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MouseInputTest {
    @Test fun stationarySingleFingerUsesHoldDurationAtRelease() {
        assertEquals(MouseAction.MOUSE_CLICK_LEFT, mousePadClick(1, 449, moved = false))
        assertEquals(MouseAction.MOUSE_CLICK_RIGHT, mousePadClick(1, 450, moved = false))
    }

    @Test fun movingOrScrollingNeverBecomesAClick() {
        assertNull(mousePadClick(1, 500, moved = true))
        assertNull(mousePadClick(2, 100, moved = true))
        assertEquals(MouseAction.MOUSE_CLICK_RIGHT, mousePadClick(2, 100, moved = false))
    }

    @Test fun landscapeUsesTheYAxisAndChangesItsSignWithScreenRotation() {
        assertEquals(-30f to 20f, calculateMouseDirection(9f, 2f, 3f, Surface.ROTATION_90, 1f))
        assertEquals(-30f to -20f, calculateMouseDirection(9f, 2f, 3f, Surface.ROTATION_270, 1f))
    }
}
