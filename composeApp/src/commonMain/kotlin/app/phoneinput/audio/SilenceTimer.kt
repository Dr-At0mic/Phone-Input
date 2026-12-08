package app.phoneinput.audio

/**
 * Measures how long the room has been quiet, for "Mute automatically".
 *
 * Fed one level per 10 ms frame while unmuted. Any talking restarts the count: [detector] needs
 * only a short run of loud frames (by default 100 ms within 300 ms), so even a short "yes" counts,
 * while single clicks and taps don't keep the mic on.
 */
class SilenceTimer(
    private val detector: SpeechDetector = SpeechDetector(windowFrames = 30, neededFrames = 10),
) {
    private var quietSinceMs = NOT_STARTED

    /** Adds one frame heard at [nowMs]; returns when the current quiet began ([nowMs] while talking). */
    fun push(levelDb: Float, thresholdDb: Float, nowMs: Long): Long {
        val talking = detector.push(levelDb, thresholdDb)
        if (talking || quietSinceMs == NOT_STARTED) quietSinceMs = nowMs
        return quietSinceMs
    }

    /** How long it has been quiet at [nowMs], 0 before the first frame. */
    fun quietForMs(nowMs: Long): Long = if (quietSinceMs == NOT_STARTED) 0L else nowMs - quietSinceMs

    fun reset() {
        detector.reset()
        quietSinceMs = NOT_STARTED
    }

    private companion object {
        const val NOT_STARTED = Long.MIN_VALUE
    }
}
