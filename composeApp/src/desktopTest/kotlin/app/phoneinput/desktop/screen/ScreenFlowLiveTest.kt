package app.phoneinput.desktop.screen

import app.phoneinput.desktop.net.StreamServer
import app.phoneinput.desktop.net.UsbDevice
import app.phoneinput.desktop.net.UsbStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/**
 * The whole flow against a phone or emulator running PhoneInput, by hand: a USB server here, the
 * phone connects to it over `adb reverse`, the test asks for the screen, someone taps Allow on the
 * phone, and the picture must arrive. Skipped unless PHONEINPUT_SCREEN_FLOW_SERIAL is set.
 */
class ScreenFlowLiveTest {
    @Test
    fun askAllowAndShow() {
        val serial = System.getenv("PHONEINPUT_SCREEN_FLOW_SERIAL") ?: return
        val adb = System.getenv("PHONEINPUT_ADB") ?: "adb"
        val usbPort = 5825
        val server = StreamServer(listenPort = 0, usbPort = usbPort)
        server.bind()
        server.start()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val model = ProcessBuilder(adb, "-s", serial, "shell", "getprop", "ro.product.model").start().inputStream.bufferedReader().readText().trim()
        val controller = ScreenController(
            server, scope,
            usb = { UsbStatus(adb, listOf(UsbDevice(serial, model, UsbDevice.State.Ready))) },
            adbPath = { adb },
        )
        try {
            ProcessBuilder(adb, "-s", serial, "reverse", "tcp:$usbPort", "tcp:$usbPort").start().waitFor()
            println("FLOW: waiting for the phone to connect over USB")
            val device = waitFor(90_000) { server.snapshot.value.devices.firstOrNull() }
            println("FLOW: connected ${device.name} (session ${device.sessionId}); asking for the screen")
            controller.open(device.sessionId, device.name)
            println("FLOW: tap Allow on the phone")
            waitFor(90_000) {
                val ui = controller.ui.value
                if (ui?.phase == ScreenPhase.Failed || ui?.phase == ScreenPhase.Denied) error("Ended: ${ui.phase} ${ui.message}")
                controller.session?.frames?.image?.value
            }
            val ui = assertNotNull(controller.ui.value)
            assertEquals(ScreenPhase.Live, waitFor(10_000) { controller.ui.value?.phase?.takeIf { it == ScreenPhase.Live } })
            println("FLOW: live, ${ui.model} control=${ui.control}; waiting for Stop on the phone")
            waitFor(90_000) { if (controller.ui.value == null) true else null }
            println("FLOW: the phone stopped sharing; done")
        } finally {
            controller.close()
            scope.cancel()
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
