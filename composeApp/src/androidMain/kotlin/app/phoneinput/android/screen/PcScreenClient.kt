package app.phoneinput.android.screen

import android.media.MediaCodec
import android.media.MediaFormat
import android.util.Log
import android.view.Surface
import app.phoneinput.android.Host
import app.phoneinput.android.Transport
import app.phoneinput.protocol.ControlMsg
import app.phoneinput.protocol.ScreenFrameReader
import app.phoneinput.protocol.ScreenWire
import app.phoneinput.protocol.ServerMsg
import app.phoneinput.secure.SecureChannel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.IOException
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import kotlin.concurrent.thread

/** The computer's screen on this phone: one connection to [ScreenWire.SCREEN_PORT]. */
class PcScreenClient(private val host: Host, private val deviceName: String) : AutoCloseable {
    enum class Stage { Connecting, Waiting, Live, Ended }

    data class UiState(
        val stage: Stage = Stage.Connecting,
        /** Six digits the computer shows too; equal codes mean nobody is in between. */
        val code: String = "",
        val message: String = "",
        val computer: String = "",
        val displays: List<ServerMsg.Display> = emptyList(),
        val display: Int = 0,
        val control: Boolean = false,
        val paused: Boolean = false,
        val videoWidth: Int = 0,
        val videoHeight: Int = 0,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    @Volatile private var closed = false
    @Volatile private var socket: Socket? = null
    @Volatile private var out: OutputStream? = null

    private val codecLock = Object()
    private var codec: MediaCodec? = null
    private var surface: Surface? = null
    private var config: ByteArray? = null

    /** The decoder just started: pictures until the next key frame build on ones it never saw. */
    private var needKeyFrame = true
    private var drainThread: Thread? = null

    fun start() {
        thread(name = "pm-pc-screen", isDaemon = true) {
            try {
                run()
            } catch (e: Exception) {
                if (!closed) {
                    Log.w(TAG, "PC screen ended", e)
                    end(e.message ?: "The connection to the computer closed.")
                }
            } finally {
                runCatching { socket?.close() }
                releaseCodec()
                if (_state.value.stage != Stage.Ended) end("The computer stopped sharing.")
            }
        }
    }

    private fun end(message: String) = _state.update { it.copy(stage = Stage.Ended, message = message) }

    private fun run() {
        val address = when (host.transport) {
            Transport.Usb -> "127.0.0.1"
            Transport.WiFi -> host.address
            else -> throw IOException("The computer's screen needs Wi-Fi or a USB cable, not Bluetooth.")
        }
        val s = Socket()
        socket = s
        s.tcpNoDelay = true
        try {
            s.connect(InetSocketAddress(address, ScreenWire.SCREEN_PORT), 5_000)
        } catch (e: IOException) {
            throw IOException("Couldn't reach the computer's screen. Update PhoneInput on the computer, and allow it through the firewall.")
        }
        val ch = SecureChannel.handshake(s.getInputStream(), s.getOutputStream(), initiator = true)
        out = ch.output
        _state.update { it.copy(stage = Stage.Waiting, code = ch.code) }
        send(ControlMsg.ViewHello(ScreenWire.VERSION, deviceName, control = true))

        val reader = ScreenFrameReader()
        val buf = ByteArray(256 * 1024)
        while (!closed) {
            val n = ch.input.read(buf)
            if (n < 0) break
            for ((type, payload) in reader.feed(buf, 0, n)) {
                when (val m = ServerMsg.decode(type, payload)) {
                    is ServerMsg.Hello -> _state.update { it.copy(stage = Stage.Live, computer = m.model) }
                    is ServerMsg.State -> _state.update { it.copy(control = m.control, paused = m.paused) }
                    is ServerMsg.Displays -> _state.update { it.copy(displays = m.displays, display = m.current) }
                    is ServerMsg.VideoSize -> {
                        _state.update { it.copy(videoWidth = m.width, videoHeight = m.height) }
                        synchronized(codecLock) {
                            config = null
                            releaseCodecLocked()
                            startCodecLocked()
                        }
                    }
                    is ServerMsg.Frame -> onFrame(m)
                    is ServerMsg.Error -> {
                        end(m.message)
                        return
                    }
                    is ServerMsg.ControlReady, null -> Unit
                }
            }
        }
    }

    private fun onFrame(f: ServerMsg.Frame) {
        synchronized(codecLock) {
            if (f.config) {
                // Same SPS/PPS as the running decoder has: nothing to do (it comes with every key frame).
                if (codec != null && config?.contentEquals(f.data) == true) return
                config = f.data
                // New SPS/PPS (new size): restart with it; the key frame follows right away.
                releaseCodecLocked()
                startCodecLocked(requestKeyFrame = false)
                return
            }
            val c = codec ?: return
            if (needKeyFrame && !f.keyFrame) return // some decoders never recover from these
            needKeyFrame = false
            try {
                val i = c.dequeueInputBuffer(20_000)
                if (i < 0) return
                val b = c.getInputBuffer(i) ?: return
                b.clear()
                b.put(f.data)
                c.queueInputBuffer(i, 0, f.data.size, f.ptsUs, 0)
            } catch (e: Exception) {
                Log.w(TAG, "Decoder failed; restarting", e)
                releaseCodecLocked()
                startCodecLocked()
            }
        }
    }

    /** The view's surface (null when it goes away); the decoder follows it. */
    fun setSurface(s: Surface?) {
        synchronized(codecLock) {
            surface = s
            releaseCodecLocked()
            if (s != null) startCodecLocked()
        }
    }

    private fun startCodecLocked(requestKeyFrame: Boolean = true) {
        val s = surface ?: return
        val st = _state.value
        val csd = config
        if (st.videoWidth <= 0 || csd == null) {
            if (csd == null && st.videoWidth > 0) send(ControlMsg.KeyFrame)
            return
        }
        try {
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, st.videoWidth, st.videoHeight)
            format.setInteger(MediaFormat.KEY_LOW_LATENCY, 1)
            val c = MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            c.configure(format, s, null, 0)
            c.start()
            val i = c.dequeueInputBuffer(100_000)
            if (i >= 0) {
                c.getInputBuffer(i)!!.apply { clear(); put(csd) }
                c.queueInputBuffer(i, 0, csd.size, 0, MediaCodec.BUFFER_FLAG_CODEC_CONFIG)
            }
            codec = c
            needKeyFrame = true
            drainThread = thread(name = "pm-pc-drain", isDaemon = true) { drain(c) }
            if (requestKeyFrame) send(ControlMsg.KeyFrame)
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't start the decoder", e)
        }
    }

    private fun drain(c: MediaCodec) {
        val info = MediaCodec.BufferInfo()
        while (true) {
            val i = try {
                c.dequeueOutputBuffer(info, 50_000)
            } catch (_: Exception) {
                return
            }
            if (i >= 0) {
                runCatching { c.releaseOutputBuffer(i, true) }
            }
            if (synchronized(codecLock) { codec !== c }) return
        }
    }

    private fun releaseCodecLocked() {
        val c = codec ?: return
        codec = null
        runCatching { c.stop() }
        runCatching { c.release() }
    }

    private fun releaseCodec() = synchronized(codecLock) { releaseCodecLocked() }

    /** Sends one message to the computer, off the caller's thread if it's the UI. */
    fun send(msg: ControlMsg) {
        val o = out ?: return
        sender.execute {
            try {
                synchronized(o) {
                    o.write(msg.encode())
                    o.flush()
                }
            } catch (_: IOException) {
            }
        }
    }

    private val sender = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "pm-pc-send").apply { isDaemon = true } }

    override fun close() {
        closed = true
        runCatching { socket?.close() }
        sender.shutdown()
        releaseCodec()
    }

    private companion object {
        const val TAG = "PhoneInput"
    }
}
