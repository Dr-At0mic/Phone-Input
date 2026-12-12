package app.phoneinput.desktop.screen

import app.phoneinput.desktop.Log
import app.phoneinput.desktop.share.PcShareServer
import app.phoneinput.protocol.ControlMsg
import app.phoneinput.protocol.ScreenFrameReader
import app.phoneinput.protocol.ScreenWire
import app.phoneinput.protocol.ServerMsg
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.IOException
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** Where a phone-screen session is. */
sealed interface ScreenStage {
    data object Starting : ScreenStage
    data object Live : ScreenStage
    data class Failed(val message: String) : ScreenStage
    data object Ended : ScreenStage
}

data class ScreenSessionState(
    val stage: ScreenStage = ScreenStage.Starting,
    val model: String = "",
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val fps: Int = 0,
    /** The phone accepts mouse and keyboard input ([ServerMsg.ControlReady]). */
    val controlReady: Boolean = true,
)

/**
 * One phone shown on this computer: starts [ScreenWire.SERVER_CLASS] on the phone through adb,
 * forwards its socket to a local port, decodes the video into [frames] and sends mouse and
 * keyboard input back. [close] stops the phone side too.
 */
class PhoneScreenSession(
    private val adb: String,
    val serial: String,
    private val maxSize: Int = ScreenWire.DEFAULT_MAX_SIZE,
    private val bitrate: Int = ScreenWire.DEFAULT_BITRATE,
    /** Basic mode: the phone connected to us and sends its screen itself (no adb). */
    private val source: PcShareServer.SourceConnection? = null,
) : AutoCloseable {
    /** Basic mode: the phone's own app captured the screen; no adb. */
    constructor(source: PcShareServer.SourceConnection) : this("", "basic", source = source)

    val basic: Boolean get() = source != null

    private val _state = MutableStateFlow(ScreenSessionState())
    val state: StateFlow<ScreenSessionState> = _state.asStateFlow()
    val frames = FrameSink()

    @Volatile private var closed = false
    @Volatile private var server: Process? = null
    @Volatile private var socket: Socket? = null
    @Volatile private var out: OutputStream? = null
    @Volatile private var port = 0

    /** Current video size, for mapping clicks; 0 until the phone says. */
    @Volatile var videoWidth = 0
        private set
    @Volatile var videoHeight = 0
        private set

    fun start() {
        thread(name = "pm-screen-$serial", isDaemon = true) {
            try {
                run()
            } catch (e: Exception) {
                if (!closed) {
                    Log.w("Phone screen ($serial) failed: ${e.message}")
                    _state.update { it.copy(stage = ScreenStage.Failed(e.message ?: "The phone screen stopped.")) }
                }
            } finally {
                cleanup()
                if (!closed && _state.value.stage !is ScreenStage.Failed) _state.update { it.copy(stage = ScreenStage.Ended) }
            }
        }
    }

    private fun run() {
        if (source != null) {
            out = source.channel.output
            _state.update { it.copy(model = source.hello.model) }
            Log.i("Phone screen (Basic mode) from ${source.hello.name}")
            receive(source.channel.input)
            return
        }
        val apk = adbOut("shell", "pm", "path", ScreenWire.PACKAGE)
            ?.lines()?.firstOrNull { it.startsWith("package:") }?.removePrefix("package:")?.trim()
            ?: throw IOException("PhoneInput isn't installed on this phone (or adb can't see it).")
        adbOut("shell", "pkill", "-f", ScreenWire.SERVER_CLASS)
        // Forwards left by an earlier run that was cut short.
        adbOut("forward", "--list")?.lines()
            ?.filter { it.startsWith("$serial ") && it.endsWith("localabstract:${ScreenWire.SOCKET_NAME}") }
            ?.forEach { line -> adbOut("forward", "--remove", line.split(' ')[1]) }

        val p = ProcessBuilder(adb, "-s", serial, "shell", "CLASSPATH=$apk app_process / ${ScreenWire.SERVER_CLASS} $maxSize $bitrate")
            .redirectErrorStream(true).start()
        server = p
        val listening = java.util.concurrent.CountDownLatch(1)
        val lastLine = arrayOf("")
        thread(name = "pm-screen-log", isDaemon = true) {
            p.inputStream.bufferedReader().forEachLine { line ->
                Log.i("Phone screen: $line")
                lastLine[0] = line
                if (line.startsWith("Listening")) listening.countDown()
            }
            listening.countDown()
        }
        if (!listening.await(10, TimeUnit.SECONDS) || !p.isAlive) {
            throw IOException("The phone didn't start screen sharing. ${lastLine[0]}".trim())
        }

        port = adbOut("forward", "tcp:0", "localabstract:${ScreenWire.SOCKET_NAME}")?.trim()?.toIntOrNull()
            ?: throw IOException("adb couldn't forward the phone's screen.")
        val s = Socket()
        s.tcpNoDelay = true
        s.connect(InetSocketAddress("127.0.0.1", port), 5_000)
        socket = s
        out = s.getOutputStream()
        if (closed) return
        Log.i("Phone screen connected ($serial via tcp:$port)")
        receive(s.getInputStream())
    }

    private fun receive(input: java.io.InputStream) {
        val reader = ScreenFrameReader()
        val buf = ByteArray(256 * 1024)
        var decoder: H264Decoder? = null
        var count = 0
        var fpsSince = System.nanoTime()
        try {
            while (!closed) {
                val n = input.read(buf)
                if (n < 0) break
                for ((type, payload) in reader.feed(buf, 0, n)) {
                    when (val msg = ServerMsg.decode(type, payload)) {
                        is ServerMsg.Hello -> {
                            Log.i("Phone screen: ${msg.model}, Android SDK ${msg.sdk}, protocol ${msg.version}")
                            _state.update { it.copy(model = msg.model) }
                        }
                        is ServerMsg.VideoSize -> {
                            decoder?.close()
                            decoder = H264Decoder(this.frames::publish)
                            videoWidth = msg.width
                            videoHeight = msg.height
                            _state.update { it.copy(videoWidth = msg.width, videoHeight = msg.height) }
                        }
                        is ServerMsg.Frame -> {
                            val d = decoder ?: continue
                            d.decode(msg.data, msg.config, msg.ptsUs)
                            if (!msg.config) {
                                count++
                                if (_state.value.stage != ScreenStage.Live) _state.update { it.copy(stage = ScreenStage.Live) }
                                val now = System.nanoTime()
                                if (now - fpsSince >= 1_000_000_000L) {
                                    val fps = count
                                    _state.update { it.copy(fps = fps) }
                                    count = 0
                                    fpsSince = now
                                }
                            }
                        }
                        is ServerMsg.Error -> throw IOException(msg.message)
                        is ServerMsg.ControlReady -> {
                            Log.i("Phone screen: the phone ${if (msg.ready) "accepts" else "doesn't accept"} mouse and keyboard input")
                            _state.update { it.copy(controlReady = msg.ready) }
                        }
                        is ServerMsg.Displays, is ServerMsg.State -> Unit
                        null -> Unit
                    }
                }
            }
        } finally {
            decoder?.close()
        }
    }

    /** Sends one control message; dropped if the link is down. */
    fun send(msg: ControlMsg) {
        val o = out ?: return
        try {
            synchronized(o) {
                o.write(msg.encode())
                o.flush()
            }
        } catch (_: IOException) {
            // The receive loop notices and ends the session.
        }
    }

    private fun adbOut(vararg args: String): String? = try {
        val p = ProcessBuilder(adb, "-s", serial, *args).redirectErrorStream(true).start()
        if (!p.waitFor(10, TimeUnit.SECONDS)) {
            p.destroy()
            null
        } else {
            p.inputStream.bufferedReader().readText().takeIf { p.exitValue() == 0 }
        }
    } catch (_: IOException) {
        null
    }

    private fun cleanup() {
        if (source != null) {
            source.close()
            out = null
            return
        }
        runCatching { socket?.close() }
        server?.let { p ->
            p.destroy()
            // `adb shell` exiting doesn't always stop the remote process.
            adbOut("shell", "pkill", "-f", ScreenWire.SERVER_CLASS)
        }
        if (port != 0) adbOut("forward", "--remove", "tcp:$port")
        server = null
        socket = null
        out = null
    }

    override fun close() {
        if (closed) return
        closed = true
        _state.update { it.copy(stage = ScreenStage.Ended) }
        thread(name = "pm-screen-stop", isDaemon = true) { cleanup() }
    }
}
