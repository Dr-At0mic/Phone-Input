package app.phoneinput.android.ui

import android.os.Build
import android.view.InputDevice
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.round
import kotlin.math.max
import kotlin.math.pow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.draw.shadow
import kotlin.math.sin
import kotlin.math.sqrt
import app.phoneinput.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Asks Android to deliver touches the moment they happen instead of batching them to the next
 * frame (up to one frame, 8–16 ms, saved on every movement). API 30+.
 */
@Composable
fun UnbufferedTouches() {
    val view = LocalView.current
    DisposableEffect(view) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            view.requestUnbufferedDispatch(InputDevice.SOURCE_CLASS_POINTER) // touchscreens are pointer-class sources
        }
        onDispose {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) view.requestUnbufferedDispatch(InputDevice.SOURCE_CLASS_NONE)
        }
    }
}

/** A click or key press. */
fun View.tick(enabled: Boolean) = feel(Feel.Tick, enabled)

/**
 * Keeps scrolling after the fingers lift, slowing down like a flicked wheel. [v] is in dp/ms;
 * [emit] gets each frame's travel in dp. Ends when slow, or when the caller cancels it (a new touch).
 */
internal fun CoroutineScope.fling(vx: Float, vy: Float, emit: (Float, Float) -> Unit): Job = launch {
    var x = vx
    var y = vy
    var last = 0L
    while (hypot(x, y) > 0.03f) {
        withFrameNanos { now ->
            if (last != 0L) {
                val dt = ((now - last) / 1e6f).coerceAtMost(32f)
                emit(x * dt, y * dt)
                val k = exp(-dt / 325f)
                x *= k
                y *= k
            }
            last = now
        }
    }
}

/** Fingers on the touchpad (px) and how strongly the dot field is pulled towards them. */
private class Gravity {
    var touches by mutableStateOf(emptyList<Offset>())
    val pull = Animatable(0f)
}

/**
 * The dot field: each dot is drawn towards nearby fingers and lights up from grey to iris as it
 * gets closer, with a soft glow under each finger. On release the dots spring back with a little
 * overshoot.
 */
private fun DrawScope.gravityField(g: Gravity, spacing: Float) {
    val pull = g.pull.value
    val touches = g.touches
    val sigma = 78.dp.toPx()
    val reach = 2 * sigma * sigma
    val maxShift = 20.dp.toPx()
    val baseR = 1.dp.toPx()
    if (abs(pull) > 0.01f) {
        touches.forEach { t ->
            drawCircle(
                Brush.radialGradient(
                    listOf(PmColors.Iris.copy(alpha = 0.20f * pull.coerceIn(0f, 1f)), Color.Transparent),
                    center = t,
                    radius = sigma * 1.6f,
                ),
                radius = sigma * 1.6f,
                center = t,
            )
        }
    }
    var y = spacing / 2
    while (y < size.height) {
        var x = spacing / 2
        while (x < size.width) {
            var dx = 0f
            var dy = 0f
            var heat = 0f
            if (pull != 0f) {
                touches.forEach { t ->
                    val ox = t.x - x
                    val oy = t.y - y
                    val d2 = ox * ox + oy * oy
                    val f = exp(-d2 / reach)
                    if (f > 0.01f) {
                        val d = sqrt(d2).coerceAtLeast(1f)
                        val shift = min(d * 0.55f, maxShift) * f * pull
                        dx += ox / d * shift
                        dy += oy / d * shift
                        heat = maxOf(heat, f)
                    }
                }
            }
            val h = (heat * pull).coerceIn(0f, 1f)
            val color = if (h < 0.5f) lerp(PmColors.Surface3, PmColors.Iris, h * 2f) else lerp(PmColors.Iris, PmColors.IrisSoft, (h - 0.5f) * 2f)
            drawCircle(color, baseR * (1f + 1.4f * h), Offset(x + dx, y + dy))
            x += spacing
        }
        y += spacing
    }
}

/**
 * A laptop-style touchpad. One finger moves the pointer (with acceleration), a tap clicks, a
 * double tap that keeps moving drags, two fingers scroll (and keep gliding after a flick), a
 * two-finger tap right-clicks, and a three-finger swipe switches apps (sideways), shows the task
 * view (up) or the desktop (down).
 *
 * Each movement goes to [InputChannel] straight from the touch event, without waiting for the
 * next frame.
 */
@Composable
fun TouchpadSurface(
    settings: AppSettings,
    modifier: Modifier = Modifier,
    hint: String? = null,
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
    val scope = rememberCoroutineScope()
    val gravity = remember { Gravity() }
    UnbufferedTouches()

    val touchpadDescription = stringResource(Res.string.input_touchpad)
    Box(
        modifier
            .clip(RoundedCornerShape(28.dp))
            .background(Color(0xFF0B0E13))
            .drawBehind { gravityField(gravity, 22.dp.toPx()) }
            .border(1.dp, PmColors.BorderStrong, RoundedCornerShape(28.dp))
            .semantics { contentDescription = touchpadDescription }
            .pointerInput(Unit) {
                val slop = 8f * density
                var lastTapUpMs = 0L
                var lastTapPos = Offset.Zero
                var flingJob: Job? = null
                var scrolled = 0f
                fun scroll(dx: Float, dy: Float, c: TouchpadConfig) {
                    val k = 4f * c.scrollSpeed
                    val sign = if (c.natural) 1f else -1f
                    InputChannel.scroll(-dx * k * sign, dy * k * sign)
                    // A light tick every wheel-notch of travel.
                    scrolled += hypot(dx, dy)
                    if (scrolled >= SCROLL_TICK_DP) {
                        scrolled %= SCROLL_TICK_DP
                        view.feel(Feel.Scroll, c.haptics)
                    }
                }
                awaitPointerEventScope {
                    while (true) {
                        // --- one gesture: first finger down … last finger up ---
                        var event = awaitPointerEvent(PointerEventPass.Initial)
                        val first = event.changes.firstOrNull { it.pressed && !it.previousPressed } ?: continue
                        flingJob?.cancel()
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
                        var svx = 0f
                        var svy = 0f
                        var lastScrollMs = 0L
                        scrolled = 0f
                        scope.launch { gravity.pull.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 320f)) }
                        while (true) {
                            event.changes.forEach { it.consume() }
                            val down = event.changes.filter { it.pressed }
                            if (down.isEmpty()) break
                            gravity.touches = down.map { it.position }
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
                                        scroll(dx, dy, c)
                                        val now = moving[0].uptimeMillis
                                        val dt = (now - moving[0].previousUptimeMillis).coerceAtLeast(1).toFloat()
                                        svx = svx * 0.5f + dx / dt * 0.5f
                                        svy = svy * 0.5f + dy / dt * 0.5f
                                        lastScrollMs = now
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
                        scope.launch { gravity.pull.animateTo(0f, spring(dampingRatio = 0.32f, stiffness = Spring.StiffnessLow)) }
                        val upMs = event.changes.maxOfOrNull { it.uptimeMillis } ?: startMs
                        val quick = upMs - startMs < TAP_MS && travel < slop
                        if (maxFingers == 2 && !quick && upMs - lastScrollMs < 60 && hypot(svx, svy) > 0.25f) {
                            flingJob = scope.fling(svx, svy) { dx, dy -> scroll(dx, dy, cfg.value) }
                        }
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
            // The hint steps aside while fingers are down, so it doesn't sit on top of the lit dots.
            Text(
                hint, color = PmColors.TextMuted.copy(alpha = 0.7f), fontSize = 13.sp, textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer { alpha = 1f - gravity.pull.value.coerceIn(0f, 1f) },
            )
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

/** Finger travel (dp) per notch of the scroll wheel; each notch sends one fixed scroll step. */
private const val NOTCH_DP = 14f

/** Scrolling that one notch of the wheel stands for at normal speed (see [ScrollStrip]). */
internal const val WHEEL_NOTCH_DP = NOTCH_DP * 4f

/**
 * The scroll wheel's state. [travel] is where the finger has turned it (dp); the wheel moves in
 * notches like a real mouse wheel: it resists near each notch, then snaps through to the next,
 * and settles into the nearest notch when let go.
 */
private class Wheel {
    var travel by mutableFloatStateOf(0f)
    val glow = Animatable(0f)
    val press = Animatable(0f)

    fun notch(t: Float = travel): Int = floor(t / NOTCH_DP + 1e-4f).toInt()

    /** Where the knurls are drawn: a detent curve that is flat at each notch and steep between. */
    fun shown(): Float {
        val p = travel / NOTCH_DP
        val n = floor(p + 1e-4f)
        val r = p - n
        val twoPi = 2f * PI.toFloat()
        return (n + r - sin(twoPi * r) / twoPi) * NOTCH_DP
    }
}

// --- 3D CNC scroll wheel -----------------------------------------------------------------------

/** Teeth round the wheel; one tooth passes per notch. */
private const val TEETH = 24
private val TOOTH_ARC = (2.0 * PI / TEETH).toFloat()
private const val FOV = 4.6f

private class Vec(val x: Float, val y: Float, val z: Float)

private fun unit(x: Float, y: Float, z: Float): Vec {
    val l = sqrt(x * x + y * y + z * z).takeIf { it > 0f } ?: 1f
    return Vec(x / l, y / l, z / l)
}

private val KEY_LIGHT = unit(-0.52f, 0.78f, 0.65f)
private val RIM_LIGHT = unit(0.85f, 0.35f, -0.25f)
private val FILL_LIGHT = unit(0.1f, -0.4f, 0.85f)
private val KEY_HALF = unit(KEY_LIGHT.x, KEY_LIGHT.y, KEY_LIGHT.z + 1f)
private val RIM_HALF = unit(RIM_LIGHT.x, RIM_LIGHT.y, RIM_LIGHT.z + 1f)

private fun dot(a: Vec, b: Vec) = a.x * b.x + a.y * b.y + a.z * b.z

/**
 * Brushed metal under a studio key light, a rim light and a fill, with a softbox reflection band
 * and two specular highlights. [roughness] is the specular exponent; [ao] darkens faces turning
 * away; [tint] mixes in iris for the "being turned" glow.
 */
private fun shadeMetal(n: Vec, base: Float, roughness: Float, ao: Float, rim: Boolean, tint: Float): Color {
    val ndl1 = max(0f, dot(n, KEY_LIGHT))
    val ndl2 = max(0f, dot(n, RIM_LIGHT))
    val ndl3 = max(0f, dot(n, FILL_LIGHT))
    val spec1 = max(0f, dot(n, KEY_HALF)).pow(roughness)
    val spec2 = max(0f, dot(n, RIM_HALF)).pow(roughness * 0.7f)
    val env = max(0f, n.y * 0.65f + n.z * 0.75f - abs(n.x) * 0.25f).pow(3) * 0.38f
    val lum = (base * (0.22f + ndl1 * 0.72f + ndl3 * 0.20f) + env + spec1 * (if (rim) 0.6f else 0.75f) + ndl2 * 0.22f + spec2 * 0.35f) * ao
    val r = (lum * 248f).coerceIn(12f, 255f) / 255f
    val g = (lum * 252f).coerceIn(14f, 255f) / 255f
    val b = (lum * 260f).coerceIn(18f, 255f) / 255f
    val c = Color(r, g, b)
    return if (tint > 0.01f) lerp(c, PmColors.IrisSoft.copy(alpha = 1f), 0.10f * tint * ndl2.coerceAtLeast(0.4f)) else c
}

/** One face of the wheel: projected corners, depth for painter's sort, and its colours. */
private class Face(
    val xs: FloatArray, val ys: FloatArray, val depth: Float, val rim: Boolean,
    val color: Color, val hi: Color, val edge: Color, val dark: Color,
)

/** Tooth profile across one tooth: valley, rise, flat land (a hair proud), fall, valley. */
private val PROFILE_F = floatArrayOf(0f, 0.14f, 0.24f, 0.50f, 0.76f, 0.86f, 1f)
private val PROFILE_R = floatArrayOf(0.905f, 0.905f, 1f, 1.004f, 1f, 0.905f, 0.905f)
private val PROFILE_BASE = floatArrayOf(0.20f, 0.46f, 0.60f, 0.60f, 0.46f, 0.20f) // valley, rise, land, land, fall, valley
private val PROFILE_ROUGH = floatArrayOf(18f, 58f, 48f, 48f, 58f, 18f)

/**
 * Draws a CNC-machined alloy scroll wheel in 3D: [TEETH] teeth with a valley / rise / land / fall
 * profile, chamfered rims each side, spun to [angle] round its horizontal axis and pushed back by
 * [press] (0..1). Faces are lit per facet, culled when facing away, and painted back to front,
 * over a soft drop shadow that tightens as the wheel is pressed.
 */
private fun DrawScope.wheel3d(angle: Float, press: Float, glow: Float) {
    val w = size.width
    val h = size.height
    val cx = w / 2f
    val cy = h / 2f
    val halfW = 0.34f
    val innerW = 0.295f
    val pressZ = press * 0.055f * 2.2f
    val scaleY = (h / 2f) * 0.93f / 1.03f
    val scaleX = min((w / 2f) * 0.9f / (halfW * 1.28f), scaleY * 1.3f)

    // Drop shadow under the wheel.
    val spread = 1f - press * 0.08f
    val sc = Offset(cx + 2.dp.toPx(), cy + 4.dp.toPx())
    drawOval(
        Brush.radialGradient(
            0f to Color.Black.copy(alpha = 0.72f), 0.55f to Color.Black.copy(alpha = 0.34f), 1f to Color.Transparent,
            center = sc, radius = h * 0.5f * spread,
        ),
        topLeft = Offset(sc.x - w * 0.48f * spread, sc.y - h * 0.5f * spread),
        size = androidx.compose.ui.geometry.Size(w * 0.96f * spread, h * spread),
    )

    val ca = cos(angle)
    val sa = sin(angle)
    val faces = ArrayList<Face>(TEETH * 18)
    // Transformed points are (x, y, z); projected to screen as needed.
    fun tx(x: Float, a: Float, r: Float): Vec {
        val y = cos(a) * r
        val z = sin(a) * r
        return Vec(x, y * ca - z * sa, y * sa + z * ca - pressZ)
    }
    fun face(v0: Vec, v1: Vec, v2: Vec, v3: Vec, seg: Int, rim: Boolean) {
        val e1x = v1.x - v0.x; val e1y = v1.y - v0.y; val e1z = v1.z - v0.z
        val e2x = v2.x - v0.x; val e2y = v2.y - v0.y; val e2z = v2.z - v0.z
        val n = unit(e2y * e1z - e2z * e1y, e2z * e1x - e2x * e1z, e2x * e1y - e2y * e1x)
        if (n.z <= 0.04f) return
        val avgZ = (v0.z + v1.z + v2.z + v3.z) * 0.25f
        val ao = (0.28f + avgZ * 0.78f).coerceIn(0.18f, 1f)
        val base = PROFILE_BASE[seg]
        val rough = PROFILE_ROUGH[seg]
        val xs = FloatArray(4)
        val ys = FloatArray(4)
        listOf(v0, v1, v2, v3).forEachIndexed { i, v ->
            val s = FOV / (FOV - v.z)
            xs[i] = cx + v.x * s * scaleX
            ys[i] = cy - v.y * s * scaleY
        }
        faces += Face(
            xs, ys, avgZ, rim,
            color = shadeMetal(n, base, rough, ao, rim, glow),
            hi = shadeMetal(n, base * 1.14f, rough, min(1f, ao * 1.08f), rim, glow),
            edge = shadeMetal(n, base * 0.88f, rough, ao * 0.94f, rim, glow),
            dark = shadeMetal(n, base * 0.78f, rough, ao * 0.88f, rim, glow),
        )
    }
    for (i in 0 until TEETH) {
        val baseA = i * TOOTH_ARC
        for (j in 0 until PROFILE_F.size - 1) {
            val a0 = baseA + PROFILE_F[j] * TOOTH_ARC
            val a1 = baseA + PROFILE_F[j + 1] * TOOTH_ARC
            val r0 = PROFILE_R[j]
            val r1 = PROFILE_R[j + 1]
            // Only the front half can be seen; skip teeth on the back early.
            if (sin(a0 + angle) < -0.25f && sin(a1 + angle) < -0.25f) continue
            val v0 = tx(-innerW, a0, r0)
            val v1 = tx(innerW, a0, r0)
            val v2 = tx(innerW, a1, r1)
            val v3 = tx(-innerW, a1, r1)
            face(v0, v1, v2, v3, j, rim = false)
            // Chamfered rims either side.
            face(tx(-halfW, a0, r0 * 0.945f), v0, v3, tx(-halfW, a1, r1 * 0.945f), j, rim = true)
            face(v1, tx(halfW, a0, r0 * 0.945f), tx(halfW, a1, r1 * 0.945f), v2, j, rim = true)
        }
    }
    faces.sortBy { it.depth }
    val path = androidx.compose.ui.graphics.Path()
    val seam = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.6f)
    for (f in faces) {
        path.reset()
        path.moveTo(f.xs[0], f.ys[0])
        for (k in 1..3) path.lineTo(f.xs[k], f.ys[k])
        path.close()
        if (!f.rim) {
            val xl = min(f.xs[0], f.xs[3])
            val xr = max(f.xs[1], f.xs[2]).coerceAtLeast(xl + 1f)
            drawPath(path, Brush.horizontalGradient(0f to f.edge, 0.28f to f.hi, 0.65f to f.color, 1f to f.dark, startX = xl, endX = xr))
        } else {
            drawPath(path, f.color)
        }
        // Hide hairline gaps between faces.
        drawPath(path, f.color, style = seam)
    }
}

/**
 * Vertical scroll wheel that behaves like a real notched mouse wheel. It sits in a dark slot,
 * presses in slightly under the finger, and turns in notches: each notch sends one scroll step
 * with a crisp tick and a click; between notches it resists, then snaps; let go and it settles
 * into the nearest notch. A flick spins it on (still notch by notch), and holding a finger near
 * the top or bottom end keeps it turning.
 */
@Composable
fun ScrollStrip(
    settings: AppSettings,
    modifier: Modifier = Modifier,
    /** One wheel notch of scrolling, in the touchpad's dp. */
    onScroll: (dy: Float) -> Unit = { InputChannel.scroll(0f, it) },
    onMiddleClick: () -> Unit = {
        InputChannel.button(MouseButton.MIDDLE, true)
        InputChannel.button(MouseButton.MIDDLE, false)
    },
) {
    val scrollTo = rememberUpdatedState(onScroll)
    val middle = rememberUpdatedState(onMiddleClick)
    val scrollSpeed by settings.scrollSpeed.state.collectAsState()
    val natural by settings.naturalScroll.state.collectAsState()
    val haptics by settings.clickHaptics.state.collectAsState()
    val sound by settings.wheelSound.state.collectAsState()
    val density = LocalDensity.current.density
    val cfg = rememberUpdatedState(Triple(scrollSpeed, natural, haptics to sound))
    val scope = rememberCoroutineScope()
    val w = remember { Wheel() }
    val wheelDescription = stringResource(Res.string.common_scroll_wheel)
    Box(
        modifier
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xFF050608))
            .border(1.dp, PmColors.BorderStrong, RoundedCornerShape(22.dp))
            .semantics { contentDescription = wheelDescription }
            .pointerInput(Unit) {
                var flingJob: Job? = null
                var settleJob: Job? = null
                fun moveBy(d: Float) {
                    val before = w.notch()
                    w.travel += d
                    val steps = w.notch() - before
                    if (steps != 0) {
                        val (s, nat, fb) = cfg.value
                        scrollTo.value(steps * WHEEL_NOTCH_DP * s * if (nat) 1f else -1f)
                        if (fb.first) Buzzer.play(Feel.Notch)
                        if (fb.second) WheelSound.click()
                    }
                }
                fun settle() {
                    settleJob = scope.launch {
                        val target = round(w.travel / NOTCH_DP) * NOTCH_DP
                        var last = w.travel
                        Animatable(w.travel).animateTo(target, spring(dampingRatio = 1f, stiffness = 1500f)) {
                            moveBy(value - last)
                            last = value
                        }
                    }
                }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    flingJob?.cancel()
                    settleJob?.cancel()
                    scope.launch { w.glow.animateTo(1f, spring(stiffness = Spring.StiffnessMedium)) }
                    scope.launch { w.press.animateTo(1f, spring(stiffness = Spring.StiffnessHigh)) }
                    var fingerY = down.position.y
                    var moved = 0f
                    var v = 0f
                    var lastMoveMs = down.uptimeMillis
                    // Holding near an end keeps the wheel turning; deeper in = faster.
                    val edge = scope.launch {
                        var last = 0L
                        while (true) {
                            withFrameNanos { now ->
                                if (last != 0L && moved > 6f * density) {
                                    val dt = ((now - last) / 1e6f).coerceAtMost(32f)
                                    val h = size.height.toFloat()
                                    val zone = h * 0.18f
                                    val depth = when {
                                        fingerY < zone -> -(1f - fingerY / zone)
                                        fingerY > h - zone -> (fingerY - (h - zone)) / zone
                                        else -> 0f
                                    }.coerceIn(-1f, 1f)
                                    if (depth != 0f) moveBy(depth * 0.5f * dt)
                                }
                                last = now
                            }
                        }
                    }
                    try {
                        while (true) {
                            val e = awaitPointerEvent(PointerEventPass.Initial)
                            val ch = e.changes.firstOrNull { it.id == down.id } ?: break
                            ch.consume()
                            if (!ch.pressed) break
                            val dyPx = ch.position.y - ch.previousPosition.y
                            fingerY = ch.position.y
                            if (dyPx != 0f) {
                                val dy = dyPx / density
                                val wasStill = moved <= 6f * density
                                moved += abs(dyPx)
                                // Once it's being turned rather than pressed, it rises most of the way back.
                                if (wasStill && moved > 6f * density) scope.launch { w.press.animateTo(0.25f, spring(stiffness = Spring.StiffnessMedium)) }
                                moveBy(dy)
                                val dt = (ch.uptimeMillis - ch.previousUptimeMillis).coerceAtLeast(1).toFloat()
                                v = v * 0.5f + dy / dt * 0.5f
                                lastMoveMs = ch.uptimeMillis
                            }
                        }
                    } finally {
                        edge.cancel()
                    }
                    scope.launch { w.press.animateTo(0f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium)) }
                    // Pressed without turning: a middle click, like pushing down on a mouse wheel.
                    val upMs = android.os.SystemClock.uptimeMillis()
                    if (moved <= 6f * density && upMs - down.uptimeMillis < 350) {
                        middle.value()
                        val (_, _, fb) = cfg.value
                        if (fb.first) Buzzer.play(Feel.Tick)
                        if (fb.second) WheelSound.press()
                    }
                    val flick = abs(v) > 0.25f && android.os.SystemClock.uptimeMillis() - lastMoveMs < 60
                    val spin = if (flick) scope.fling(0f, v) { _, dy -> moveBy(dy) } else null
                    flingJob = scope.launch {
                        spin?.join()
                        settle()
                        settleJob?.join()
                        w.glow.animateTo(0f, spring(stiffness = Spring.StiffnessLow))
                    }
                }
            }
            .padding(5.dp),
    ) {
        // The wheel itself, inside its slot. It sinks a little while pressed.
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind { wheel3d(w.shown() / NOTCH_DP * TOOTH_ARC, w.press.value.coerceIn(0f, 1f), w.glow.value.coerceIn(0f, 1f)) },
        )
    }
}
