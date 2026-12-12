package app.phoneinput.desktop.share

import app.phoneinput.desktop.Log
import app.phoneinput.protocol.ControlMsg
import app.phoneinput.protocol.MouseButton
import app.phoneinput.protocol.ScreenFrameReader
import app.phoneinput.protocol.ScreenWire
import app.phoneinput.protocol.ServerMsg
import app.phoneinput.secure.SecureChannel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.awt.GraphicsDevice
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import java.awt.Robot
import java.awt.event.InputEvent
import java.awt.image.BufferedImage
import java.awt.image.DataBufferInt
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.math.roundToInt

/** A phone asking to see this computer's screen; the user answers in the main window. */
data class ShareRequest(val id: Int, val phoneName: String, val code: String, val wantsControl: Boolean)

/** A phone that sees this computer's screen. */
data class ShareSession(
    val id: Int,
    val phoneName: String,
    val control: Boolean,
    val paused: Boolean,
    val display: Int,
    val encoder: String = "",
    val fps: Int = 0,
)

/** The computer's displays, as offered to the phone and in the main window. */
data class DisplayChoice(val index: Int, val name: String, val width: Int, val height: Int)

/**
 * This computer's screen on a phone ("PC screen on the phone"): listens on [ScreenWire.SCREEN_PORT]
 * (Wi-Fi, and USB through `adb reverse`), encrypts every connection ([SecureChannel]), asks the user
 * before showing anything, then streams a display as H.264 and applies the phone's taps, scrolls and
 * typing when control is allowed.
 *
 * A phone in Basic mode connects to the same port to send *its* screen; [onSource] takes those.
 */
class PcShareServer(
    private val port: Int = ScreenWire.SCREEN_PORT,
    /** Types text and presses keys the way the phone's keyboard already does. */
    private val typeText: (String) -> Unit,
    private val tapKey: (code: Int, mods: Int) -> Unit,
    /** Turns the wheel by 1/120 notches (v > 0 up, h > 0 right); false if this computer can't, then whole notches are used. */
    private val scrollWheel: (h: Int, v: Int) -> Boolean = { _, _ -> false },
    private val onSource: (SourceConnection) -> Unit = { it.close() },
) : AutoCloseable {
    private val _requests = MutableStateFlow<List<ShareRequest>>(emptyList())
    val requests: StateFlow<List<ShareRequest>> = _requests.asStateFlow()
    private val _sessions = MutableStateFlow<List<ShareSession>>(emptyList())
    val sessions: StateFlow<List<ShareSession>> = _sessions.asStateFlow()

    private var server: ServerSocket? = null
    @Volatile private var closed = false
    private val ids = AtomicInteger(1)
    private val pending = HashMap<Int, PendingAnswer>()
    private val live = HashMap<Int, Streamer>()

    private class PendingAnswer {
        val lock = Object()
        var answer: Triple<Boolean, Boolean, Int>? = null // allow, control, display
    }

    /** A Basic-mode phone, after the handshake and its hello. */
    class SourceConnection(val socket: Socket, val channel: SecureChannel, val hello: ControlMsg.SourceHello) : AutoCloseable {
        override fun close() {
            runCatching { socket.close() }
        }
    }

    val displays: List<DisplayChoice>
        get() = screens().mapIndexed { i, d ->
            val m = d.displayMode
            DisplayChoice(i, if (i == 0) "Main display" else "Display ${i + 1}", m.width, m.height)
        }

    private fun screens(): List<GraphicsDevice> = runCatching {
        val env = GraphicsEnvironment.getLocalGraphicsEnvironment()
        val def = env.defaultScreenDevice
        listOf(def) + env.screenDevices.filter { it != def }
    }.getOrDefault(emptyList())

    fun bind() {
        server = ServerSocket().apply {
            reuseAddress = true
            bind(InetSocketAddress(port))
        }
    }

    fun start() {
        val s = server ?: return
        thread(name = "pm-share-accept", isDaemon = true) {
            while (!closed) {
                val c = try {
                    s.accept()
                } catch (_: IOException) {
                    break
                }
                thread(name = "pm-share-conn", isDaemon = true) { handle(c) }
            }
        }
    }

    private fun handle(socket: Socket) {
        var handedOff = false
        try {
            socket.tcpNoDelay = true
            socket.soTimeout = 15_000
            val ch = SecureChannel.handshake(socket.getInputStream(), socket.getOutputStream(), initiator = false)
            val reader = ScreenFrameReader()
            val first = readOne(ch.input, reader) ?: return
            when (val hello = ControlMsg.decode(first.first, first.second)) {
                is ControlMsg.ViewHello -> viewer(socket, ch, reader, hello)
                is ControlMsg.SourceHello -> {
                    socket.soTimeout = 0
                    handedOff = true
                    onSource(SourceConnection(socket, ch, hello))
                }
                else -> Log.w("Screen connection from ${socket.inetAddress.hostAddress}: unexpected first message")
            }
        } catch (e: Exception) {
            // A socket we closed ourselves (Stop, or the phone left) isn't worth a warning.
            if (!closed && !socket.isClosed) Log.w("Screen connection from ${socket.inetAddress?.hostAddress} ended: ${e.message}")
        } finally {
            if (!handedOff) runCatching { socket.close() }
        }
    }

    private fun viewer(socket: Socket, ch: SecureChannel, reader: ScreenFrameReader, hello: ControlMsg.ViewHello) {
        val id = ids.getAndIncrement()
        val name = hello.name.ifBlank { "A phone" }.take(60)
        Log.i("$name (${socket.inetAddress.hostAddress}) asks to see this screen, code ${ch.code}")
        val wait = PendingAnswer()
        synchronized(pending) { pending[id] = wait }
        _requests.update { it + ShareRequest(id, name, ch.code, hello.control) }
        // Wait for the user (up to 2 minutes), noticing if the phone gives up.
        socket.soTimeout = 250
        val until = System.currentTimeMillis() + 120_000
        var answer: Triple<Boolean, Boolean, Int>? = null
        try {
            while (answer == null && System.currentTimeMillis() < until && !closed) {
                synchronized(wait.lock) {
                    if (wait.answer == null) wait.lock.wait(250)
                    answer = wait.answer
                }
                if (answer == null) {
                    try {
                        if (ch.input.read() < 0) return // the phone left
                    } catch (_: SocketTimeoutException) {
                    }
                }
            }
        } finally {
            synchronized(pending) { pending.remove(id) }
            _requests.update { list -> list.filterNot { it.id == id } }
        }
        val (allow, control, display) = answer ?: Triple(false, false, 0)
        val out = ch.output
        if (!allow) {
            send(out, ServerMsg.Error(if (answer == null) "The computer didn't answer." else "The computer didn't allow it."))
            return
        }
        socket.soTimeout = 0
        Log.i("Showing this screen on $name (control: $control)")
        val streamer = Streamer(id, name, socket, ch, reader, control && hello.control, display)
        synchronized(live) { live[id] = streamer }
        try {
            streamer.run()
        } finally {
            synchronized(live) { live.remove(id) }
            _sessions.update { list -> list.filterNot { it.id == id } }
            Log.i("Stopped showing this screen on $name")
        }
    }

    /** The user's answer to a [ShareRequest]. */
    fun answer(id: Int, allow: Boolean, control: Boolean, display: Int) {
        val w = synchronized(pending) { pending[id] } ?: return
        synchronized(w.lock) {
            w.answer = Triple(allow, control, display)
            w.lock.notifyAll()
        }
    }

    fun stop(id: Int) = synchronized(live) { live[id] }?.stop()

    fun setControl(id: Int, on: Boolean) = synchronized(live) { live[id] }?.changeControl(on)

    fun setPaused(id: Int, paused: Boolean) = synchronized(live) { live[id] }?.changePaused(paused)

    fun stopAll() = synchronized(live) { live.values.toList() }.forEach { it.stop() }

    private fun readOne(input: InputStream, reader: ScreenFrameReader): Pair<Int, ByteArray>? {
        val buf = ByteArray(4096)
        while (true) {
            val n = input.read(buf)
            if (n < 0) return null
            reader.feed(buf, 0, n).firstOrNull()?.let { return it }
        }
    }

    private fun send(out: OutputStream, msg: ServerMsg) {
        synchronized(out) {
            out.write(msg.encode())
            out.flush()
        }
    }

    /** Captures, encodes and sends one display; reads the phone's input on a second thread. */
    private inner class Streamer(
        val id: Int,
        val name: String,
        val socket: Socket,
        val ch: SecureChannel,
        val reader: ScreenFrameReader,
        @Volatile var control: Boolean,
        @Volatile var display: Int,
    ) {
        @Volatile var running = true
        @Volatile var paused = false
        @Volatile var keyFrame = true
        @Volatile var restart = false
        @Volatile var bounds = Rectangle()
        @Volatile var videoW = 0
        @Volatile var videoH = 0
        private var robot: Robot? = null
        private var restH = 0f
        private var restV = 0f
        private var restNotch = 0f
        private var wheelAt: Pair<Int, Int>? = null

        fun stop() {
            running = false
            runCatching { socket.close() }
        }

        fun changeControl(on: Boolean) {
            if (control != on) Log.i("$name ${if (on) "may now use" else "can now only watch"} this screen")
            control = on
            publish()
            runCatching { send(ch.output, ServerMsg.State(control, paused)) }
        }

        fun changePaused(p: Boolean) {
            paused = p
            keyFrame = true
            publish()
            runCatching { send(ch.output, ServerMsg.State(control, paused)) }
        }

        private fun publish(encoder: String? = null, fps: Int? = null) {
            _sessions.update { list ->
                val old = list.firstOrNull { it.id == id }
                val s = ShareSession(id, name, control, paused, display, encoder ?: old?.encoder.orEmpty(), fps ?: old?.fps ?: 0)
                if (old == null) list + s else list.map { if (it.id == id) s else it }
            }
        }

        fun run() {
            publish()
            thread(name = "pm-share-input", isDaemon = true) { readInput() }
            send(ch.output, ServerMsg.Hello(ScreenWire.VERSION, System.getenv("COMPUTERNAME") ?: "Computer", 0))
            send(ch.output, ServerMsg.State(control, paused))
            while (running && !closed) {
                restart = false
                streamDisplay()
            }
        }

        private fun streamDisplay() {
            val devices = screens()
            if (devices.isEmpty()) throw IOException("No display to show")
            val idx = display.coerceIn(0, devices.size - 1)
            val dev = devices[idx]
            val r = dev.defaultConfiguration.bounds
            bounds = r
            val rb = Robot(dev).also { robot = it }
            send(ch.output, ServerMsg.Displays(displays.map { ServerMsg.Display(it.width, it.height, it.name) }, idx))
            var img = capture(rb, r)
            val (w, h) = ScreenEncoder.fit(img.width, img.height, 1920)
            videoW = w
            videoH = h
            ScreenEncoder(img.width, img.height, w, h, FPS, BITRATE).use { enc ->
                publish(encoder = enc.encoderName)
                send(ch.output, ServerMsg.VideoSize(w, h, img.width, img.height))
                keyFrame = true
                var frames = 0
                var since = System.nanoTime()
                while (running && !restart && !closed) {
                    val start = System.nanoTime()
                    if (paused) {
                        Thread.sleep(100)
                        continue
                    }
                    val shot = capture(rb, r)
                    if (shot.width != img.width || shot.height != img.height) {
                        restart = true // resolution changed
                        break
                    }
                    img = shot
                    val pixels = (img.raster.dataBuffer as DataBufferInt).data
                    val key = keyFrame
                    keyFrame = false
                    for (f in enc.encode(pixels, key)) {
                        f.config?.let { send(ch.output, ServerMsg.Frame(ScreenWire.FLAG_CONFIG, f.ptsUs, it)) }
                        if (f.data.isNotEmpty()) send(ch.output, ServerMsg.Frame(if (f.keyFrame) ScreenWire.FLAG_KEY_FRAME else 0, f.ptsUs, f.data))
                    }
                    frames++
                    val now = System.nanoTime()
                    if (now - since >= 1_000_000_000L) {
                        publish(fps = frames)
                        frames = 0
                        since = now
                    }
                    val spent = (System.nanoTime() - start) / 1_000_000
                    val wait = 1000 / FPS - spent
                    if (wait > 0) Thread.sleep(wait)
                }
            }
        }

        /** The display at its real pixel size (HiDPI), as TYPE_INT_RGB. */
        private fun capture(rb: Robot, r: Rectangle): BufferedImage {
            val multi = rb.createMultiResolutionScreenCapture(r)
            val variants = multi.resolutionVariants
            val best = variants.maxBy { it.getWidth(null) * it.getHeight(null) }
            if (best is BufferedImage && best.type == BufferedImage.TYPE_INT_RGB) return best
            val w = best.getWidth(null) / 2 * 2
            val h = best.getHeight(null) / 2 * 2
            val out = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
            out.createGraphics().apply { drawImage(best, 0, 0, null); dispose() }
            return out
        }

        private fun readInput() {
            val buf = ByteArray(16 * 1024)
            try {
                while (running) {
                    val n = ch.input.read(buf)
                    if (n < 0) break
                    for ((type, payload) in reader.feed(buf, 0, n)) {
                        val msg = ControlMsg.decode(type, payload) ?: continue
                        apply(msg)
                    }
                }
            } catch (_: Exception) {
            } finally {
                stop()
            }
        }

        private fun toScreen(x: Int, y: Int, w: Int, h: Int): Pair<Int, Int>? {
            if (w <= 0 || h <= 0 || w != videoW || h != videoH) return null
            val r = bounds
            return (r.x + x.toDouble() * r.width / w).roundToInt() to (r.y + y.toDouble() * r.height / h).roundToInt()
        }

        private fun apply(m: ControlMsg) {
            when (m) {
                is ControlMsg.KeyFrame -> keyFrame = true
                is ControlMsg.Pause -> changePaused(m.paused)
                is ControlMsg.SelectDisplay -> if (m.index != display) {
                    display = m.index
                    restart = true
                    publish()
                }
                else -> if (control) input(m)
            }
        }

        private fun input(m: ControlMsg) {
            val rb = robot ?: return
            when (m) {
                is ControlMsg.Touch -> {
                    val (x, y) = toScreen(m.x, m.y, m.width, m.height) ?: return
                    wheelAt = null
                    rb.mouseMove(x, y)
                    when (m.action) {
                        ScreenWire.TOUCH_DOWN -> rb.mousePress(InputEvent.BUTTON1_DOWN_MASK)
                        ScreenWire.TOUCH_UP, ScreenWire.TOUCH_CANCEL -> rb.mouseRelease(InputEvent.BUTTON1_DOWN_MASK)
                    }
                }
                is ControlMsg.Click -> {
                    val (x, y) = toScreen(m.x, m.y, m.width, m.height) ?: return
                    val mask = when (m.button) {
                        MouseButton.RIGHT -> InputEvent.BUTTON3_DOWN_MASK
                        MouseButton.MIDDLE -> InputEvent.BUTTON2_DOWN_MASK
                        else -> InputEvent.BUTTON1_DOWN_MASK
                    }
                    wheelAt = null
                    rb.mouseMove(x, y)
                    rb.mousePress(mask)
                    rb.mouseRelease(mask)
                }
                is ControlMsg.Scroll -> {
                    // Only when the place changed: moving the mouse for every small step makes pages flicker.
                    toScreen(m.x, m.y, m.width, m.height)?.let { p ->
                        if (p != wheelAt) rb.mouseMove(p.first, p.second)
                        wheelAt = p
                    }
                    restH += m.h * 120
                    restV += m.v * 120
                    val h = restH.toInt()
                    val v = restV.toInt()
                    if (h == 0 && v == 0) return
                    restH -= h
                    restV -= v
                    if (!scrollWheel(h, v)) {
                        // Whole notches only. m.v > 0 scrolls up; Robot's wheel > 0 scrolls down.
                        restNotch -= v / 120f
                        val notches = restNotch.toInt()
                        if (notches != 0) {
                            restNotch -= notches
                            rb.mouseWheel(notches)
                        }
                    }
                }
                is ControlMsg.Text -> typeText(m.text)
                is ControlMsg.Tap -> tapKey(m.code, m.mods)
                else -> Unit
            }
        }
    }

    override fun close() {
        closed = true
        runCatching { server?.close() }
        stopAll()
        synchronized(pending) { pending.keys.toList() }.forEach { answer(it, false, false, 0) }
    }

    private companion object {
        const val FPS = 30
        const val BITRATE = 6_000_000
    }
}
