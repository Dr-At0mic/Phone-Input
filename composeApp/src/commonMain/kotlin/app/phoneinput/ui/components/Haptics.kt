package app.phoneinput.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

/**
 * Whether shared controls (switches, segmented controls) vibrate. Off unless the app provides it:
 * the phone app ties it to Settings → "Vibrate on actions"; the computer app has no vibration.
 */
val LocalPmHaptics = staticCompositionLocalOf { false }

/** Returns a function that plays [HapticFeedbackType] feedback when [LocalPmHaptics] is on. */
@Composable
fun rememberPmHaptic(): (HapticFeedbackType) -> Unit {
    val feedback = LocalHapticFeedback.current
    val on = LocalPmHaptics.current
    return remember(feedback, on) { { type -> if (on) feedback.performHapticFeedback(type) } }
}
