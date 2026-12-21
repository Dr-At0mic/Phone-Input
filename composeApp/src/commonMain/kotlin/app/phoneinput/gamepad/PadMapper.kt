package app.phoneinput.gamepad

import app.phoneinput.protocol.Keys
import app.phoneinput.protocol.MouseButton
import app.phoneinput.protocol.PadButton
import app.phoneinput.protocol.PadState
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt

/** What the computer should be told right now. */
data class PadFrame(
    val state: PadState,
    /** Held keyboard keys ([Keys]) and mouse buttons ([MouseButton]). */
    val keys: Set<Int> = emptySet(),
    val mouse: Set<Int> = emptySet(),
    /** Pointer speed from controls that move the mouse, in pixels per millisecond. */
    val moveX: Float = 0f,
    val moveY: Float = 0f,
    /** When this can change without new input (turbo, macros, a camera drag running out), or null. */
    val nextAtMs: Long? = null,
)

/**
 * Turns fingers and phone motion into controller state, keys and mouse movement for one
 * [PadProfile]. Pure logic: no clocks, threads or Android; callers pass the time and guard access.
 *
 * Directions come in with x to the right and y **down** (screen coordinates), -1..1.
 */
class PadMapper(profile: PadProfile, keyboardMode: Boolean = false) {
    private class Touch(var x: Float, var y: Float, val sinceMs: Long)

    var profile: PadProfile = profile
        set(value) {
            field = value
            // A control that no longer exists must not stay pressed.
            val ids = value.controls.mapTo(HashSet()) { it.id }
            touches.keys.retainAll(ids)
            latched.retainAll(ids)
            macros.keys.retainAll(ids)
        }

    /** Sends keys and mouse in place of controller buttons, for computers without the driver. */
    var keyboardMode: Boolean = keyboardMode

    private val touches = HashMap<Int, Touch>()
    private val latched = HashSet<Int>()

    /** Running macros: control id → when it started. */
    private val macros = HashMap<Int, Long>()

    private var gyroX = 0f
    private var gyroY = 0f
    private var tilt = 0f

    /** Recent camera drags: time, dx, dy (dp). */
    private val drags = ArrayDeque<Triple<Long, Float, Float>>()

    /**
     * A finger landed on control [id]. For directional controls [x]/[y] is the direction; for
     * triggers [y] is the pressure (0..1); buttons ignore both.
     */
    fun down(id: Int, x: Float, y: Float, nowMs: Long) {
        val c = profile.control(id) ?: return
        touches[id] = Touch(x, y, nowMs)
        if (c.kind.directional) return
        when {
            c.macro.isNotEmpty() -> macros[id] = nowMs
            c.press == PadPress.Toggle -> if (!latched.remove(id)) latched += id
        }
    }

    fun move(id: Int, x: Float, y: Float) {
        touches[id]?.let {
            it.x = x
            it.y = y
        }
    }

    /** A camera drag moved by [dx], [dy] dp. */
    fun drag(dx: Float, dy: Float, nowMs: Long) {
        drags.addLast(Triple(nowMs, dx, dy))
    }

    fun up(id: Int) {
        touches.remove(id)
    }

    /** Lets go of everything, also latched buttons and motion. */
    fun releaseAll() {
        touches.clear()
        latched.clear()
        macros.clear()
        drags.clear()
        gyroX = 0f
        gyroY = 0f
        tilt = 0f
    }

    /** Turning speed in rad/s: [x] to the right, [y] down. */
    fun gyro(x: Float, y: Float) {
        gyroX = x
        gyroY = y
    }

    /** Steering angle in radians, positive to the right. */
    fun tilt(angle: Float) {
        tilt = angle
    }

    fun isPressed(id: Int): Boolean = id in touches || id in latched

    fun direction(id: Int): Pair<Float, Float> = touches[id]?.let { it.x to it.y } ?: (0f to 0f)

    fun evaluate(nowMs: Long): PadFrame {
        val out = Out()
        var next: Long? = null
        fun wake(at: Long) {
            next = minOf(next ?: at, at)
        }

        for (c in profile.controls) {
            val touch = touches[c.id]
            if (c.kind == PadKind.Look) {
                if (touch != null || drags.isNotEmpty()) {
                    look(c, nowMs, out)
                    if (drags.isNotEmpty()) wake(nowMs + LOOK_STEP_MS)
                }
                continue
            }
            if (c.kind.directional) {
                if (touch == null) continue
                val (x, y) = shape(c, touch.x, touch.y)
                out.direct(c.target, x, y)
                continue
            }
            val started = macros[c.id]
            if (started != null) {
                val step = ((nowMs - started) / MACRO_STEP_MS).toInt()
                val target = c.macro.getOrNull(step)
                if (target == null) {
                    macros.remove(c.id)
                } else {
                    val into = (nowMs - started) % MACRO_STEP_MS
                    if (into < MACRO_HOLD_MS) out.press(target, 1f)
                    wake(nowMs + if (into < MACRO_HOLD_MS) MACRO_HOLD_MS - into else MACRO_STEP_MS - into)
                }
                continue
            }
            if (c.macro.isNotEmpty()) continue
            val pressed = when (c.press) {
                PadPress.Hold -> touch != null
                PadPress.Toggle -> c.id in latched
                PadPress.Turbo -> touch != null && run {
                    val t = nowMs - touch.sinceMs
                    wake(nowMs + TURBO_HALF_MS - t % TURBO_HALF_MS)
                    (t / TURBO_HALF_MS) % 2 == 0L
                }
            }
            if (pressed) out.press(c.target, if (c.analog && touch != null) touch.y.coerceIn(0f, 1f) else 1f)
        }

        val s = profile.motionSensitivity
        when (profile.motion) {
            PadMotion.Off -> Unit
            PadMotion.Steer -> out.direct(PadTarget.LeftStick, (tilt / STEER_FULL_RAD * s).coerceIn(-1f, 1f), 0f)
            PadMotion.Aim, PadMotion.AimWhileHeld -> {
                val held = profile.motion == PadMotion.Aim ||
                    profile.controls.any { it.target == PadTarget.Trigger(left = true) && isPressed(it.id) }
                if (held && hypot(gyroX, gyroY) > GYRO_NOISE) {
                    out.direct(PadTarget.RightStick, (gyroX * GYRO_GAIN * s).coerceIn(-1f, 1f), (gyroY * GYRO_GAIN * s).coerceIn(-1f, 1f))
                }
            }
        }
        return out.frame(next)
    }

    /** The camera turns as fast as the finger moves, over the last [LOOK_WINDOW_MS]. */
    private fun look(c: PadControl, nowMs: Long, out: Out) {
        while (drags.isNotEmpty() && nowMs - drags.first().first > LOOK_WINDOW_MS) drags.removeFirst()
        if (drags.isEmpty()) return
        val vx = drags.sumOf { it.second.toDouble() }.toFloat() / LOOK_WINDOW_MS * c.sensitivity
        val vy = drags.sumOf { it.third.toDouble() }.toFloat() / LOOK_WINDOW_MS * c.sensitivity
        if (c.target == PadTarget.MouseMove || (keyboardMode && c.target == PadTarget.RightStick)) {
            out.moveBy(vx * LOOK_MOUSE_GAIN, vy * LOOK_MOUSE_GAIN)
        } else {
            out.direct(c.target, (vx * LOOK_STICK_GAIN).coerceIn(-1f, 1f), (vy * LOOK_STICK_GAIN).coerceIn(-1f, 1f))
        }
    }

    private fun shape(c: PadControl, x: Float, y: Float): Pair<Float, Float> {
        val raw = hypot(x, y)
        val m = raw.coerceAtMost(1f)
        if (raw == 0f || m <= c.deadZone) return 0f to 0f
        val f = (((m - c.deadZone) / (1f - c.deadZone)).pow(c.curve.exponent) * c.sensitivity).coerceAtMost(1f)
        return x / raw * f to y / raw * f
    }

    /** Collects what every control adds to one frame. */
    private inner class Out {
        private var buttons = 0
        private var lx = 0f
        private var ly = 0f
        private var rx = 0f
        private var ry = 0f
        private var lt = 0f
        private var rt = 0f
        private var mx = 0f
        private var my = 0f
        private val keys = HashSet<Int>()
        private val mouse = HashSet<Int>()

        fun moveBy(x: Float, y: Float) {
            mx += x
            my += y
        }

        fun press(target: PadTarget, amount: Float) {
            when (val t = if (keyboardMode) KeyboardMap.press(target) else target) {
                is PadTarget.Button -> buttons = buttons or t.bit
                is PadTarget.Trigger -> if (t.left) lt = maxOf(lt, amount) else rt = maxOf(rt, amount)
                is PadTarget.Key -> keys += t.key
                is PadTarget.Mouse -> mouse += t.button
                else -> Unit
            }
        }

        fun direct(target: PadTarget, x: Float, y: Float) {
            when (if (keyboardMode) KeyboardMap.direction(target) else target) {
                PadTarget.LeftStick -> { lx += x; ly += y }
                PadTarget.RightStick -> { rx += x; ry += y }
                PadTarget.MouseMove -> moveBy(x * STICK_MOUSE_SPEED, y * STICK_MOUSE_SPEED)
                PadTarget.Dpad -> four(x, y) { buttons = buttons or PAD_DIRECTIONS[it] }
                PadTarget.Wasd -> four(x, y) { keys += WASD[it] }
                PadTarget.Arrows -> four(x, y) { keys += ARROWS[it] }
                else -> Unit
            }
        }

        /** Up, right, down, left; two at once on the diagonals. */
        private inline fun four(x: Float, y: Float, add: (Int) -> Unit) {
            val m = hypot(x, y)
            if (m < 0.3f) return
            // 0.38 ≈ sin 22.5°: eight equal sectors.
            if (y / m < -0.38f) add(0)
            if (x / m > 0.38f) add(1)
            if (y / m > 0.38f) add(2)
            if (x / m < -0.38f) add(3)
        }

        private fun axis(v: Float) = (v.coerceIn(-1f, 1f) * PadState.STICK_MAX).roundToInt()

        fun frame(next: Long?) = PadFrame(
            // The controller's y axis points up, the screen's down.
            PadState(buttons, axis(lx), axis(-ly), axis(rx), axis(-ry), (lt * PadState.TRIGGER_MAX).roundToInt(), (rt * PadState.TRIGGER_MAX).roundToInt()),
            keys, mouse, mx, my, next,
        )
    }

    /** Common keyboard bindings for each controller button. */
    private object KeyboardMap {
        fun press(t: PadTarget): PadTarget = when (t) {
            is PadTarget.Trigger -> PadTarget.Mouse(if (t.left) MouseButton.RIGHT else MouseButton.LEFT)
            is PadTarget.Button -> PadTarget.Key(
                when (t.bit) {
                    PadButton.A -> Keys.SPACE
                    PadButton.B -> Keys.CTRL
                    PadButton.X -> Keys.letter('r')
                    PadButton.Y -> Keys.letter('e')
                    PadButton.LB -> Keys.letter('q')
                    PadButton.RB -> Keys.letter('f')
                    PadButton.LS -> Keys.SHIFT
                    PadButton.RS -> Keys.letter('c')
                    PadButton.VIEW -> Keys.TAB
                    PadButton.MENU -> Keys.ESCAPE
                    PadButton.UP -> Keys.UP
                    PadButton.DOWN -> Keys.DOWN
                    PadButton.LEFT -> Keys.LEFT
                    PadButton.RIGHT -> Keys.RIGHT
                    else -> Keys.META
                },
            )
            else -> t
        }

        fun direction(t: PadTarget): PadTarget = when (t) {
            PadTarget.LeftStick -> PadTarget.Wasd
            PadTarget.RightStick -> PadTarget.MouseMove
            PadTarget.Dpad -> PadTarget.Arrows
            else -> t
        }
    }

    companion object {
        /** Turbo: 10 presses a second. */
        const val TURBO_HALF_MS = 50L

        /** Each macro step is held for [MACRO_HOLD_MS] of its [MACRO_STEP_MS], long enough for 30 fps games. */
        const val MACRO_STEP_MS = 90L
        const val MACRO_HOLD_MS = 55L

        private const val LOOK_WINDOW_MS = 48L
        private const val LOOK_STEP_MS = 8L
        private const val LOOK_STICK_GAIN = 1.6f
        private const val LOOK_MOUSE_GAIN = 2.2f
        private const val STICK_MOUSE_SPEED = 1.6f

        /** Full lock at 45° of tilt. */
        private const val STEER_FULL_RAD = 0.785f
        private const val GYRO_NOISE = 0.03f
        private const val GYRO_GAIN = 0.55f

        private val PAD_DIRECTIONS = intArrayOf(PadButton.UP, PadButton.RIGHT, PadButton.DOWN, PadButton.LEFT)
        private val WASD = intArrayOf(Keys.letter('w'), Keys.letter('d'), Keys.letter('s'), Keys.letter('a'))
        private val ARROWS = intArrayOf(Keys.UP, Keys.RIGHT, Keys.DOWN, Keys.LEFT)
    }
}
