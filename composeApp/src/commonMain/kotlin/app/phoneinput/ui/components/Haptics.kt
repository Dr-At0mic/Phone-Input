package app.phoneinput.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.hapticfeedback.HapticFeedbackType

/**
 * Where shared controls (switches, segmented controls) send their vibration, or null for none.
 * The phone app provides one when Settings → "Vibrate on actions" is on; the computer app doesn't.
 */
val LocalPmHaptics = staticCompositionLocalOf<((HapticFeedbackType) -> Unit)?> { null }

/** Returns a function that plays [HapticFeedbackType] feedback through [LocalPmHaptics], if any. */
@Composable
fun rememberPmHaptic(): (HapticFeedbackType) -> Unit {
    val sink = LocalPmHaptics.current
    return { type -> sink?.invoke(type) }
}
