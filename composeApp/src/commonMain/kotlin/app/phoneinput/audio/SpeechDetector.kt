package app.phoneinput.audio

import kotlin.math.roundToInt

/**
 * Tells talking apart from room noise and short sounds while the mic is muted.
 *
 * Fed one level per 10 ms frame. It reports speech once at least [neededFrames] of the last
 * [windowFrames] frames were louder than the threshold: talking keeps the level up with short gaps
 * between words, while a click, a tap or a door is over in a few frames and never fills the window.
 * Steady noise (fan, air conditioning) stays below a threshold measured in the room.
 */
class SpeechDetector(
    private val windowFrames: Int = 80,
    private val neededFrames: Int = 40,
) {
    private val loud = BooleanArray(windowFrames)
    private var index = 0
    private var count = 0

    /** Adds one frame's level; true while the last [windowFrames] frames look like talking. */
    fun push(levelDb: Float, thresholdDb: Float): Boolean {
        val isLoud = levelDb >= thresholdDb
        if (loud[index]) count--
        loud[index] = isLoud
        if (isLoud) count++
        index = (index + 1) % windowFrames
        return count >= neededFrames
    }

    fun reset() {
        loud.fill(false)
        index = 0
        count = 0
    }
}

/** What a room measurement found, in dBFS. [speechDb] is null when only the quiet part was measured. */
data class RoomMeasurement(val noiseDb: Float, val speechDb: Float?, val thresholdDb: Float) {
    /** How far the voice is above the room; under [WEAK_MARGIN_DB] the reminder can't be reliable. */
    val marginDb: Float? get() = speechDb?.let { it - noiseDb }
    val weak: Boolean get() = marginDb?.let { it < WEAK_MARGIN_DB } ?: false

    companion object {
        const val WEAK_MARGIN_DB = 8f
    }
}

/** The level counted as talking while muted, and how it is set from a measurement of the room. */
object SpeechThreshold {
    const val DEFAULT_DB = -38f
    const val MIN_DB = -55f
    const val MAX_DB = -15f

    /** Without a voice sample, the threshold sits this far above the room. */
    private const val NOISE_ONLY_MARGIN_DB = 10f

    /** Never closer to the room than this, so steady noise can't trigger it. */
    private const val MIN_ABOVE_NOISE_DB = 4f

    /**
     * [quiet] are frame levels with the room silent, [speech] (optional) frame levels while the
     * user talks normally. The room counts as its 90th percentile (a little hum or a car outside
     * counts), the voice as its 70th (talking has pauses). The threshold goes 40% of the way from
     * the room up to the voice, so quiet talking still counts and the room never does.
     */
    fun measure(quiet: List<Float>, speech: List<Float>? = null): RoomMeasurement {
        val noise = percentile(quiet, 0.9f)
        val voice = speech?.takeIf { it.isNotEmpty() }?.let { percentile(it, 0.7f) }
        val raw = if (voice != null && voice > noise) {
            maxOf(noise + (voice - noise) * 0.4f, noise + MIN_ABOVE_NOISE_DB)
        } else {
            noise + NOISE_ONLY_MARGIN_DB
        }
        return RoomMeasurement(noise, voice, raw.coerceIn(MIN_DB, MAX_DB).roundToInt().toFloat())
    }

    fun percentile(values: List<Float>, p: Float): Float {
        if (values.isEmpty()) return AudioLevels.FLOOR_DB
        val sorted = values.sorted()
        return sorted[((sorted.size - 1) * p).roundToInt().coerceIn(0, sorted.size - 1)]
    }
}
