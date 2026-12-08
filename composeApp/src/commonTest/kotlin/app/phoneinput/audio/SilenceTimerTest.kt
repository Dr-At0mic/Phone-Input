package app.phoneinput.audio

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SilenceTimerTest {
    private val threshold = -38f

    /** Feeds [levels] as 10 ms frames starting at [startMs]; returns the time after the last one. */
    private fun SilenceTimer.feed(levels: List<Float>, startMs: Long = 0L): Long {
        var t = startMs
        for (db in levels) {
            push(db, threshold, t)
            t += 10
        }
        return t
    }

    @Test
    fun quietRoomCountsUp() {
        val rnd = Random(3)
        val timer = SilenceTimer()
        val end = timer.feed(List(3_000) { -55f + rnd.nextFloat() * 8f }) // 30 s of room noise
        assertTrue(timer.quietForMs(end) >= 29_990)
    }

    @Test
    fun talkingRestartsTheCount() {
        val timer = SilenceTimer()
        var t = timer.feed(List(2_000) { -55f }) // 20 s quiet
        t = timer.feed(List(40) { -25f }, t) // a short "yes" (400 ms)
        t = timer.feed(List(500) { -55f }, t) // 5 s quiet again
        assertTrue(timer.quietForMs(t) in 4_500..5_300, "quiet for ${timer.quietForMs(t)} ms")
    }

    @Test
    fun clicksDoNotKeepTheMicOn() {
        val timer = SilenceTimer()
        // Typing: a loud 30 ms click every 300 ms for 30 s.
        val end = timer.feed(List(3_000) { if (it % 30 < 3) -12f else -55f })
        assertTrue(timer.quietForMs(end) >= 29_990)
    }

    @Test
    fun resetStartsOver() {
        val timer = SilenceTimer()
        val t = timer.feed(List(1_000) { -55f })
        timer.reset()
        assertEquals(0L, timer.quietForMs(t))
        timer.push(-55f, threshold, t)
        assertEquals(500L, timer.quietForMs(t + 500))
    }
}
