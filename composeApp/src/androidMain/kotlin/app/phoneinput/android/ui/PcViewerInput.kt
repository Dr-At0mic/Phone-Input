package app.phoneinput.android.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.positionChange
import app.phoneinput.android.AppSettings
import app.phoneinput.android.screen.PcScreenClient
import app.phoneinput.protocol.ControlMsg
import app.phoneinput.protocol.MouseButton
import app.phoneinput.protocol.ScreenWire
import app.phoneinput.screen.Viewport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal enum class ViewerMode { Touch, Touchpad }

/**
 * The fingers on the computer's screen: which part is visible ([view]), where the pointer is, and
 * the gestures. Positions sent to the computer are always picture pixels, so taps, drags and
 * scrolling land on what is under the finger at any zoom.
 */
internal class ViewerInput(
    private val client: PcScreenClient,
    private val settings: AppSettings,
    private val scope: CoroutineScope,
    private val density: Float,
) {
    var view by mutableStateOf(Viewport())
        private set
    var mode by mutableStateOf(ViewerMode.Touch)

    /** Touchpad pointer, in picture pixels. */
    var cursor by mutableStateOf(Offset.Zero)
        private set

    /** Where the floating wheel scrolls in touch mode: the last tap (picture pixels). */
    private var lastTouch by mutableStateOf<Offset?>(null)
    var rightNext by mutableStateOf(false)

    /** The next drag marks an area to zoom into; [selection] is that area so far (box pixels). */
    var selecting by mutableStateOf(false)
    var selection by mutableStateOf<Rect?>(null)
        private set

    private val vw get() = view.videoW.toInt()
    private val vh get() = view.videoH.toInt()

    fun resize(boxW: Float, boxH: Float, videoW: Int, videoH: Int) {
        val first = view.videoW <= 1f
        view = view.resized(boxW, boxH, videoW.toFloat(), videoH.toFloat())
        cursor = if (first) Offset(videoW / 2f, videoH / 2f) else onPicture(cursor)
    }

    private fun onPicture(p: Offset) = Offset(p.x.coerceIn(0f, max(0f, vw - 1f)), p.y.coerceIn(0f, max(0f, vh - 1f)))

    fun zoomBy(factor: Float) {
        val at = if (mode == ViewerMode.Touchpad) cursor else lastTouch?.takeIf(::visible)
        view = if (at == null) view.zoomBy(factor) else view.zoomBy(factor, view.toBoxX(at.x), view.toBoxY(at.y))
    }

    fun resetZoom() {
        view = view.reset()
    }

    fun centerOn(x: Float, y: Float) {
        view = view.centeredOn(x, y)
    }

    private fun visible(p: Offset): Boolean = view.toBoxX(p.x) in 0f..view.boxW && view.toBoxY(p.y) in 0f..view.boxH

    /** The spot the floating wheel scrolls: the pointer, the last tap, or the middle of what's visible. */
    fun wheelTarget(): Offset =
        if (mode == ViewerMode.Touchpad) cursor else lastTouch?.takeIf(::visible) ?: Offset(view.centerX, view.centerY)

    // --- Scrolling -------------------------------------------------------------------------------

    private var pendH = 0f
    private var pendV = 0f
    private var ease = 1f
    private var at = Offset.Zero
    private var pump: Job? = null
    private var glide: Job? = null

    /**
     * Scrolls at [p] by wheel notches (v > 0 up, h > 0 right). Sent once per frame; [smooth] spreads
     * a step over a few frames, so it glides instead of jumping.
     */
    fun scroll(p: Offset, h: Float, v: Float, smooth: Boolean) {
        pendH += h
        pendV += v
        at = p
        ease = if (smooth) 0.3f else 1f
        if (pump?.isActive == true) return
        pump = scope.launch {
            while (pendH != 0f || pendV != 0f) {
                withFrameNanos { }
                val last = max(abs(pendH), abs(pendV)) < 0.02f
                val sh = if (last) pendH else pendH * ease
                val sv = if (last) pendV else pendV * ease
                pendH -= sh
                pendV -= sv
                client.send(ControlMsg.Scroll(at.x.roundToInt(), at.y.roundToInt(), vw, vh, sh, sv))
            }
        }
    }

    /** Finger travel (box pixels) to wheel notches: the content about keeps up with the fingers at any zoom. */
    private fun notches(px: Float): Float = px / (NOTCH_PX * max(view.scale, 0.2f)) * settings.scrollSpeed.value

    // --- Gestures --------------------------------------------------------------------------------

    private fun toVideo(p: Offset) = Offset(view.toVideoX(p.x), view.toVideoY(p.y))

    private fun touch(action: Int, p: Offset) =
        client.send(ControlMsg.Touch(action, p.x.roundToInt(), p.y.roundToInt(), vw, vh))

    private fun click(p: Offset, button: Int) {
        client.send(ControlMsg.Click(p.x.roundToInt(), p.y.roundToInt(), vw, vh, button))
        if (settings.clickHaptics.value) Buzzer.play(if (button == MouseButton.RIGHT) Feel.Double else Feel.Tick)
    }

    private var lastTapMs = 0L
    private var lastTapBox = Offset.Zero

    /** Beside the picture nothing is clicked; a little tolerance helps at the very edge. */
    private fun onScreen(p: Offset): Boolean {
        val margin = 20f * density
        return p.x >= view.toBoxX(0f) - margin && p.x <= view.toBoxX(view.videoW) + margin &&
            p.y >= view.toBoxY(0f) - margin && p.y <= view.toBoxY(view.videoH) + margin
    }

    /** [control]: the computer lets this phone use its mouse; otherwise fingers only move the view. */
    suspend fun gestures(input: PointerInputScope, control: () -> Boolean) = with(input) {
        val slop = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown()
            down.consume()
            // A touch while it's still gliding only stops it.
            val stopped = glide?.isActive == true
            glide?.cancel()
            val startBox = down.position
            val pad = mode == ViewerMode.Touchpad
            val area = selecting
            val live = control()
            val nearLast = down.uptimeMillis - lastTapMs < DOUBLE_TAP_MS && (pad || (startBox - lastTapBox).getDistance() < 28f * density)
            val inside = pad || onScreen(startBox)
            // The second tap of a double click lands exactly where the first did.
            val start = if (pad) cursor else if (nearLast) lastTouch ?: toVideo(startBox) else toVideo(startBox)
            var travel = 0f
            var dragging = false
            var held = false
            var fingers = 1
            var last = startBox

            // Two fingers: undecided until they clearly scroll or pinch.
            var two = Two.None
            var twoSpan = 0f
            var twoStart = Offset.Zero
            var twoLast = Offset.Zero
            var spanLast = 0f
            var axis = Axis.Free
            var scrollAt = Offset.Zero
            var vel = Offset.Zero
            var velMs = down.uptimeMillis

            while (true) {
                val canHold = live && !pad && !area && inside && !stopped && !dragging && !held && fingers == 1 && travel <= slop
                val e = if (canHold) {
                    val left = HOLD_MS - (finger(currentEvent.changes, down).uptimeMillis - down.uptimeMillis)
                    withTimeoutOrNull(left.coerceAtLeast(1)) { awaitPointerEvent() }
                } else {
                    awaitPointerEvent()
                }
                if (e == null) {
                    // Held still: right click now, not when the finger lifts.
                    held = true
                    lastTouch = start
                    rightNext = false
                    click(start, MouseButton.RIGHT)
                    continue
                }
                val pressed = e.changes.filter { it.pressed }
                if (pressed.isEmpty()) {
                    val up = finger(e.changes, down)
                    e.changes.forEach { it.consume() }
                    when {
                        area -> {
                            val r = selection
                            selection = null
                            selecting = false
                            view = if (r == null || max(r.width, r.height) < 24f * density) {
                                view.zoomBy(3f, startBox.x, startBox.y)
                            } else {
                                view.zoomTo(r.left, r.top, r.right, r.bottom)
                            }
                        }
                        dragging -> touch(ScreenWire.TOUCH_UP, if (pad) cursor else toVideo(up.position))
                        two == Two.Scroll -> if (up.uptimeMillis - velMs < 60 && vel.getDistance() > 0.25f) {
                            glide = scope.launch {
                                fling(vel.x, vel.y) { dx, dy -> scroll(scrollAt, -notches(dx * density), notches(dy * density), smooth = false) }.join()
                            }
                        }
                        live && inside && !held && !stopped && travel <= slop && two == Two.None && (pad || fingers == 1) && up.uptimeMillis - down.uptimeMillis < HOLD_MS -> {
                            val button = if (rightNext || fingers == 2) MouseButton.RIGHT else MouseButton.LEFT
                            rightNext = false
                            lastTouch = start
                            click(start, button)
                            lastTapMs = up.uptimeMillis
                            lastTapBox = startBox
                        }
                    }
                    break
                }
                if (pressed.size >= 2 && !area) {
                    val c = pressed.fold(Offset.Zero) { a, p -> a + p.position } / pressed.size.toFloat()
                    val span = (pressed[0].position - pressed[1].position).getDistance()
                    e.changes.forEach { it.consume() }
                    if (fingers != pressed.size) {
                        // A finger was added or lifted: measure from here.
                        if (fingers == 1) scrollAt = if (pad) cursor else toVideo(c)
                        twoStart = c
                        twoSpan = span
                        twoLast = c
                        spanLast = span
                        fingers = max(fingers, pressed.size)
                        if (dragging) {
                            touch(ScreenWire.TOUCH_UP, if (pad) cursor else toVideo(last))
                            dragging = false
                        }
                        continue
                    }
                    if (two == Two.None) {
                        val spread = abs(span - twoSpan)
                        val move = c - twoStart
                        val far = move.getDistance()
                        if (pressed.size >= 3 && far > slop) {
                            two = Two.Zoom
                        } else if (pressed.size == 2 && spread > slop * 1.5f && spread > far) {
                            two = Two.Zoom
                        } else if (far > slop) {
                            two = if (live) Two.Scroll else Two.Zoom
                            // The floating wheel carries on where the fingers scrolled.
                            if (two == Two.Scroll && !pad) lastTouch = scrollAt
                            axis = when {
                                abs(move.y) > abs(move.x) * 1.7f -> Axis.Vertical
                                abs(move.x) > abs(move.y) * 1.7f -> Axis.Horizontal
                                else -> Axis.Free
                            }
                        }
                        twoLast = c
                        spanLast = span
                        continue
                    }
                    var d = c - twoLast
                    twoLast = c
                    if (two == Two.Zoom) {
                        val f = if (pressed.size == 2 && spanLast > 0f) span / spanLast else 1f
                        view = view.panBy(d.x, d.y).zoomBy(f, c.x, c.y)
                    } else {
                        if (axis == Axis.Vertical) d = Offset(0f, d.y)
                        if (axis == Axis.Horizontal) d = Offset(d.x, 0f)
                        if (pad && !settings.naturalScroll.value) d = -d
                        // Fingers drag the content, as on the phone itself: down shows what's above.
                        if (d != Offset.Zero) {
                            scroll(scrollAt, -notches(d.x), notches(d.y), smooth = false)
                            val now = pressed[0].uptimeMillis
                            val dt = (now - velMs).coerceIn(1, 50).toFloat()
                            velMs = now
                            vel = vel * 0.6f + d / density / dt * 0.4f
                        }
                    }
                    spanLast = span
                    continue
                }
                // One finger left after a two-finger gesture: wait until it lifts too.
                if (fingers >= 2) {
                    e.changes.forEach { it.consume() }
                    continue
                }
                val c = finger(e.changes, down)
                val delta = c.positionChange()
                e.changes.forEach { it.consume() }
                travel = max(travel, (c.position - startBox).getDistance())
                when {
                    area -> selection = Rect(
                        min(startBox.x, c.position.x), min(startBox.y, c.position.y),
                        max(startBox.x, c.position.x), max(startBox.y, c.position.y),
                    )
                    held || !inside -> Unit
                    !live -> if (travel > slop) view = view.panBy(delta.x, delta.y)
                    pad -> if (delta != Offset.Zero && travel > slop / 3) {
                        // Tap, then touch again and move: drag.
                        if (!dragging && nearLast && travel > slop) {
                            dragging = true
                            touch(ScreenWire.TOUCH_DOWN, cursor)
                            if (settings.clickHaptics.value) Buzzer.play(Feel.Double)
                        }
                        // A slow finger moves the pointer finely, a fast one further.
                        val dt = (c.uptimeMillis - c.previousUptimeMillis).coerceAtLeast(1)
                        val gain = (0.7f + delta.getDistance() / density / dt).coerceAtMost(2.4f) * settings.pointerSpeed.value / 1.4f
                        cursor = onPicture(cursor + delta * (gain / view.scale))
                        if (view.zoomed) view = view.following(cursor.x, cursor.y)
                        touch(if (dragging) ScreenWire.TOUCH_MOVE else ScreenWire.TOUCH_HOVER, cursor)
                    }
                    else -> {
                        if (!dragging && travel > slop) {
                            dragging = true
                            touch(ScreenWire.TOUCH_DOWN, start)
                        }
                        if (dragging && delta != Offset.Zero) touch(ScreenWire.TOUCH_MOVE, toVideo(c.position))
                    }
                }
                last = c.position
            }
        }
    }

    private fun finger(changes: List<PointerInputChange>, down: PointerInputChange) = changes.firstOrNull { it.id == down.id } ?: changes.first()

    private enum class Two { None, Scroll, Zoom }
    private enum class Axis { Free, Vertical, Horizontal }

    private companion object {
        const val HOLD_MS = 450L
        const val DOUBLE_TAP_MS = 350L

        /** Pixels most programs scroll per wheel notch, on a 1080p picture. */
        const val NOTCH_PX = 100f
    }
}
