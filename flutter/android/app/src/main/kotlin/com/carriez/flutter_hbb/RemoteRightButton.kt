package com.carriez.flutter_hbb

import android.os.Build
import android.view.InputDevice
import android.view.MotionEvent

// Some mice report both touch and generic button events for the same click.
// Send each edge directly, without passing a second synthetic click to Flutter.
internal class RemoteRightButton {
    private var pressedDevice: Int? = null
    private var releasedDevice: Int? = null

    fun release(send: (String, List<Double>?) -> Unit) {
        releasedDevice = pressedDevice ?: return
        pressedDevice = null
        send("rightUp", null)
    }

    fun handle(event: MotionEvent, send: (String, List<Double>?) -> Unit): Boolean {
        if (event.pointerCount != 1) return false
        val action = event.actionMasked
        val device = event.deviceId
        val secondary = MotionEvent.BUTTON_SECONDARY
        val generic = action == MotionEvent.ACTION_BUTTON_PRESS ||
            action == MotionEvent.ACTION_BUTTON_RELEASE
        val button = if (generic && Build.VERSION.SDK_INT >= 23) event.actionButton else 0
        if (button != 0 && button != secondary) return false
        val mouse = event.getToolType(0) == MotionEvent.TOOL_TYPE_MOUSE ||
            event.isFromSource(InputDevice.SOURCE_MOUSE)
        if (!mouse && !(event.isFromSource(InputDevice.SOURCE_TOUCHSCREEN) &&
                (event.buttonState == secondary || button == secondary || pressedDevice == device))) return false
        val output = when (action) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_BUTTON_PRESS -> {
                releasedDevice = null
                if (event.buttonState != secondary &&
                    !(button == secondary && event.buttonState == 0)) return false
                if (pressedDevice == device) return true
                pressedDevice = device
                "rightDown"
            }
            MotionEvent.ACTION_MOVE, MotionEvent.ACTION_HOVER_MOVE, MotionEvent.ACTION_HOVER_ENTER -> {
                if (pressedDevice != device) return false
                // A return to unpressed hover can be the only release signal.
                if (mouse && event.buttonState == 0) {
                    release(send)
                    return action == MotionEvent.ACTION_MOVE
                }
                "rightMove"
            }
            MotionEvent.ACTION_BUTTON_RELEASE, MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (pressedDevice != device) {
                    if (releasedDevice != device) return false
                    releasedDevice = null
                    return true
                }
                release(send)
                return true
            }
            else -> return false
        }
        send(output, listOf(event.x.toDouble(), event.y.toDouble()))
        return true
    }
}
