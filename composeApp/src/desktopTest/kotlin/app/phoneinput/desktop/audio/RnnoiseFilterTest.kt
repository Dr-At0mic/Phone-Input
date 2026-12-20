package app.phoneinput.desktop.audio

import app.phoneinput.audio.AudioLevels
import app.phoneinput.protocol.PhoneInputProtocol
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class RnnoiseFilterTest {
    @Test
    fun removesSteadyNoiseAndKeepsFrameSize() {
        val filter = assertNotNull(RnnoiseFilter.open(), "FFmpeg's arnndn filter and the bundled model should load")
        filter.use {
            val rnd = Random(1)
            var inDb = 0f
            var outDb = 0f
            repeat(300) { i -> // 3 s of white noise at about -20 dBFS
                val frame = ShortArray(PhoneInputProtocol.FRAME_SAMPLES) { (rnd.nextFloat() * 2 - 1).times(5_000).toInt().toShort() }
                val out = it.process(frame)
                assertEquals(frame.size, out.size)
                if (i >= 200) { // after the model has settled
                    inDb += AudioLevels.rmsDbfs(frame)
                    outDb += AudioLevels.rmsDbfs(out)
                }
            }
            val drop = (inDb - outDb) / 100
            assertTrue(drop > 10f, "noise should drop by more than 10 dB, dropped $drop dB")
        }
    }

    @Test
    fun passesOddSizedFramesThrough() {
        RnnoiseFilter.open()?.use {
            val odd = ShortArray(100) { 7 }
            assertTrue(it.process(odd) === odd)
        }
    }
}
