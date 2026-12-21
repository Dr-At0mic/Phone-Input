package app.phoneinput.gamepad

import kotlin.math.abs
import kotlin.math.hypot

/**
 * Places a profile's controls on a screen of [width] × [height] pixels. Layouts are designed on a
 * 100 × 45 grid of units. On screens with more room (tablets, squarer phones) the groups under each
 * thumb keep their shape and stay at the sides; only the space between them grows.
 */
class PadStage private constructor(val width: Float, val height: Float, val unit: Float) {
    private val xAxis = Axis(BASE_W, width / unit, 0.4f, 0.6f)
    private val yAxis = Axis(BASE_H, height / unit, 0.2f, 0.32f)

    /** Maps 0..1 to units along one side; the extra room goes between [from] and [to]. */
    private class Axis(val base: Float, extent: Float, val from: Float, val to: Float) {
        private val extra = extent - base

        fun units(f: Float): Float = f * base + extra * ((f - from) / (to - from)).coerceIn(0f, 1f)

        fun fraction(u: Float): Float {
            val a = from * base
            val b = to * base + extra
            return when {
                u <= a -> u / base
                u >= b -> (u - extra) / base
                else -> from + (u - a) / (b - a) * (to - from)
            }
        }
    }

    fun centerX(c: PadControl): Float = xAxis.units(c.x) * unit
    fun centerY(c: PadControl): Float = yAxis.units(c.y) * unit
    fun widthOf(c: PadControl): Float = c.w * unit
    fun heightOf(c: PadControl): Float = c.h * unit

    /** [c] with its center at pixel [px], [py], kept fully on the screen. */
    fun moved(c: PadControl, px: Float, py: Float): PadControl {
        val hw = widthOf(c) / 2
        val hh = heightOf(c) / 2
        return c.copy(
            x = xAxis.fraction(px.coerceIn(minOf(hw, width / 2), maxOf(width - hw, width / 2)) / unit).coerceIn(0f, 1f),
            y = yAxis.fraction(py.coerceIn(minOf(hh, height / 2), maxOf(height - hh, height / 2)) / unit).coerceIn(0f, 1f),
        )
    }

    /** The control under [px], [py]: small ones win over the areas they lie on, near misses count. */
    fun hit(profile: PadProfile, px: Float, py: Float): PadControl? {
        var best: PadControl? = null
        var bestScore = Float.MAX_VALUE
        for (c in profile.controls) {
            val dx = abs(px - centerX(c))
            val dy = abs(py - centerY(c))
            val hw = widthOf(c) / 2
            val hh = heightOf(c) / 2
            val margin = if (c.kind == PadKind.Look) 0f else SLOP * unit
            val round = c.kind == PadKind.Button || c.kind == PadKind.Stick || c.kind == PadKind.Wheel
            val inside = if (round) hypot(dx, dy) <= hw + margin else dx <= hw + margin && dy <= hh + margin
            if (!inside) continue
            // 1 at the edge of each control; an area only counts where nothing else is.
            val score = maxOf(dx / hw, dy / hh) + if (c.kind == PadKind.Look) 10f else 0f
            if (score < bestScore) {
                bestScore = score
                best = c
            }
        }
        return best
    }

    /** The same stage drawn at another size (editor, previews). */
    fun scaled(k: Float): PadStage = PadStage(width * k, height * k, unit * k)

    companion object {
        private const val BASE_W = 100f
        private const val BASE_H = 45f

        /** A finger may land this many units outside a control. */
        private const val SLOP = 0.9f

        /** Largest unit in dp: a 9 dp unit makes the A button about 12 mm wide. */
        private const val MAX_UNIT_DP = 9f

        fun of(width: Float, height: Float, density: Float): PadStage =
            PadStage(width, height, minOf(width / BASE_W, height / BASE_H, MAX_UNIT_DP * density).coerceAtLeast(0.01f))
    }
}
