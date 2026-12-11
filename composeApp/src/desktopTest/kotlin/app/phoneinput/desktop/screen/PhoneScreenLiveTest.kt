package app.phoneinput.desktop.screen

import androidx.compose.ui.graphics.toPixelMap
import app.phoneinput.protocol.ControlMsg
import app.phoneinput.protocol.PhoneButton
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * End to end against a real phone or emulator with PhoneInput installed. Skipped unless
 * PHONEINPUT_SCREEN_SERIAL names an adb device (and PHONEINPUT_ADB the adb to use, else "adb").
 */
class PhoneScreenLiveTest {
    @Test
    fun showsThePhoneScreenAndPressesHome() {
        val serial = System.getenv("PHONEINPUT_SCREEN_SERIAL") ?: return
        val adb = System.getenv("PHONEINPUT_ADB") ?: "adb"
        val session = PhoneScreenSession(adb, serial, maxSize = 1280, bitrate = 4_000_000)
        session.start()
        try {
            val deadline = System.currentTimeMillis() + 20_000
            while (session.frames.image.value == null && System.currentTimeMillis() < deadline) {
                val stage = session.state.value.stage
                if (stage is ScreenStage.Failed) error("Session failed: ${stage.message}")
                Thread.sleep(100)
            }
            val image = assertNotNull(session.frames.image.value, "no picture within 20 s")
            val st = session.state.value
            assertEquals(ScreenStage.Live, st.stage)
            assertEquals(st.videoWidth, image.width)
            assertEquals(st.videoHeight, image.height)
            assertTrue(st.model.isNotEmpty())
            // The picture isn't blank: some pixels differ from the first one.
            val px = image.toPixelMap()
            val first = px[0, 0]
            val varied = (0 until image.height step 37).any { y -> (0 until image.width step 23).any { x -> px[x, y] != first } }
            assertTrue(varied, "picture is a single colour")
            session.send(ControlMsg.Button(PhoneButton.Home))
            Thread.sleep(500)
            println("Phone screen OK: ${st.model} ${st.videoWidth}x${st.videoHeight}")
        } finally {
            session.close()
        }
    }
}
