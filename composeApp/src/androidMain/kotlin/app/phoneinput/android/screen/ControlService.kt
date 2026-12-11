package app.phoneinput.android.screen

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.content.Context
import android.graphics.Path
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import app.phoneinput.protocol.ControlMsg
import app.phoneinput.protocol.PhoneButton
import app.phoneinput.protocol.ScreenWire

/**
 * Basic mode: the computer's mouse and keyboard on this phone without USB debugging. Android lets
 * an Accessibility service perform gestures and global actions; this one does only that, and only
 * for messages from a screen-sharing session the user started ([BasicSource]).
 *
 * Touches can't be streamed live this way: a press-drag-release becomes one gesture when the
 * button is released (taps, long presses, swipes and scrolls all work; drag-and-drop is coarse).
 */
class ControlService : AccessibilityService() {
    override fun onServiceConnected() {
        instance = this
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    // --- Touch, from picture coordinates ---------------------------------------------------

    private var path: Path? = null
    private var downAt = 0L
    private var lastX = 0f
    private var lastY = 0f

    fun apply(msg: ControlMsg, screenW: Int, screenH: Int) {
        when (msg) {
            is ControlMsg.Touch -> {
                if (msg.width <= 0 || msg.height <= 0) return
                val x = msg.x.toFloat() * screenW / msg.width
                val y = msg.y.toFloat() * screenH / msg.height
                when (msg.action) {
                    ScreenWire.TOUCH_DOWN -> {
                        path = Path().apply { moveTo(x, y) }
                        downAt = SystemClock.uptimeMillis()
                    }
                    ScreenWire.TOUCH_MOVE -> path?.lineTo(x, y)
                    ScreenWire.TOUCH_UP -> {
                        val p = path ?: return
                        if (x != lastX || y != lastY) p.lineTo(x, y)
                        path = null
                        val ms = (SystemClock.uptimeMillis() - downAt).coerceIn(1, 10_000)
                        dispatch(p, ms)
                    }
                    ScreenWire.TOUCH_CANCEL -> path = null
                }
                lastX = x
                lastY = y
            }
            is ControlMsg.Scroll -> {
                if (msg.width <= 0 || msg.height <= 0) return
                val x = msg.x.toFloat() * screenW / msg.width
                val y = msg.y.toFloat() * screenH / msg.height
                // One wheel notch ≈ a short swipe; up-scroll (v > 0) swipes down.
                val dy = (msg.v * screenH / 8f).coerceIn(-screenH / 2f, screenH / 2f)
                val dx = (msg.h * screenW / 8f).coerceIn(-screenW / 2f, screenW / 2f)
                val p = Path().apply {
                    moveTo(x, y)
                    lineTo((x + dx).coerceIn(1f, screenW - 1f), (y + dy).coerceIn(1f, screenH - 1f))
                }
                dispatch(p, 150)
            }
            is ControlMsg.Button -> button(msg.button)
            is ControlMsg.Text -> type(msg.text)
            is ControlMsg.Key -> if (msg.down) key(msg.keyCode)
            else -> Unit
        }
    }

    private fun dispatch(p: Path, ms: Long) {
        runCatching {
            dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, ms)).build(), null, null)
        }
    }

    private fun button(b: PhoneButton) {
        when (b) {
            PhoneButton.Back -> performGlobalAction(GLOBAL_ACTION_BACK)
            PhoneButton.Home -> performGlobalAction(GLOBAL_ACTION_HOME)
            PhoneButton.Recents -> performGlobalAction(GLOBAL_ACTION_RECENTS)
            PhoneButton.Notifications -> performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
            PhoneButton.Power -> if (Build.VERSION.SDK_INT >= 28) performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
            PhoneButton.Screenshot -> if (Build.VERSION.SDK_INT >= 28) performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
            PhoneButton.VolumeUp, PhoneButton.VolumeDown -> {
                val am = getSystemService(AudioManager::class.java)
                am.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    if (b == PhoneButton.VolumeUp) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
                    AudioManager.FLAG_SHOW_UI,
                )
            }
            PhoneButton.Rotate -> Unit // needs system rights
        }
    }

    private fun focused(): AccessibilityNodeInfo? = rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)

    /** Types into the focused text field (appends at the end; the field's own cursor isn't known). */
    private fun type(text: String) {
        val node = focused() ?: return
        val current = if (node.isShowingHintText) "" else node.text?.toString().orEmpty()
        setText(node, current + text)
    }

    private fun key(androidKeyCode: Int) {
        val node = focused()
        when (androidKeyCode) {
            67 -> node?.let { n -> // Backspace
                val t = if (n.isShowingHintText) "" else n.text?.toString().orEmpty()
                if (t.isNotEmpty()) setText(n, t.dropLast(1))
            }
            66 -> if (Build.VERSION.SDK_INT >= 30 && node != null) { // Enter
                node.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
            }
            111 -> performGlobalAction(GLOBAL_ACTION_BACK) // Escape
        }
    }

    private fun setText(node: AccessibilityNodeInfo, value: String) {
        val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value) }
        node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    companion object {
        @Volatile var instance: ControlService? = null
            private set

        /** The service is on in Accessibility settings (it may not be bound yet). */
        fun enabled(context: Context): Boolean {
            val me = ComponentName(context, ControlService::class.java).flattenToString()
            val list = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            return list.split(':').any { it.equals(me, ignoreCase = true) }
        }

        /** This build has the service (the Google Play build doesn't). */
        fun available(context: Context): Boolean = runCatching {
            context.packageManager.getServiceInfo(ComponentName(context, ControlService::class.java), 0)
            true
        }.getOrDefault(false)
    }
}
