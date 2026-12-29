package com.carriez.flutter_hbb

import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import kotlin.math.abs

// Some Android devices replace a wheel turn with a hover and a touchscreen
// swipe. Native ACTION_SCROLL events already go through Flutter.
internal class RemoteMouseWheel(private val slop: Int, notch: Float) {
    val rightButton = RemoteRightButton()
    private val notchSize = notch.coerceAtLeast(slop + 1f)
    private var hoverTime: Long? = null
    private var anchorX = 0f
    private var anchorY = 0f
    private var hoverArrival = 0L
    private var down: MotionEvent? = null
    private var steps = 0
    var sawMouse = false
        private set
    var nativeScrolls = 0
        private set
    var touchStarts = 0
        private set
    var candidates = 0
        private set

    fun reset() {
        down?.recycle()
        down = null
        hoverTime = null
        steps = 0
    }

    fun observeMouse(event: MotionEvent) {
        if (event.actionMasked == MotionEvent.ACTION_SCROLL) {
            nativeScrolls++
            hoverTime = null
            return
        }
        if (down != null || !event.isFromSource(InputDevice.SOURCE_MOUSE) ||
            event.actionMasked == MotionEvent.ACTION_HOVER_EXIT) return
        sawMouse = true
        hoverTime = null
        if (event.buttonState == 0 && (event.actionMasked == MotionEvent.ACTION_HOVER_MOVE ||
                event.actionMasked == MotionEvent.ACTION_HOVER_ENTER ||
                event.actionMasked == MotionEvent.ACTION_MOVE)) {
            hoverTime = event.eventTime
            hoverArrival = SystemClock.uptimeMillis()
            anchorX = event.x
            anchorY = event.y
        }
    }

    fun handleTouch(
        event: MotionEvent,
        passTouch: (MotionEvent) -> Boolean,
        sendScroll: (Int) -> Unit
    ): Boolean {
        if (!event.isFromSource(InputDevice.SOURCE_TOUCHSCREEN)) {
            if (event.isFromSource(InputDevice.SOURCE_MOUSE)) observeMouse(event)
            else hoverTime = null
            return passTouch(event)
        }
        val action = event.actionMasked
        if (action == MotionEvent.ACTION_DOWN) {
            touchStarts++
            val hover = hoverTime
            reset()
            if (hover == null || event.pointerCount != 1 || event.buttonState != 0) {
                return passTouch(event)
            }
            // Injected swipes can start away from the cursor and use their own timestamps.
            val tool = event.getToolType(0)
            val injected = tool == MotionEvent.TOOL_TYPE_UNKNOWN ||
                tool == MotionEvent.TOOL_TYPE_MOUSE ||
                (tool == MotionEvent.TOOL_TYPE_FINGER && event.deviceId <= 0)
            val atCursor = tool == MotionEvent.TOOL_TYPE_FINGER &&
                event.eventTime - hover in 0L..40L &&
                abs(event.x - anchorX) <= slop && abs(event.y - anchorY) <= slop
            if (!atCursor && !(injected && SystemClock.uptimeMillis() - hoverArrival <= 40L)) {
                return passTouch(event)
            }
            candidates++
            down = MotionEvent.obtainNoHistory(event)
            return true
        }
        val start = down ?: return passTouch(event)
        val up = action == MotionEvent.ACTION_UP
        val dy = event.y - start.y
        val vertical = (action == MotionEvent.ACTION_MOVE || up) &&
            event.pointerCount == 1 && abs(dy) > slop
        if (steps == 0 && action != MotionEvent.ACTION_CANCEL) {
            // Replay the original down before a tap, horizontal drag or second finger.
            if ((!vertical && action != MotionEvent.ACTION_MOVE) ||
                event.pointerCount != 1 || abs(event.x - start.x) > slop) {
                passTouch(start)
                reset()
                return passTouch(event)
            }
        }
        if (vertical) {
            val count = (abs(dy) / notchSize + 0.5f).toInt().coerceAtLeast(1)
            val target = if (dy < 0) -count else count
            val delta = (target - steps).coerceIn(-10, 10)
            if (delta != 0) sendScroll(delta)
            steps = target
        }
        if (action == MotionEvent.ACTION_CANCEL || up) {
            val wasScrolling = steps != 0
            reset()
            if (wasScrolling) {
                hoverTime = event.eventTime
                hoverArrival = SystemClock.uptimeMillis()
            }
        }
        return true
    }
}
