package app.phoneinput.audio

import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SpeechDetectorTest {
    private val threshold = -38f

    /** Feeds [levels] and says whether it ever reported talking. */
    private fun SpeechDetector.anyTalk(levels: List<Float>): Boolean = levels.map { push(it, threshold) }.any { it }

    @Test
    fun steadyRoomNoiseIsNotTalking() {
        val rnd = Random(1)
        assertFalse(SpeechDetector().anyTalk(List(1000) { -50f + rnd.nextFloat() * 6f }))
    }

    @Test
    fun clicksAndShortKnocksAreNotTalking() {
        // A loud 30 ms click every 300 ms, and a 250 ms door bang.
        val clicks = List(600) { if (it % 30 < 3) -12f else -55f }
        val bang = List(25) { -8f } + List(200) { -55f }
        val d = SpeechDetector()
        assertFalse(d.anyTalk(clicks))
        assertFalse(d.anyTalk(bang))
    }

    @Test
    fun talkingWithPausesBetweenWordsIsTalking() {
        // Syllables: 180 ms loud, 70 ms gap, for 1.5 s.
        val speech = List(150) { if (it % 25 < 18) -26f else -52f }
        val d = SpeechDetector()
        val first = speech.indexOfFirst { d.push(it, threshold) }
        assertTrue(first in 40..80, "detected after ${first * 10} ms")
    }

    @Test
    fun resetForgetsEarlierSound() {
        val d = SpeechDetector()
        repeat(39) { d.push(-20f, threshold) }
        d.reset()
        assertFalse(d.push(-20f, threshold))
    }

    @Test
    fun measuredLevelSitsBetweenRoomAndVoice() {
        val rnd = Random(2)
        val room = List(500) { -52f + rnd.nextFloat() * 4f }
        val voice = List(500) { if (it % 25 < 18) -24f + rnd.nextFloat() * 4f else -50f }
        val m = SpeechThreshold.measure(room, voice)
        assertTrue(m.thresholdDb > m.noiseDb + 4f && m.thresholdDb < m.speechDb!!, "$m")
        assertFalse(m.weak)
        // The measured level separates them in the detector too.
        assertFalse(SpeechDetector().anyTalkAt(room, m.thresholdDb))
        assertTrue(SpeechDetector().anyTalkAt(voice, m.thresholdDb))
    }

    @Test
    fun noisyRoomWithQuietVoiceIsFlaggedWeak() {
        val m = SpeechThreshold.measure(List(100) { -30f }, List(100) { -26f })
        assertTrue(m.weak)
        assertEquals(-26f, m.thresholdDb) // at least 4 dB above the room
    }

    @Test
    fun quietOnlyMeasurementAndLimits() {
        assertEquals(-40f, SpeechThreshold.measure(List(100) { -50f }).thresholdDb)
        assertEquals(SpeechThreshold.MIN_DB, SpeechThreshold.measure(List(100) { AudioLevels.FLOOR_DB }, List(100) { -58f }).thresholdDb)
        assertEquals(SpeechThreshold.MAX_DB, SpeechThreshold.measure(List(100) { -10f }).thresholdDb)
    }

    @Test
    fun synthesizedVoiceAfterNoiseSuppressionStillCounts() {
        // A 4 Hz syllable rhythm on a 160 Hz voice with harmonics, over faint hiss, through the real suppressor.
        val rnd = Random(3)
        val ns = SpectralNoiseSuppressor(480)
        val d = SpeechDetector()
        var talk = false
        for (f in 0 until 300) {
            val frame = ShortArray(480) { i ->
                val t = (f * 480 + i) / 48_000.0
                val env = if (f >= 100) maxOf(0.0, sin(2 * PI * 4 * t)) else 0.0
                val v = env * 0.25 * (sin(2 * PI * 160 * t) + 0.5 * sin(2 * PI * 320 * t) + 0.3 * sin(2 * PI * 480 * t))
                ((v + (rnd.nextDouble() - 0.5) * 0.004) * 32767).toInt().toShort()
            }
            ns.process(frame, NoiseSuppression.High)
            val on = d.push(AudioLevels.rmsDbfs(frame), threshold)
            if (f < 100) assertFalse(on, "hiss counted as talking at frame $f")
            talk = talk || on
        }
        assertTrue(talk)
    }

    private fun SpeechDetector.anyTalkAt(levels: List<Float>, t: Float) = levels.map { push(it, t) }.any { it }
}
