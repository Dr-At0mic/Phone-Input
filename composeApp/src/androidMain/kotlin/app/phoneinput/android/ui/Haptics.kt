package app.phoneinput.android.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import app.phoneinput.android.stream.LinkState
import app.phoneinput.android.stream.StreamUiState
import app.phoneinput.ui.components.LocalPmHaptics

/**
 * The vibrations PhoneInput uses. All go through [View.performHapticFeedback], so they follow the
 * phone's own "touch feedback" setting too, and fall back to older effects on older Android.
 */
enum class Feel {
    /** One scroll step, like a mouse-wheel notch. Very light. */
    Scroll,

    /** Mute: firm. */
    Firm,

    /** Unmute, drag lock off: light. */
    Light,

    /** Drag starts or drag lock turns on: two quick ticks. */
    Double,

    /** Connected. */
    Confirm,

    /** Connection lost. */
    Reject,

    /** A slider reached its end. */
    Edge,
}

fun View.feel(feel: Feel, enabled: Boolean = true) {
    if (!enabled) return
    val api = Build.VERSION.SDK_INT
    when (feel) {
        Feel.Scroll -> performHapticFeedback(
            if (api >= 34) HapticFeedbackConstants.SEGMENT_FREQUENT_TICK else HapticFeedbackConstants.CLOCK_TICK,
        )
        Feel.Firm -> performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        Feel.Light -> performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        Feel.Double -> {
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            postDelayed({ performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }, 90)
        }
        Feel.Confirm -> performHapticFeedback(if (api >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.LONG_PRESS)
        Feel.Reject -> performHapticFeedback(if (api >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS)
        Feel.Edge -> performHapticFeedback(
            if (api >= 34) HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE else HapticFeedbackConstants.CONTEXT_CLICK,
        )
    }
}

/** Wraps a slider's onValueChange so it bumps once when the thumb reaches either end. */
@Composable
fun withEdgeFeel(value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit): (Float) -> Unit {
    val view = LocalView.current
    val on = LocalPmHaptics.current
    fun atEnd(v: Float) = v <= range.start || v >= range.endInclusive
    return { v ->
        if (atEnd(v) && !atEnd(value)) view.feel(Feel.Edge, on)
        onChange(v)
    }
}

/** Finger travel (dp) per scroll tick: about one mouse-wheel notch. */
const val SCROLL_TICK_DP = 18f

/**
 * Vibrates when the session state changes: mute / unmute (from any screen or the notification),
 * connected, and connection lost.
 */
@Composable
fun StreamFeel(stream: StreamUiState, enabled: Boolean) {
    val view = LocalView.current
    var lastMuted by remember { mutableStateOf<Boolean?>(null) }
    var lastLink by remember { mutableStateOf<LinkState?>(null) }
    LaunchedEffect(stream.muted) {
        val before = lastMuted
        lastMuted = stream.muted
        if (before != null && before != stream.muted && stream.link == LinkState.Live) {
            view.feel(if (stream.muted) Feel.Firm else Feel.Light, enabled)
        }
    }
    LaunchedEffect(stream.link) {
        val before = lastLink
        lastLink = stream.link
        if (before == null || before == stream.link) return@LaunchedEffect
        when {
            stream.link == LinkState.Live && before != LinkState.Standby -> view.feel(Feel.Confirm, enabled)
            before == LinkState.Live && stream.link == LinkState.Reconnecting -> view.feel(Feel.Reject, enabled)
        }
    }
}
