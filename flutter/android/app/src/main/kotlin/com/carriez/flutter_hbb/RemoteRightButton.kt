package com.carriez.flutter_hbb

import android.os.Build
import android.view.InputDevice
import android.view.MotionEvent

// Flutter ignores generic button events. Some mice also report the same click
// as DOWN/UP, so forward the first edge of each kind only.
internal class RemoteRightButton {
    private var pressedDevice: Int? = null
    private var releasedDevice: Int? = null
    var presses = 0
        private set
    var releases = 0
        private set

    fun handle(event: MotionEvent, dispatch: (MotionEvent) -> Unit): Boolean {
        if (event.pointerCount != 1) return false
        val action = event.actionMasked
        val device = event.deviceId
        val secondary = MotionEvent.BUTTON_SECONDARY
        val mouse = event.getToolType(0) == MotionEvent.TOOL_TYPE_MOUSE
        if (!mouse && !event.isFromSource(InputDevice.SOURCE_MOUSE) &&
            !(event.isFromSource(InputDevice.SOURCE_TOUCHSCREEN) &&
                (event.buttonState == secondary || pressedDevice == device))) return false
        val generic = action == MotionEvent.ACTION_BUTTON_PRESS ||
            action == MotionEvent.ACTION_BUTTON_RELEASE
        val button = if (generic && Build.VERSION.SDK_INT >= 23) event.actionButton else 0
        if (button != 0 && button != secondary) return false
        val output = when (action) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_BUTTON_PRESS -> {
                releasedDevice = null
                if (event.buttonState != secondary &&
                    !(button == secondary && event.buttonState == 0)) return false
                if (pressedDevice == device) return true
                pressedDevice = device
                presses++
                MotionEvent.ACTION_DOWN
            }
            MotionEvent.ACTION_MOVE -> {
                if (mouse || pressedDevice != device || event.buttonState != secondary) return false
                MotionEvent.ACTION_MOVE
            }
            MotionEvent.ACTION_BUTTON_RELEASE, MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (pressedDevice != device) {
                    if (releasedDevice != device) return false
                    releasedDevice = null
                    return true
                }
                if (generic && button == 0 && event.buttonState and secondary != 0) return false
                pressedDevice = null
                releasedDevice = device
                releases++
                MotionEvent.ACTION_UP
            }
            else -> return false
        }
        val buttons = if (output == MotionEvent.ACTION_UP) 0 else secondary
        if (action == output && mouse && event.buttonState == buttons) return false
        val pointer = MotionEvent.PointerProperties().apply {
            event.getPointerProperties(0, this)
            toolType = MotionEvent.TOOL_TYPE_MOUSE
        }
        val coords = MotionEvent.PointerCoords().apply { event.getPointerCoords(0, this) }
        val normalized = MotionEvent.obtain(
            event.downTime, event.eventTime, output, 1, arrayOf(pointer), arrayOf(coords),
            event.metaState, buttons,
            event.xPrecision, event.yPrecision, device, event.edgeFlags, InputDevice.SOURCE_MOUSE, event.flags
        )
        try {
            dispatch(normalized)
        } finally {
            normalized.recycle()
        }
        return true
    }
}
