package app.phoneinput.desktop.share

import app.phoneinput.desktop.net.StreamServer
import app.phoneinput.protocol.ScreenWire
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * This computer's screen on a phone or emulator running PhoneInput, by hand: a USB server and the
 * screen sharing server here, both `adb reverse`d. Someone opens Screen › See the computer's
 * screen on the phone; the test allows it (view only: nothing is clicked on this computer) and
 * waits until frames have been sent. Skipped unless PHONEINPUT_PC_VIEW_SERIAL is set.
 */
class PcViewerLiveTest {
    @Test
    fun phoneSeesThisScreen() {
        val serial = System.getenv("PHONEINPUT_PC_VIEW_SERIAL") ?: return
        val adb = System.getenv("PHONEINPUT_ADB") ?: "adb"
        val server = StreamServer(listenPort = 0, usbPort = 5825)
        server.bind()
        server.start()
        val share = PcShareServer(typeText = {}, tapKey = { _, _ -> }, onSource = { it.close() })
        share.bind()
        share.start()
        try {
            for (port in listOf(5825, ScreenWire.SCREEN_PORT)) {
                ProcessBuilder(adb, "-s", serial, "reverse", "tcp:$port", "tcp:$port").start().waitFor()
            }
            println("PCVIEW: waiting for the phone to connect over USB")
            waitFor(90_000) { server.snapshot.value.devices.firstOrNull() }
            println("PCVIEW: open Screen › See the computer's screen on the phone")
            val request = waitFor(120_000) { share.requests.value.firstOrNull() }
            println("PCVIEW: ${request.phoneName} asks, code ${request.code}; allowing view only")
            share.answer(request.id, allow = true, control = false, display = 0)
            val session = waitFor(20_000) { share.sessions.value.firstOrNull()?.takeIf { it.fps > 0 } }
            println("PCVIEW: live on the phone via ${session.encoder} at ${session.fps} fps")
            assertTrue(session.fps > 0)
            println("PCVIEW: close the viewer on the phone")
            waitFor(120_000) { if (share.sessions.value.isEmpty()) true else null }
            println("PCVIEW: the phone closed it; done")
        } finally {
            share.close()
            server.close()
        }
    }

    private fun <T : Any> waitFor(ms: Long, get: () -> T?): T {
        val until = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < until) {
            get()?.let { return it }
            Thread.sleep(200)
        }
        error("Timed out")
    }
}
