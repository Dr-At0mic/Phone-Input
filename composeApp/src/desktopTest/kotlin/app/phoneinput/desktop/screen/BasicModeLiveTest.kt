package app.phoneinput.desktop.screen

import app.phoneinput.desktop.net.StreamServer
import app.phoneinput.desktop.net.UsbStatus
import app.phoneinput.desktop.share.PcShareServer
import app.phoneinput.protocol.ScreenWire
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Basic mode against a phone or emulator, by hand: the phone has "Always use Basic mode" on and
 * taps Screen › Show on computer, then Start on Android's recording prompt. The phone's own
 * encoder must deliver a picture over the encrypted screen port; then someone turns on "Phone
 * sound on the computer" and its audio must arrive. Skipped unless PHONEINPUT_BASIC_SERIAL is set.
 */
class BasicModeLiveTest {
    @Test
    fun phoneSendsItsOwnScreenAndSound() {
        val serial = System.getenv("PHONEINPUT_BASIC_SERIAL") ?: return
        val adb = System.getenv("PHONEINPUT_ADB") ?: "adb"
        val server = StreamServer(listenPort = 0, usbPort = 5825)
        server.bind()
        server.start()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        // No adb device here: the phone must choose Basic on its own.
        val controller = ScreenController(server, scope, usb = { UsbStatus(adb, emptyList()) }, adbPath = { adb })
        val share = PcShareServer(typeText = {}, tapKey = { _, _ -> }, onSource = { controller.openBasic(it) })
        share.bind()
        share.start()
        val audio = AtomicInteger()
        server.onScreenOffer = { id ->
            val name = server.snapshot.value.devices.firstOrNull { it.sessionId == id }?.name ?: "Phone"
            println("BASIC: the phone offers its screen; asking")
            controller.open(id, name)
        }
        server.onPhoneAudio = { _, _, _ -> audio.incrementAndGet() }
        try {
            for (port in listOf(5825, ScreenWire.SCREEN_PORT)) {
                ProcessBuilder(adb, "-s", serial, "reverse", "tcp:$port", "tcp:$port").start().waitFor()
            }
            println("BASIC: waiting for the phone to connect over USB")
            waitFor(90_000) { server.snapshot.value.devices.firstOrNull() }
            println("BASIC: tap Screen › Show on computer, then Start on the recording prompt")
            waitFor(120_000) {
                val ui = controller.ui.value
                if (ui?.phase == ScreenPhase.Failed || ui?.phase == ScreenPhase.Denied) error("Ended: ${ui.phase} ${ui.message}")
                controller.session?.frames?.image?.value
            }
            val ui = controller.ui.value!!
            println("BASIC: live, basic=${ui.basic} code=${ui.code} control=${ui.control}")
            assertTrue(ui.basic)
            assertTrue(ui.code.length == 6)
            // Control through the phone's Accessibility service: Home must leave PhoneInput.
            controller.input(app.phoneinput.protocol.ControlMsg.Button(app.phoneinput.protocol.PhoneButton.Home))
            Thread.sleep(2_000)
            val top = ProcessBuilder(adb, "-s", serial, "shell", "dumpsys", "activity", "activities").start()
                .inputStream.bufferedReader().readText().lineSequence().firstOrNull { "topResumedActivity" in it || "mResumedActivity" in it }.orEmpty()
            println("BASIC: after Home from here: ${top.trim()}")
            assertTrue("app.phoneinput" !in top, "Home didn't reach the phone")
            println("BASIC: turn on Phone sound on the computer")
            waitFor(120_000) { if (audio.get() > 50) true else null }
            println("BASIC: ${audio.get()} sound packets arrived; stop sharing on the phone")
            waitFor(120_000) { if (controller.ui.value == null) true else null }
            println("BASIC: stopped; done")
        } finally {
            controller.close()
            share.close()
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
