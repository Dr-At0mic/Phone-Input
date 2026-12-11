package app.phoneinput.desktop.share

import app.phoneinput.desktop.screen.H264Decoder
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ScreenEncoderTest {
    @Test
    fun encodesSomethingTheDecoderShows() = roundTrip(null)

    @Test
    fun softwareEncoderWorksToo() = roundTrip(listOf("libopenh264"))

    private fun roundTrip(only: List<String>?) {
        val w = 640
        val h = 360
        val pixels = IntArray(w * h) { i -> if ((i % w) < w / 2) 0xFF0000 else 0x0000FF } // red | blue
        var decoded: Triple<Int, Int, ByteArray>? = null
        val dec = H264Decoder { dw, dh, bgra -> decoded = Triple(dw, dh, bgra.copyOf()) }
        ScreenEncoder(w, h, w, h, fps = 30, bitrate = 2_000_000, only = only).use { enc ->
            println("ENCODER ${enc.encoderName}")
            var sawConfig = false
            for (n in 0 until 10) {
                for (f in enc.encode(pixels, keyFrame = n == 0)) {
                    f.config?.let { sawConfig = true; dec.decode(it, true, f.ptsUs) }
                    dec.decode(f.data, false, f.ptsUs)
                }
            }
            assertTrue(sawConfig, "no SPS/PPS")
        }
        dec.close()
        val (dw, dh, px) = assertNotNull(decoded, "nothing decoded")
        assertEquals(w to h, dw to dh)
        // Left is red, right is blue (BGRA order).
        val left = (h / 2 * w + w / 4) * 4
        val right = (h / 2 * w + 3 * w / 4) * 4
        assertTrue(px[left + 2].toInt() and 0xff > 200 && px[left].toInt() and 0xff < 60, "left not red")
        assertTrue(px[right].toInt() and 0xff > 200 && px[right + 2].toInt() and 0xff < 60, "right not blue")
    }

    @Test
    fun splitsSpsPpsFromAPacket() {
        val sps = byteArrayOf(0, 0, 0, 1, 0x67, 1, 2)
        val pps = byteArrayOf(0, 0, 0, 1, 0x68, 3)
        val idr = byteArrayOf(0, 0, 1, 0x65, 9, 9)
        val (config, rest) = ScreenEncoder.splitConfig(sps + pps + idr)
        assertContentEquals(sps + pps, config)
        assertContentEquals(idr, rest)
        assertEquals(1920 to 1080, ScreenEncoder.fit(2560, 1440, 1920))
    }
}
