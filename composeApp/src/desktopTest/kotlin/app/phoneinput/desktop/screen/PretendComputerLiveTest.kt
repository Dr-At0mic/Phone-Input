package app.phoneinput.desktop.screen

import app.phoneinput.desktop.net.StreamServer
import app.phoneinput.desktop.net.UsbDevice
import app.phoneinput.desktop.net.UsbStatus
import app.phoneinput.desktop.share.PcShareServer
import app.phoneinput.desktop.share.ScreenEncoder
import app.phoneinput.protocol.ControlMsg
import app.phoneinput.protocol.ScreenFrameReader
import app.phoneinput.protocol.ScreenWire
import app.phoneinput.protocol.ServerMsg
import app.phoneinput.secure.SecureChannel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import java.awt.Color
import java.awt.Font
import java.awt.image.BufferedImage
import java.awt.image.DataBufferInt
import java.io.File
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.math.roundToInt
import kotlin.test.Test

/**
 * A pretend computer for a phone or emulator, by hand: the phone connects over `adb reverse` (other
 * ports here, so an installed PhoneInput keeps running) and sees a drawn desktop with a long list
 * and window buttons. Its clicks, drags and scrolls are drawn and logged, never applied to this
 * computer. The phone's own screen and sound work too. Skipped unless PHONEINPUT_PRETEND_SERIAL is
 * set; PHONEINPUT_PRETEND_DIR takes `log.txt` and one command per line in `cmd.txt`: adb on|off,
 * ask, full, tap <x> <y> (of 1000), home, stop, quit.
 */
class PretendComputerLiveTest {
    private val dir by lazy { File(System.getenv("PHONEINPUT_PRETEND_DIR") ?: "build/pretend").apply { mkdirs() } }
    private val log by lazy { File(dir, "log.txt").apply { writeText("") } }

    private fun log(s: String) = synchronized(this) { log.appendText("${System.currentTimeMillis() % 1_000_000} $s\n") }

    @Test
    fun pretendComputer() {
        val serial = System.getenv("PHONEINPUT_PRETEND_SERIAL") ?: return
        val adb = System.getenv("PHONEINPUT_ADB") ?: "adb"
        val server = StreamServer(listenPort = 0, usbPort = USB)
        server.bind()
        server.start()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val model = ProcessBuilder(adb, "-s", serial, "shell", "getprop", "ro.product.model").start().inputStream.bufferedReader().readText().trim()
        var adbOn = false
        val controller = ScreenController(
            server, scope,
            usb = { UsbStatus(adb, if (adbOn) listOf(UsbDevice(serial, model, UsbDevice.State.Ready)) else emptyList()) },
            adbPath = { adb },
        )
        val audio = AtomicInteger()
        server.onPhoneAudio = { _, _, _ -> audio.incrementAndGet() }
        server.onScreenOffer = { id -> controller.open(id, server.snapshot.value.devices.firstOrNull { it.sessionId == id }?.name ?: "Phone") }
        val screens = ServerSocket(SCREEN)
        thread(isDaemon = true) { while (true) runCatching { screens.accept() }.getOrNull()?.let { s -> thread(isDaemon = true) { runCatching { serve(s, controller) }.onFailure { log("screen link: $it") } } } ?: break }
        ProcessBuilder(adb, "-s", serial, "reverse", "tcp:5825", "tcp:$USB").start().waitFor()
        ProcessBuilder(adb, "-s", serial, "reverse", "tcp:${ScreenWire.SCREEN_PORT}", "tcp:$SCREEN").start().waitFor()
        log("ready")
        val cmds = File(dir, "cmd.txt").apply { writeText("") }
        var done = 0
        var lastUi = ""
        var lastAudio = 0
        val until = System.currentTimeMillis() + 60 * 60_000L
        try {
            while (System.currentTimeMillis() < until) {
                val lines = cmds.readLines().filter { it.isNotBlank() }
                for (l in lines.drop(done)) {
                    done++
                    log("> $l")
                    val p = l.trim().split(' ')
                    when (p[0]) {
                        "adb" -> adbOn = p[1] == "on"
                        "ask" -> server.snapshot.value.devices.firstOrNull()?.let { controller.open(it.sessionId, it.name) }
                        "full" -> controller.useFullControl()
                        "home" -> controller.input(ControlMsg.Button(app.phoneinput.protocol.PhoneButton.Home))
                        "tap" -> controller.session?.let { s ->
                            val x = p[1].toInt() * s.videoWidth / 1000
                            val y = p[2].toInt() * s.videoHeight / 1000
                            controller.input(ControlMsg.Touch(ScreenWire.TOUCH_DOWN, x, y, s.videoWidth, s.videoHeight))
                            controller.input(ControlMsg.Touch(ScreenWire.TOUCH_UP, x, y, s.videoWidth, s.videoHeight))
                        }
                        "stop" -> controller.close()
                        "quit" -> return
                    }
                }
                val ui = controller.ui.value?.let { "${it.phase} basic=${it.basic} control=${it.control} ready=${it.controlReady} ${it.message}" } ?: "no phone screen"
                if (ui != lastUi) log("ui: $ui")
                lastUi = ui
                val a = audio.get()
                if (a - lastAudio > 0) log("sound: +${a - lastAudio} packets")
                lastAudio = a
                Thread.sleep(500)
            }
        } finally {
            controller.close()
            scope.cancel()
            screens.close()
            server.close()
        }
    }

    private fun serve(socket: Socket, controller: ScreenController) {
        socket.tcpNoDelay = true
        val ch = SecureChannel.handshake(socket.getInputStream(), socket.getOutputStream(), initiator = false)
        val reader = ScreenFrameReader()
        val buf = ByteArray(16 * 1024)
        val first = reader.feed(buf, 0, ch.input.read(buf)).first()
        val hello = ControlMsg.decode(first.first, first.second)
        if (hello is ControlMsg.SourceHello) {
            controller.openBasic(PcShareServer.SourceConnection(socket, ch, hello))
            return
        }
        log("viewer connected")
        val page = Page()
        fun send(m: ServerMsg) = synchronized(ch) { ch.output.write(m.encode()); ch.output.flush() }
        send(ServerMsg.Hello(ScreenWire.VERSION, "Pretend", 0))
        send(ServerMsg.State(control = true, paused = false))
        send(ServerMsg.Displays(listOf(ServerMsg.Display(W, H, "Pretend")), 0))
        send(ServerMsg.VideoSize(W, H, W, H))
        thread(isDaemon = true) {
            runCatching {
                while (true) {
                    val n = ch.input.read(buf)
                    if (n < 0) break
                    for ((t, p) in reader.feed(buf, 0, n)) ControlMsg.decode(t, p)?.let { log("in: ${page.apply(it)}") }
                }
            }
            runCatching { socket.close() }
        }
        val img = BufferedImage(W, H, BufferedImage.TYPE_INT_RGB)
        ScreenEncoder(W, H, W, H, 30, 6_000_000).use { enc ->
            var i = 0
            while (!socket.isClosed) {
                page.draw(img)
                if (i++ % 150 == 0) log("sent $i pictures via ${enc.encoderName}")
                for (f in enc.encode((img.raster.dataBuffer as DataBufferInt).data, page.keyFrame.also { page.keyFrame = false })) {
                    f.config?.let { send(ServerMsg.Frame(ScreenWire.FLAG_CONFIG, f.ptsUs, it)) }
                    if (f.data.isNotEmpty()) send(ServerMsg.Frame(if (f.keyFrame) ScreenWire.FLAG_KEY_FRAME else 0, f.ptsUs, f.data))
                }
                Thread.sleep(25)
            }
        }
        log("viewer left")
    }

    /** The drawn desktop: a maximised window with a list, and minimise / maximise / close at the top right. */
    private class Page {
        private var scroll = 0f
        private var mark = intArrayOf(W / 2, H / 2)
        private var text = "nothing yet"
        @Volatile var keyFrame = true

        fun apply(m: ControlMsg): String {
            text = when (m) {
                ControlMsg.KeyFrame -> "key frame".also { keyFrame = true }
                is ControlMsg.Click -> {
                    mark = intArrayOf(m.x, m.y)
                    val what = if (m.y < BAR && m.x > W - 3 * BTN) listOf("MINIMISE", "MAXIMISE", "CLOSE")[(m.x - (W - 3 * BTN)) / BTN] else "row ${((m.y - BAR + scroll) / ROW).toInt()}"
                    "click button=${m.button} at ${m.x},${m.y} on $what"
                }
                is ControlMsg.Touch -> {
                    mark = intArrayOf(m.x, m.y)
                    "touch ${m.action} at ${m.x},${m.y}"
                }
                is ControlMsg.Scroll -> {
                    mark = intArrayOf(m.x, m.y)
                    scroll = (scroll - m.v * 100).coerceAtLeast(0f)
                    "scroll h=${(m.h * 1000).roundToInt()} v=${(m.v * 1000).roundToInt()} at ${m.x},${m.y} -> ${scroll.roundToInt()}"
                }
                else -> m.toString()
            }
            return text
        }

        fun draw(img: BufferedImage) {
            val g = img.createGraphics()
            g.color = Color(0xF4F5F7)
            g.fillRect(0, 0, W, H)
            g.font = Font("SansSerif", Font.PLAIN, 22)
            val first = (scroll / ROW).toInt()
            for (r in first..first + H / ROW + 1) {
                val y = BAR + (r * ROW - scroll).roundToInt()
                g.color = if (r % 2 == 0) Color.WHITE else Color(0xE8EBF0)
                g.fillRect(0, y, W, ROW)
                g.color = Color(0x22262E)
                g.drawString("Row $r    The quick brown fox jumps over the lazy dog", 40, y + 32)
            }
            g.color = Color(0x2B3140)
            g.fillRect(0, 0, W, BAR)
            g.color = Color.WHITE
            g.drawString(text, 20, 30)
            listOf("_", "□", "X").forEachIndexed { i, s ->
                g.color = if (i == 2) Color(0xC42B1C) else Color(0x2B3140)
                g.fillRect(W - (3 - i) * BTN, 0, BTN, BAR)
                g.color = Color.WHITE
                g.drawString(s, W - (3 - i) * BTN + 18, 30)
            }
            g.color = Color.RED
            g.drawOval(mark[0] - 12, mark[1] - 12, 24, 24)
            g.dispose()
        }
    }

    private companion object {
        const val USB = 15825
        const val SCREEN = 15826
        const val W = 1920
        const val H = 1080
        const val BAR = 44
        const val BTN = 48
        const val ROW = 48
    }
}
