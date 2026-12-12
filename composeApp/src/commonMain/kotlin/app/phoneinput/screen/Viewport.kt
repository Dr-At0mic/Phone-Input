package app.phoneinput.screen

import kotlin.math.max
import kotlin.math.min

/**
 * What part of a picture ([videoW]×[videoH]) is visible in a box ([boxW]×[boxH]): [zoom] 1 fits the
 * whole picture; more magnifies it around ([centerX], [centerY]), a picture position. Immutable;
 * every change returns a new one that never shows past the picture's edges.
 */
data class Viewport(
    val boxW: Float = 1f,
    val boxH: Float = 1f,
    val videoW: Float = 1f,
    val videoH: Float = 1f,
    val zoom: Float = 1f,
    val centerX: Float = 0.5f,
    val centerY: Float = 0.5f,
) {
    /** Box pixels per picture pixel with the whole picture visible. */
    val fit: Float get() = min(boxW / videoW, boxH / videoH)

    /** Box pixels per picture pixel now. */
    val scale: Float get() = fit * zoom
    val zoomed: Boolean get() = zoom > 1.01f

    /** Visible size in picture pixels (at most the picture). */
    val visibleW: Float get() = min(videoW, boxW / scale)
    val visibleH: Float get() = min(videoH, boxH / scale)

    fun toVideoX(x: Float): Float = (centerX + (x - boxW / 2) / scale).coerceIn(0f, max(0f, videoW - 1))
    fun toVideoY(y: Float): Float = (centerY + (y - boxH / 2) / scale).coerceIn(0f, max(0f, videoH - 1))
    fun toBoxX(x: Float): Float = boxW / 2 + (x - centerX) * scale
    fun toBoxY(y: Float): Float = boxH / 2 + (y - centerY) * scale

    /** Another box or picture size: keeps the zoom and the relative position. */
    fun resized(newBoxW: Float, newBoxH: Float, newVideoW: Float, newVideoH: Float): Viewport = Viewport(
        max(1f, newBoxW), max(1f, newBoxH), max(1f, newVideoW), max(1f, newVideoH), zoom,
        centerX / videoW * max(1f, newVideoW), centerY / videoH * max(1f, newVideoH),
    ).clamped()

    /** Magnifies by [factor], keeping what is under ([x], [y]) (box pixels) in place. */
    fun zoomBy(factor: Float, x: Float = boxW / 2, y: Float = boxH / 2): Viewport {
        val z = (zoom * factor).coerceIn(1f, MAX_ZOOM)
        val vx = centerX + (x - boxW / 2) / scale
        val vy = centerY + (y - boxH / 2) / scale
        val s = fit * z
        return copy(zoom = z, centerX = vx - (x - boxW / 2) / s, centerY = vy - (y - boxH / 2) / s).clamped()
    }

    /** Moves the picture with the finger, in box pixels. */
    fun panBy(dx: Float, dy: Float): Viewport = copy(centerX = centerX - dx / scale, centerY = centerY - dy / scale).clamped()

    fun centeredOn(x: Float, y: Float): Viewport = copy(centerX = x, centerY = y).clamped()

    /** Fills the box with the area between two box positions (any two opposite corners). */
    fun zoomTo(x1: Float, y1: Float, x2: Float, y2: Float): Viewport {
        val l = toVideoX(min(x1, x2))
        val r = toVideoX(max(x1, x2))
        val t = toVideoY(min(y1, y2))
        val b = toVideoY(max(y1, y2))
        val z = min(boxW / max(1f, r - l), boxH / max(1f, b - t)) / fit
        return copy(zoom = z.coerceIn(1f, MAX_ZOOM), centerX = (l + r) / 2, centerY = (t + b) / 2).clamped()
    }

    fun reset(): Viewport = copy(zoom = 1f).clamped()

    /** Scrolls just enough to keep a picture position away from the edges (touchpad pointer). */
    fun following(x: Float, y: Float): Viewport {
        val mx = visibleW * EDGE / 2
        val my = visibleH * EDGE / 2
        val left = x - visibleW / 2 + mx
        val top = y - visibleH / 2 + my
        return copy(
            centerX = centerX.coerceIn(min(left, x + visibleW / 2 - mx), max(left, x + visibleW / 2 - mx)),
            centerY = centerY.coerceIn(min(top, y + visibleH / 2 - my), max(top, y + visibleH / 2 - my)),
        ).clamped()
    }

    private fun clamped(): Viewport = copy(
        centerX = centerX.coerceIn(visibleW / 2, videoW - visibleW / 2),
        centerY = centerY.coerceIn(visibleH / 2, videoH - visibleH / 2),
    )

    companion object {
        const val MAX_ZOOM = 6f
        private const val EDGE = 0.3f
    }
}
