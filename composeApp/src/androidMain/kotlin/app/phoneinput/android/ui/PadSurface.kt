package app.phoneinput.android.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import app.phoneinput.android.stream.GamepadChannel
import app.phoneinput.gamepad.PadAccent
import app.phoneinput.gamepad.PadControl
import app.phoneinput.gamepad.PadKind
import app.phoneinput.gamepad.PadProfile
import app.phoneinput.gamepad.PadStage
import app.phoneinput.gamepad.PadTarget
import app.phoneinput.protocol.PadButton
import app.phoneinput.ui.theme.PmColors
import app.phoneinput.ui.theme.PmDisplay
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.min

/** The colors one accent uses: the pressed fill, text on it, and its dim background. */
class PadPalette(val main: Color, val on: Color, val dim: Color)

fun PadAccent.palette(): PadPalette = when (this) {
    PadAccent.Iris -> PadPalette(PmColors.Iris, PmColors.OnIris, PmColors.IrisBg)
    PadAccent.Mint -> PadPalette(PmColors.Accent, PmColors.OnAccent, PmColors.AccentBg)
    PadAccent.Amber -> PadPalette(PmColors.Warn, PmColors.OnWarn, PmColors.WarnBg)
    PadAccent.Coral -> PadPalette(PmColors.Danger, Color(0xFF2B0A0A), PmColors.DangerBg)
}

/** How one control looks right now. */
class PadLook(val pressed: Boolean = false, val x: Float = 0f, val y: Float = 0f, val center: Offset? = null)

/** What a finger is doing. */
private class Finger(val control: PadControl, val start: Offset) {
    /** Center of a stick; follows a finger that goes past the edge of a floating one. */
    var origin = start
    var angle = 0f
    var turned = 0f
}

/**
 * The playable controller. All fingers are handled in one place, so any number of controls work at
 * once, and drawing reads the state directly: nothing recomposes or animates under a finger.
 */
@Composable
fun PadSurface(profile: PadProfile, stage: PadStage, description: String, haptics: Boolean, modifier: Modifier = Modifier) {
    UnbufferedTouches()
    val text = rememberTextMeasurer(cacheSize = 64)
    val font = PmDisplay
    val palette = profile.accent.palette()
    val density = LocalDensity.current.density
    val centers = remember(profile, stage) { HashMap<Int, Offset>() }
    var frame by remember { mutableIntStateOf(0) }

    Canvas(
        modifier
            // Swipes from the edge must reach the game instead of Android's back gesture.
            .systemGestureExclusion()
            .semantics { contentDescription = description }
            .pointerInput(profile, stage, haptics) {
                val fingers = HashMap<PointerId, Finger>()
                fun press(id: PointerId, c: PadControl, at: Offset) {
                    val f = Finger(c, at)
                    val center = Offset(stage.centerX(c), stage.centerY(c))
                    if (c.kind == PadKind.Stick) {
                        f.origin = if (c.floating) at else center
                        centers[c.id] = f.origin
                    } else {
                        f.origin = center
                        f.angle = atan2(at.y - center.y, at.x - center.x)
                    }
                    fingers[id] = f
                    val (x, y) = f.value(stage, at)
                    GamepadChannel.input { now -> down(c.id, x, y, now) }
                    if (haptics && c.kind != PadKind.Look) Buzzer.padTick()
                }
                fun release(id: PointerId) {
                    val f = fingers.remove(id) ?: return
                    centers.remove(f.control.id)
                    GamepadChannel.input { up(f.control.id) }
                }
                try {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            for (ch in event.changes) {
                                if (ch.changedToDownIgnoreConsumed()) {
                                    val c = stage.hit(profile, ch.position.x, ch.position.y)
                                    // One finger per control; a second one on it does nothing.
                                    if (c != null && fingers.values.none { it.control.id == c.id }) press(ch.id, c, ch.position)
                                } else if (ch.changedToUpIgnoreConsumed() || !ch.pressed) {
                                    release(ch.id)
                                } else {
                                    val f = fingers[ch.id]
                                    if (f == null) continue
                                    val c = f.control
                                    when {
                                        c.kind == PadKind.Look -> {
                                            val d = ch.positionChangeIgnoreConsumed() / density
                                            if (d != Offset.Zero) GamepadChannel.input { now -> drag(d.x, d.y, now) }
                                        }
                                        c.kind == PadKind.Button -> {
                                            // Sliding the thumb from one button to the next presses that one.
                                            val other = stage.hit(profile, ch.position.x, ch.position.y)
                                            if (other != null && other.id != c.id && other.kind == PadKind.Button && fingers.values.none { it.control.id == other.id }) {
                                                release(ch.id)
                                                press(ch.id, other, ch.position)
                                            }
                                        }
                                        else -> {
                                            val (x, y) = f.value(stage, ch.position)
                                            if (c.kind == PadKind.Stick) centers[c.id] = f.origin
                                            GamepadChannel.input { move(c.id, x, y) }
                                        }
                                    }
                                }
                                ch.consume()
                            }
                            frame++
                        }
                    }
                } finally {
                    fingers.keys.toList().forEach(::release)
                    frame++
                }
            },
    ) {
        @Suppress("UNUSED_EXPRESSION")
        frame // redraw after every touch
        drawPad(profile, stage, palette, text, font) { c ->
            GamepadChannel.read(PadLook()) {
                val (x, y) = direction(c.id)
                PadLook(isPressed(c.id), x, y, centers[c.id])
            }
        }
    }
}

/** Direction (-1..1, y down) or trigger pressure for a finger at [at]. */
private fun Finger.value(stage: PadStage, at: Offset): Pair<Float, Float> {
    val c = control
    return when (c.kind) {
        PadKind.Stick -> {
            val r = stage.widthOf(c) * STICK_TRAVEL
            var d = at - origin
            val m = hypot(d.x, d.y)
            if (c.floating && m > r) {
                origin = at - d * (r / m)
                d = at - origin
            }
            d.x / r to d.y / r
        }
        PadKind.Dpad -> {
            val r = stage.widthOf(c) / 2
            (at.x - origin.x) / r to (at.y - origin.y) / r
        }
        PadKind.Wheel -> {
            val a = atan2(at.y - origin.y, at.x - origin.x)
            var d = a - angle
            if (d > PI) d -= 2 * PI.toFloat()
            if (d < -PI) d += 2 * PI.toFloat()
            angle = a
            turned = (turned + d).coerceIn(-WHEEL_LOCK, WHEEL_LOCK)
            turned / WHEEL_LOCK to 0f
        }
        PadKind.Trigger -> {
            val top = origin.y - stage.heightOf(c) / 2
            0f to ((at.y - top) / stage.heightOf(c) * 1.15f).coerceIn(0.05f, 1f)
        }
        else -> 0f to 0f
    }
}

/** Share of a stick's width the thumb travels to full tilt. */
private const val STICK_TRAVEL = 0.42f

/** Full steering lock at 110° either way. */
private const val WHEEL_LOCK = 1.92f

/** Draws every control of [profile]; also used by the editor and the small previews. */
fun DrawScope.drawPad(profile: PadProfile, stage: PadStage, palette: PadPalette, text: TextMeasurer, font: FontFamily, look: (PadControl) -> PadLook) {
    // Areas first, so what lies on them stays visible.
    for (c in profile.controls) if (c.kind == PadKind.Look) drawControl(c, stage, palette, text, font, look(c))
    for (c in profile.controls) if (c.kind != PadKind.Look) drawControl(c, stage, palette, text, font, look(c))
}

private val LineDim = Color(0xFF2A333E)
private val FaceTop = Color(0xFF1B222B)
private val FaceBottom = Color(0xFF10151B)

/** A / B / X / Y keep their familiar colors, softened to the app's palette. Renamed ones ("Gear +") stay neutral. */
private fun labelColor(c: PadControl): Color = when (c.label) {
    "△" -> PmColors.Accent
    "○" -> PmColors.Danger
    "✕" -> PmColors.Iris
    "□" -> Color(0xFFE6A3D0)
    else -> letterColor(c)
}

private fun letterColor(c: PadControl): Color = when ((c.target as? PadTarget.Button)?.bit.takeIf { c.label.length == 1 }) {
    PadButton.A -> PmColors.Accent
    PadButton.B -> PmColors.Danger
    PadButton.X -> PmColors.Iris
    PadButton.Y -> PmColors.Warn
    else -> PmColors.TextBody
}

private fun DrawScope.drawControl(c: PadControl, stage: PadStage, p: PadPalette, text: TextMeasurer, font: FontFamily, look: PadLook) {
    val o = look.center ?: Offset(stage.centerX(c), stage.centerY(c))
    val w = stage.widthOf(c)
    val h = stage.heightOf(c)
    val u = stage.unit
    val rect = Rect(o.x - w / 2, o.y - h / 2, o.x + w / 2, o.y + h / 2)
    val a = c.opacity
    val line = Stroke(maxOf(1f, 0.16f * u))
    val face = Brush.verticalGradient(listOf(FaceTop, FaceBottom), rect.top, rect.bottom)
    val on = look.pressed

    fun label(color: Color, size: Float, at: Offset = o, room: Float = w * 0.78f) {
        if (c.label.isEmpty()) return
        fun measure(px: Float) = text.measure(
            c.label,
            TextStyle(fontFamily = font, fontWeight = FontWeight.SemiBold, fontSize = TextUnit(px / (density * fontScale), TextUnitType.Sp)),
            maxLines = 1,
            softWrap = false,
        )
        var layout = measure(size)
        if (layout.size.width > room) layout = measure(maxOf(1f, size * room / layout.size.width))
        drawText(layout, color, Offset(at.x - layout.size.width / 2f, at.y - layout.size.height / 2f), a)
    }

    when (c.kind) {
        PadKind.Button -> {
            val r = w / 2
            if (on) drawCircle(p.main.copy(alpha = 0.22f), r * 1.18f, o, a)
            if (on) drawCircle(p.main, r, o, a) else drawCircle(face, r, o, a)
            drawCircle(if (on) p.main else LineDim, r - line.width / 2, o, a, line)
            val ink = if (on) p.on else labelColor(c)
            if (c.label in SHAPES) drawShape(c.label, o, w * 0.19f, ink, a, maxOf(1f, w * 0.035f)) else label(ink, w * 0.42f)
        }
        PadKind.Pill, PadKind.Trigger -> {
            val radius = CornerRadius(min(w, h) * if (c.kind == PadKind.Pill) 0.5f else 0.32f)
            if (c.kind == PadKind.Trigger && c.analog) {
                drawRoundRect(face, rect.topLeft, rect.size, radius, alpha = a)
                if (on) {
                    // Fills from the top, following the finger.
                    val fill = h * look.y.coerceIn(0f, 1f)
                    drawRoundRect(p.main, rect.topLeft, Size(w, fill), CornerRadius(min(radius.x, fill / 2)), alpha = a)
                }
            } else if (on) {
                drawRoundRect(p.main, rect.topLeft, rect.size, radius, alpha = a)
            } else {
                drawRoundRect(face, rect.topLeft, rect.size, radius, alpha = a)
            }
            drawRoundRect(if (on) p.main else LineDim, rect.topLeft, rect.size, radius, alpha = a, style = line)
            val filled = on && (!c.analog || c.kind == PadKind.Pill || look.y > 0.55f)
            label(if (filled) p.on else labelColor(c), min(h * 0.5f, 3.2f * u))
        }
        PadKind.Stick -> {
            val r = w / 2
            drawCircle(Color(0xFF0B0E13), r, o, a)
            drawCircle(if (on) p.main.copy(alpha = 0.55f) else LineDim, r - line.width / 2, o, a, line)
            drawCircle(LineDim.copy(alpha = 0.6f), r * 0.72f, o, a * 0.7f, Stroke(line.width * 0.7f))
            val m = hypot(look.x, look.y).coerceAtLeast(1f)
            val knob = o + Offset(look.x / m, look.y / m) * (w * STICK_TRAVEL * 0.62f)
            val k = r * 0.56f
            drawCircle(Color.Black.copy(alpha = 0.35f), k * 1.08f, knob + Offset(0f, k * 0.12f), a)
            if (on) drawCircle(p.main, k, knob, a) else drawCircle(Brush.verticalGradient(listOf(Color(0xFF2B3440), FaceTop), knob.y - k, knob.y + k), k, knob, a)
            drawCircle(if (on) p.on.copy(alpha = 0.25f) else LineDim, k * 0.7f, knob, a, Stroke(line.width))
            label(if (on) p.on else PmColors.TextMuted, k * 0.62f, knob, k * 1.2f)
        }
        PadKind.Dpad -> {
            val arm = w * 0.34f
            val round = CornerRadius(arm * 0.24f)
            val path = Path().apply {
                addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(o.x - arm / 2, rect.top, o.x + arm / 2, rect.bottom), round))
            }.let { v ->
                val across = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(rect.left, o.y - arm / 2, rect.right, o.y + arm / 2), round)) }
                Path.combine(androidx.compose.ui.graphics.PathOperation.Union, v, across)
            }
            drawPath(path, face, a)
            drawPath(path, LineDim, a, line)
            val m = hypot(look.x, look.y)
            for ((i, d) in ARROWS.withIndex()) {
                val active = on && m > 0.3f && (d.x * look.x + d.y * look.y) / m > 0.38f
                val at = o + d * (w / 2 - arm / 2)
                if (active) drawRoundRect(p.main, at - Offset(arm / 2, arm / 2), Size(arm, arm), round, alpha = a)
                val s = arm * 0.2f
                rotate(i * 90f, at) {
                    val arrow = Path().apply {
                        moveTo(at.x - s, at.y + s * 0.5f)
                        lineTo(at.x, at.y - s * 0.6f)
                        lineTo(at.x + s, at.y + s * 0.5f)
                    }
                    drawPath(arrow, if (active) p.on else PmColors.TextMuted, a, Stroke(line.width * 1.4f, cap = StrokeCap.Round))
                }
            }
        }
        PadKind.Look -> {
            val radius = CornerRadius(min(w, h) * 0.12f)
            drawRoundRect(if (on) p.dim.copy(alpha = 0.7f) else Color(0xFF0B0E13), rect.topLeft, rect.size, radius, alpha = a)
            drawRoundRect(if (on) p.main.copy(alpha = 0.5f) else LineDim.copy(alpha = 0.7f), rect.topLeft, rect.size, radius, alpha = a, style = line)
            label(PmColors.TextFaint, 2.6f * u, Offset(o.x, rect.top + 2.8f * u))
        }
        PadKind.Wheel -> {
            val r = w / 2
            val rim = r * 0.2f
            rotate(look.x * WHEEL_LOCK * 180f / PI.toFloat(), o) {
                drawCircle(FaceTop, r - rim / 2, o, a, Stroke(rim))
                drawCircle(if (on) p.main.copy(alpha = 0.7f) else LineDim, r - line.width / 2, o, a, line)
                drawCircle(LineDim, r - rim, o, a, line)
                for (s in listOf(Offset(-1f, 0.05f), Offset(1f, 0.05f), Offset(0f, 1f))) {
                    drawLine(FaceTop, o, o + s * (r - rim), rim * 0.95f, alpha = a)
                }
                drawCircle(face, r * 0.3f, o, a)
                // The mark on top shows how far it's turned.
                drawLine(p.main, Offset(o.x, o.y - r + rim * 0.15f), Offset(o.x, o.y - r + rim * 0.85f), rim * 0.35f, StrokeCap.Round, alpha = a)
            }
        }
    }
}

private val SHAPES = setOf("△", "○", "✕", "□")

/** The PlayStation-style shapes, drawn because fonts give them very different sizes. */
private fun DrawScope.drawShape(shape: String, o: Offset, r: Float, color: Color, alpha: Float, width: Float) {
    val stroke = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)
    when (shape) {
        "○" -> drawCircle(color, r, o, alpha, stroke)
        "□" -> drawRect(color, o - Offset(r, r) * 0.9f, Size(r, r) * 1.8f, alpha, stroke)
        "✕" -> for (s in listOf(-1f, 1f)) drawLine(color, o - Offset(r, r * s) * 0.88f, o + Offset(r, r * s) * 0.88f, width, StrokeCap.Round, alpha = alpha)
        "△" -> drawPath(
            Path().apply {
                moveTo(o.x, o.y - r * 1.1f)
                lineTo(o.x + r * 1.08f, o.y + r * 0.78f)
                lineTo(o.x - r * 1.08f, o.y + r * 0.78f)
                close()
            },
            color, alpha, stroke,
        )
    }
}

private val ARROWS = listOf(Offset(0f, -1f), Offset(1f, 0f), Offset(0f, 1f), Offset(-1f, 0f))
