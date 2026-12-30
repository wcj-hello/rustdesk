package com.carriez.flutter_hbb

import android.view.InputDevice
import android.view.MotionEvent
import junit.framework.TestCase

class RemoteMouseWheelTest : TestCase() {
    private var wheel = RemoteMouseWheel(12, 128f)
    private val ticks = mutableListOf<Int>()
    private val touches = mutableListOf<Int>()
    private val mouseEvents = mutableListOf<Pair<String, List<Double>?>>()

    private fun input(
        action: Int, time: Long, y: Float, mouse: Boolean = false, buttons: Int = 0,
        x: Float = 100f, fingers: Int = 1
    ): Boolean {
        val pointer = MotionEvent.PointerProperties().apply {
            id = 0
            toolType = if (mouse) MotionEvent.TOOL_TYPE_MOUSE else MotionEvent.TOOL_TYPE_FINGER
        }
        val coords = MotionEvent.PointerCoords().apply { this.x = x; this.y = y }
        val event = MotionEvent.obtain(
            0, time, action, fingers,
            Array(fingers) { id -> MotionEvent.PointerProperties(pointer).apply { this.id = id } },
            Array(fingers) { coords }, 0, buttons, 1f, 1f,
            1, 0, if (mouse) InputDevice.SOURCE_MOUSE else InputDevice.SOURCE_TOUCHSCREEN, 0
        )
        try {
            if (wheel.rightButton.handle(event) { method, args -> mouseEvents.add(method to args) }) return true
            if (action == MotionEvent.ACTION_BUTTON_PRESS || action == MotionEvent.ACTION_BUTTON_RELEASE) {
                return false
            }
            if (action == MotionEvent.ACTION_HOVER_MOVE || action == MotionEvent.ACTION_SCROLL) {
                wheel.observeMouse(event)
                return false
            }
            return wheel.handleTouch(event, { touches.add(it.actionMasked); false }) {
                ticks.add(it)
            }
        } finally {
            event.recycle()
        }
    }

    fun testShortRightClickFromButtonEventsAlone() {
        input(MotionEvent.ACTION_BUTTON_PRESS, 0, 200f, true, MotionEvent.BUTTON_SECONDARY)
        input(MotionEvent.ACTION_BUTTON_RELEASE, 12, 200f, true)
        assertEquals(listOf("rightDown" to listOf(100.0, 200.0), "rightUp" to null), mouseEvents)
    }

    fun testSecondaryButtonReportedAsTouchDoesNotRequireLongPress() {
        assertTrue(input(MotionEvent.ACTION_DOWN, 0, 200f, buttons = MotionEvent.BUTTON_SECONDARY))
        assertTrue(input(MotionEvent.ACTION_UP, 18, 200f))
        assertEquals(listOf("rightDown" to listOf(100.0, 200.0), "rightUp" to null), mouseEvents)
        assertTrue(touches.isEmpty())
    }

    fun testRightDragReleasesOnceBeforeDelayedUp() {
        input(MotionEvent.ACTION_DOWN, 0, 200f, true, 2)
        input(MotionEvent.ACTION_BUTTON_PRESS, 1, 200f, true, 2)
        input(MotionEvent.ACTION_MOVE, 9, 240f, true, 2)
        input(MotionEvent.ACTION_BUTTON_RELEASE, 20, 240f, true)
        val expected = listOf("rightDown" to listOf(100.0, 200.0),
            "rightMove" to listOf(100.0, 240.0), "rightUp" to null)
        assertEquals(expected, mouseEvents)
        input(MotionEvent.ACTION_UP, 5020, 240f, true)
        assertEquals(expected, mouseEvents)
    }

    fun testShortClickWithStaleButtonStateDoesNotWaitForTouchUp() {
        assertTrue(input(MotionEvent.ACTION_DOWN, 0, 200f, true, 2))
        assertTrue(input(MotionEvent.ACTION_BUTTON_PRESS, 1, 200f, true, 2))
        assertTrue(input(MotionEvent.ACTION_BUTTON_RELEASE, 15, 200f, true, 2))
        assertEquals(listOf("rightDown", "rightUp"), mouseEvents.map { it.first })
        assertTrue(input(MotionEvent.ACTION_UP, 16, 200f, true))
        assertEquals(2, mouseEvents.size)
    }

    fun testUnpressedHoverEndsRightClickWithoutAnUpEvent() {
        assertTrue(input(MotionEvent.ACTION_DOWN, 0, 200f, true, 2))
        assertFalse(input(MotionEvent.ACTION_HOVER_MOVE, 20, 200f, true))
        assertTrue(input(MotionEvent.ACTION_DOWN, 25, 200f, true, 2))
        assertTrue(input(MotionEvent.ACTION_UP, 40, 200f, true))
        assertEquals(listOf("rightDown", "rightUp", "rightDown", "rightUp"),
            mouseEvents.map { it.first })
    }

    fun testInjectedSwipeWithUnknownToolAndOffsetDoesNotDrag() {
        input(MotionEvent.ACTION_HOVER_MOVE, 500, 200f, mouse = true)
        for ((action, y) in listOf(MotionEvent.ACTION_DOWN to 380f,
                MotionEvent.ACTION_MOVE to 316f, MotionEvent.ACTION_UP to 252f)) {
            val event = MotionEvent.obtain(100, 110, action, 100f, y, 0)
            event.source = InputDevice.SOURCE_TOUCHSCREEN
            try {
                assertTrue(wheel.handleTouch(event, { touches.add(it.actionMasked); false }) {
                    ticks.add(it)
                })
            } finally {
                event.recycle()
            }
        }
        assertEquals(listOf(-1), ticks)
        assertTrue(touches.isEmpty())
    }

    fun testSlowTurnAndFastReverseDoNotDrag() {
        input(MotionEvent.ACTION_HOVER_MOVE, 0, 200f, mouse = true)
        assertTrue(input(MotionEvent.ACTION_DOWN, 10, 200f))
        assertTrue(input(MotionEvent.ACTION_MOVE, 20, 264f))
        assertTrue(input(MotionEvent.ACTION_MOVE, 30, 328f))
        assertTrue(input(MotionEvent.ACTION_UP, 40, 328f))
        assertEquals(listOf(1), ticks)
        input(MotionEvent.ACTION_HOVER_MOVE, 900, 200f, mouse = true)
        assertTrue(input(MotionEvent.ACTION_DOWN, 901, 200f))
        for (y in listOf(136f, 136f, 72f, 8f)) {
            assertTrue(input(MotionEvent.ACTION_MOVE, 902, y))
        }
        assertTrue(input(MotionEvent.ACTION_CANCEL, 903, 8f))
        assertEquals(listOf(1, -1, -1), ticks)
        assertTrue(touches.isEmpty())
    }

    fun testOrdinaryTouchMouseDragAndNativeScrollPassThrough() {
        input(MotionEvent.ACTION_HOVER_MOVE, 0, 200f, mouse = true)
        assertFalse(input(MotionEvent.ACTION_DOWN, 5, 200f, mouse = true, buttons = 1))
        assertFalse(input(MotionEvent.ACTION_MOVE, 6, 264f, mouse = true, buttons = 1))
        assertFalse(input(MotionEvent.ACTION_UP, 7, 264f, mouse = true))
        input(MotionEvent.ACTION_HOVER_MOVE, 20, 200f, mouse = true)
        assertFalse(input(MotionEvent.ACTION_DOWN, 25, 400f))
        input(MotionEvent.ACTION_HOVER_MOVE, 50, 200f, mouse = true)
        assertFalse(input(MotionEvent.ACTION_DOWN, 200, 200f))
        input(MotionEvent.ACTION_HOVER_MOVE, 300, 200f, mouse = true)
        input(MotionEvent.ACTION_SCROLL, 301, 200f, mouse = true)
        assertFalse(input(MotionEvent.ACTION_DOWN, 302, 200f))
        assertTrue(ticks.isEmpty())
    }

    fun testShortScrollAndBatchedMovementUseDeviceScale() {
        for (notch in listOf(48f, 96f, 192f)) {
            wheel = RemoteMouseWheel(8, notch)
            input(MotionEvent.ACTION_HOVER_MOVE, 0, 200f, mouse = true)
            input(MotionEvent.ACTION_DOWN, 5, 200f)
            input(MotionEvent.ACTION_MOVE, 10, 212f)
            assertEquals(listOf(1), ticks)
            input(MotionEvent.ACTION_MOVE, 20, 200f + 3 * notch)
            input(MotionEvent.ACTION_UP, 25, 200f + 3 * notch)
            assertEquals(listOf(1, 2), ticks)
            assertTrue(touches.isEmpty())
            ticks.clear()
        }
    }

    fun testTouchAtCursorKeepsTapsHorizontalDragsAndTwoFingers() {
        for (action in listOf(MotionEvent.ACTION_UP, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_POINTER_DOWN)) {
            input(MotionEvent.ACTION_HOVER_MOVE, 0, 200f, mouse = true)
            input(MotionEvent.ACTION_DOWN, 5, 200f)
            input(action, 10, 200f, x = if (action == MotionEvent.ACTION_MOVE) 160f else 100f,
                fingers = if (action == MotionEvent.ACTION_POINTER_DOWN) 2 else 1)
            assertEquals(listOf(MotionEvent.ACTION_DOWN, action), touches)
            assertTrue(ticks.isEmpty())
            touches.clear()
        }
    }
}
