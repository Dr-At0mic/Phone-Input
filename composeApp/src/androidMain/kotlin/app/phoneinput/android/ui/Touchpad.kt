package app.phoneinput.android.ui

import app.phoneinput.ui.components.dotGrid
import androidx.compose.ui.graphics.Color
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.InputDevice
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.phoneinput.android.AppSettings
import app.phoneinput.android.stream.InputChannel
import app.phoneinput.protocol.InputAction
import app.phoneinput.protocol.MouseButton
import app.phoneinput.ui.theme.PmColors
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min

/**
 * Asks Android to deliver touches the moment they happen instead of batching them to the next
 * frame (up to one frame, 8–16 ms, saved on every movement). API 30+.
 */
@Composable
fun UnbufferedTouches() {
    val view = LocalView.current
    DisposableEffect(view) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            view.requestUnbufferedDispatch(InputDevice.SOURCE_TOUCHSCREEN)
        }
        onDispose {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) view.requestUnbufferedDispatch(0)
        }
    }
}

fun View.tick(enabled: Boolean) {
    if (enabled) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
}

/**
 * A laptop-style touchpad. One finger moves the pointer (with acceleration), a tap clicks, a
 * double tap that keeps moving drags, two fingers scroll, a two-finger tap right-clicks, and a
 * three-finger swipe switches apps (sideways), shows the task view (up) or the desktop (down).
 *
 * Each movement goes to [InputChannel] straight from the touch event, without waiting for the
 * next frame.
 */
@Composable
fun TouchpadSurface(
    settings: AppSettings,
    modifier: Modifier = Modifier,
    hint: String? = "Move · tap to click · two fingers to scroll",
    dragLock: Boolean = false,
) {
    val speed by settings.pointerSpeed.state.collectAsState()
    val scrollSpeed by settings.scrollSpeed.state.collectAsState()
    val natural by settings.naturalScroll.state.collectAsState()
    val tapToClick by settings.tapToClick.state.collectAsState()
    val haptics by settings.clickHaptics.state.collectAsState()
    val view = LocalView.current
    val density = LocalDensity.current.density
    val cfg = rememberUpdatedState(TouchpadConfig(speed, scrollSpeed, natural, tapToClick, haptics, dragLock))
    UnbufferedTouches()

    Box(
        modifier
            .clip(RoundedCornerShape(28.dp))
            .background(Color(0xFF0B0E13))
            .dotGrid(22.dp, PmColors.Surface3)
            .border(1.dp, PmColors.BorderStrong, RoundedCornerShape(28.dp))
            .semantics { contentDescription = "Touchpad" }
            .pointerInput(Unit) {
                val slop = 8f * density
                var lastTapUpMs = 0L
                var lastTapPos = Offset.Zero
                awaitPointerEventScope {
                    while (true) {
                        // --- one gesture: first finger down … last finger up ---
                        var event = awaitPointerEvent(PointerEventPass.Initial)
                        val first = event.changes.firstOrNull { it.pressed && !it.previousPressed } ?: continue
                        val c = cfg.value
                        val startMs = first.uptimeMillis
                        val startPos = first.position
                        var maxFingers = 1
                        var travel = 0f
                        var velocity = 0f
                        var swipe = Offset.Zero
                        var swiped = false
                        val tapDrag = c.tapToClick && startMs - lastTapUpMs < DOUBLE_TAP_MS &&
                            (startPos - lastTapPos).getDistance() < 40f * density
                        var dragging = false
                        var scrolled = 0f
                        while (true) {
                            event.changes.forEach { it.consume() }
                            val down = event.changes.filter { it.pressed }
                            if (down.isEmpty()) break
                            maxFingers = maxOf(maxFingers, down.size)
                            val moving = down.filter { it.previousPressed }
                            if (moving.isNotEmpty()) {
                                var dx = 0f
                                var dy = 0f
                                moving.forEach {
                                    dx += it.position.x - it.previousPosition.x
                                    dy += it.position.y - it.previousPosition.y
                                }
                                dx /= moving.size * density
                                dy /= moving.size * density
                                travel += hypot(dx, dy) * density
                                when {
                                    down.size == 1 && maxFingers == 1 -> {
                                        if (tapDrag && !dragging && travel > slop) {
                                            dragging = true
                                            InputChannel.button(MouseButton.LEFT, true)
                                            view.feel(Feel.Double, c.haptics)
                                        }
                                        val dt = (moving[0].uptimeMillis - moving[0].previousUptimeMillis).coerceAtLeast(1)
                                        val v = hypot(dx, dy) / dt
                                        velocity = velocity * 0.6f + v * 0.4f
                                        val gain = c.speed * (1.2f + 1.3f * min(velocity, 2f))
                                        InputChannel.move(dx * gain, dy * gain)
                                    }
                                    down.size == 2 -> {
                                        val k = 4f * c.scrollSpeed
                                        val sign = if (c.natural) 1f else -1f
                                        InputChannel.scroll(-dx * k * sign, dy * k * sign)
                                        // A light tick every wheel-notch of finger travel.
                                        scrolled += hypot(dx, dy)
                                        if (scrolled >= SCROLL_TICK_DP) {
                                            scrolled %= SCROLL_TICK_DP
                                            view.feel(Feel.Scroll, c.haptics)
                                        }
                                    }
                                    down.size >= 3 && !swiped -> {
                                        swipe += Offset(dx, dy)
                                        val t = 60f
                                        val action = when {
                                            swipe.x > t -> InputAction.SwitchApp
                                            swipe.x < -t -> InputAction.SwitchAppBack
                                            swipe.y < -t -> InputAction.TaskView
                                            swipe.y > t -> InputAction.ShowDesktop
                                            else -> null
                                        }
                                        if (action != null) {
                                            swiped = true
                                            InputChannel.action(action)
                                            view.tick(c.haptics)
                                        }
                                    }
                                }
                            }
                            event = awaitPointerEvent(PointerEventPass.Initial)
                        }
                        // --- gesture ended ---
                        val upMs = event.changes.maxOfOrNull { it.uptimeMillis } ?: startMs
                        val quick = upMs - startMs < TAP_MS && travel < slop
                        when {
                            dragging -> {
                                InputChannel.button(MouseButton.LEFT, false)
                                lastTapUpMs = 0L
                            }
                            quick && c.tapToClick && maxFingers == 1 && !c.dragLock -> {
                                InputChannel.button(MouseButton.LEFT, true)
                                InputChannel.button(MouseButton.LEFT, false)
                                view.tick(c.haptics)
                                lastTapUpMs = if (tapDrag) 0L else upMs
                                lastTapPos = startPos
                            }
                            quick && c.tapToClick && maxFingers == 2 -> {
                                InputChannel.button(MouseButton.RIGHT, true)
                                InputChannel.button(MouseButton.RIGHT, false)
                                view.tick(c.haptics)
                            }
                            quick && maxFingers == 3 && !swiped -> {
                                InputChannel.button(MouseButton.MIDDLE, true)
                                InputChannel.button(MouseButton.MIDDLE, false)
                                view.tick(c.haptics)
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (hint != null) {
            Text(hint, color = PmColors.TextMuted.copy(alpha = 0.7f), fontSize = 13.sp, textAlign = TextAlign.Center)
        }
    }
}

private data class TouchpadConfig(
    val speed: Float,
    val scrollSpeed: Float,
    val natural: Boolean,
    val tapToClick: Boolean,
    val haptics: Boolean,
    val dragLock: Boolean,
)

private const val TAP_MS = 220L
private const val DOUBLE_TAP_MS = 300L

/** Vertical strip: one finger scrolls like a mouse wheel. */
@Composable
fun ScrollStrip(settings: AppSettings, modifier: Modifier = Modifier) {
    val scrollSpeed by settings.scrollSpeed.state.collectAsState()
    val natural by settings.naturalScroll.state.collectAsState()
    val haptics by settings.clickHaptics.state.collectAsState()
    val view = LocalView.current
    val density = LocalDensity.current.density
    val cfg = rememberUpdatedState(scrollSpeed to natural)
    val feelOn = rememberUpdatedState(haptics)
    Box(
        modifier
            .clip(RoundedCornerShape(22.dp))
            .background(PmColors.Surface)
            .border(1.dp, PmColors.BorderStrong, RoundedCornerShape(22.dp))
            .semantics { contentDescription = "Scroll strip" }
            .pointerInput(Unit) {
                var scrolled = 0f
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent(PointerEventPass.Initial)
                        e.changes.forEach { ch ->
                            if (ch.pressed && !ch.previousPressed) scrolled = 0f
                            if (ch.pressed && ch.previousPressed) {
                                val dy = (ch.position.y - ch.previousPosition.y) / density
                                val (s, nat) = cfg.value
                                if (abs(dy) > 0f) {
                                    InputChannel.scroll(0f, dy * 4f * s * if (nat) 1f else -1f)
                                    // Feels like the notches of a mouse wheel.
                                    scrolled += abs(dy)
                                    if (scrolled >= SCROLL_TICK_DP) {
                                        scrolled %= SCROLL_TICK_DP
                                        view.feel(Feel.Scroll, feelOn.value)
                                    }
                                }
                            }
                            ch.consume()
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text("⋮", color = PmColors.TextFaint, fontSize = 20.sp)
    }
}
