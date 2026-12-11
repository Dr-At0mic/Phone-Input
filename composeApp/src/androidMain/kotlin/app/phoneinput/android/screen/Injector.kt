package app.phoneinput.android.screen

import android.os.Build
import android.os.SystemClock
import android.view.InputDevice
import android.view.InputEvent
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.MotionEvent
import app.phoneinput.protocol.ControlMsg
import app.phoneinput.protocol.PhoneButton
import app.phoneinput.protocol.ScreenWire
import java.lang.reflect.Method

/**
 * Applies the computer's mouse and keyboard to the phone through the hidden
 * InputManager(Global).injectInputEvent, which the shell user may call. Runs inside [ScreenServer].
 *
 * A left mouse button is a finger: press, drag, release. The wheel scrolls where the pointer is.
 */
internal class Injector {
    private val manager: Any
    private val inject: Method

    init {
        val cls = if (Build.VERSION.SDK_INT >= 34) {
            Class.forName("android.hardware.input.InputManagerGlobal")
        } else {
            Class.forName("android.hardware.input.InputManager")
        }
        manager = cls.getDeclaredMethod("getInstance").invoke(null)!!
        inject = cls.getMethod("injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType)
    }

    private val charMap: KeyCharacterMap = KeyCharacterMap.load(KeyCharacterMap.VIRTUAL_KEYBOARD)
    private var touchDownAt = 0L
    private val pointerProps = arrayOf(MotionEvent.PointerProperties().apply { id = 0; toolType = MotionEvent.TOOL_TYPE_FINGER })
    private val pointerCoords = arrayOf(MotionEvent.PointerCoords().apply { pressure = 1f; size = 1f })
    private val mouseProps = arrayOf(MotionEvent.PointerProperties().apply { id = 0; toolType = MotionEvent.TOOL_TYPE_MOUSE })
    private var userRotation = 0

    private fun inject(event: InputEvent): Boolean = inject.invoke(manager, event, INJECT_ASYNC) as Boolean

    fun apply(msg: ControlMsg, screen: ScreenServer.Screen?) {
        when (msg) {
            is ControlMsg.Touch -> touch(msg, screen ?: return)
            is ControlMsg.Scroll -> scroll(msg, screen ?: return)
            is ControlMsg.Key -> key(msg.down, msg.keyCode, msg.metaState)
            is ControlMsg.Text -> text(msg.text)
            is ControlMsg.Button -> button(msg.button, screen)
            else -> Unit
        }
    }

    /** Maps a point of the video picture to the screen; null if the picture has another size (stale click). */
    private fun toScreen(x: Int, y: Int, w: Int, h: Int, s: ScreenServer.Screen): Pair<Float, Float>? {
        if (w != s.videoWidth || h != s.videoHeight) return null
        return x.toFloat() * s.width / w to y.toFloat() * s.height / h
    }

    private fun touch(m: ControlMsg.Touch, s: ScreenServer.Screen) {
        val (x, y) = toScreen(m.x, m.y, m.width, m.height, s) ?: return
        val now = SystemClock.uptimeMillis()
        val action = when (m.action) {
            ScreenWire.TOUCH_DOWN -> {
                touchDownAt = now
                MotionEvent.ACTION_DOWN
            }
            ScreenWire.TOUCH_UP -> MotionEvent.ACTION_UP
            ScreenWire.TOUCH_CANCEL -> MotionEvent.ACTION_CANCEL
            else -> MotionEvent.ACTION_MOVE
        }
        if (touchDownAt == 0L) return
        pointerCoords[0].x = x
        pointerCoords[0].y = y
        val ev = MotionEvent.obtain(touchDownAt, now, action, 1, pointerProps, pointerCoords, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0)
        inject(ev)
        ev.recycle()
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) touchDownAt = 0L
    }

    private fun scroll(m: ControlMsg.Scroll, s: ScreenServer.Screen) {
        val (x, y) = toScreen(m.x, m.y, m.width, m.height, s) ?: return
        val now = SystemClock.uptimeMillis()
        val coords = arrayOf(MotionEvent.PointerCoords().apply {
            this.x = x
            this.y = y
            setAxisValue(MotionEvent.AXIS_HSCROLL, m.h)
            setAxisValue(MotionEvent.AXIS_VSCROLL, m.v)
        })
        val ev = MotionEvent.obtain(now, now, MotionEvent.ACTION_SCROLL, 1, mouseProps, coords, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_MOUSE, 0)
        inject(ev)
        ev.recycle()
    }

    private fun key(down: Boolean, code: Int, meta: Int) {
        val now = SystemClock.uptimeMillis()
        val ev = KeyEvent(now, now, if (down) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP, code, 0, meta, KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, InputDevice.SOURCE_KEYBOARD)
        inject(ev)
    }

    private fun press(code: Int) {
        key(true, code, 0)
        key(false, code, 0)
    }

    /**
     * Types text with the virtual keyboard's key map. Characters it can't produce (most non-Latin
     * scripts and emoji) are skipped.
     */
    private fun text(t: String) {
        for (ch in t) {
            val events = charMap.getEvents(charArrayOf(ch)) ?: continue
            for (e in events) inject(e)
        }
    }

    private fun button(b: PhoneButton, screen: ScreenServer.Screen?) {
        when (b) {
            PhoneButton.Back -> press(KeyEvent.KEYCODE_BACK)
            PhoneButton.Home -> press(KeyEvent.KEYCODE_HOME)
            PhoneButton.Recents -> press(KeyEvent.KEYCODE_APP_SWITCH)
            PhoneButton.VolumeUp -> press(KeyEvent.KEYCODE_VOLUME_UP)
            PhoneButton.VolumeDown -> press(KeyEvent.KEYCODE_VOLUME_DOWN)
            PhoneButton.Power -> press(KeyEvent.KEYCODE_POWER)
            PhoneButton.Screenshot -> press(KeyEvent.KEYCODE_SYSRQ)
            PhoneButton.Notifications -> shell("cmd", "statusbar", "expand-notifications")
            PhoneButton.Rotate -> {
                // Locks the screen in the next orientation (as the phone's own rotate button does).
                userRotation = ((screen?.rotation ?: userRotation) + 1) % 4
                shell("cmd", "window", "user-rotation", "lock", userRotation.toString())
            }
        }
    }

    private fun shell(vararg cmd: String) {
        runCatching { ProcessBuilder(*cmd).redirectErrorStream(true).start().waitFor() }
    }

    private companion object {
        /** InputManager.INJECT_INPUT_EVENT_MODE_ASYNC */
        const val INJECT_ASYNC = 0
    }
}
