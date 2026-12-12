package app.phoneinput.android.screen

import android.content.Context
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.projection.MediaProjection
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import app.phoneinput.android.Host
import app.phoneinput.android.Transport
import app.phoneinput.android.stream.StreamController
import app.phoneinput.protocol.ControlMsg
import app.phoneinput.protocol.ScreenFrameReader
import app.phoneinput.protocol.ScreenWire
import app.phoneinput.protocol.ServerMsg
import app.phoneinput.secure.SecureChannel
import java.io.IOException
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import kotlin.concurrent.thread

/**
 * Basic mode: this phone's screen to the computer without USB debugging. Android's screen recording
 * consent gives a [MediaProjection]; its picture goes through the H.264 encoder over an encrypted
 * connection ([SecureChannel]) to the computer's [ScreenWire.SCREEN_PORT]. The computer's clicks
 * come back and go to [ControlService] (if it's on) while control is allowed.
 */
class BasicSource(
    private val context: Context,
    private val host: Host,
    private val projection: MediaProjection,
    private val deviceName: String,
    private val onEnded: (String?) -> Unit,
) : AutoCloseable {
    @Volatile private var closed = false
    @Volatile private var socket: Socket? = null
    @Volatile private var codec: MediaCodec? = null
    private var display: VirtualDisplay? = null
    @Volatile private var screenW = 0
    @Volatile private var screenH = 0
    @Volatile private var paused = false

    fun start() {
        thread(name = "pm-basic-source", isDaemon = true) {
            var error: String? = null
            try {
                run()
            } catch (e: Exception) {
                if (!closed) {
                    Log.w(TAG, "Basic screen sharing ended", e)
                    error = e.message ?: "Screen sharing stopped."
                }
            } finally {
                cleanup()
                onEnded(error)
            }
        }
    }

    private fun run() {
        val address = when (host.transport) {
            Transport.Usb -> "127.0.0.1"
            Transport.WiFi -> host.address
            else -> throw IOException("Screen sharing needs Wi-Fi or a USB cable, not Bluetooth.")
        }
        val s = Socket()
        socket = s
        s.tcpNoDelay = true
        s.connect(InetSocketAddress(address, ScreenWire.SCREEN_PORT), 5_000)
        val ch = SecureChannel.handshake(s.getInputStream(), s.getOutputStream(), initiator = true)
        StreamController.update { it.copy(screenCode = ch.code) }
        val out = ch.output
        send(out, ControlMsg.SourceHello(ScreenWire.VERSION, deviceName, Build.MODEL).encode())
        send(out, ServerMsg.Hello(ScreenWire.VERSION, Build.MODEL, Build.VERSION.SDK_INT).encode())
        tellControl(out, force = true)
        thread(name = "pm-basic-input", isDaemon = true) { readInput(ch) }

        var size = screenSize()
        while (!closed) {
            screenW = size.first
            screenH = size.second
            val (vw, vh) = ScreenServer.videoSize(size.first, size.second, MAX_SIZE)
            send(out, ServerMsg.VideoSize(vw, vh, size.first, size.second).encode())
            size = encode(out, vw, vh) ?: break
        }
    }

    private fun screenSize(): Pair<Int, Int> {
        val wm = context.getSystemService(WindowManager::class.java)
        return if (Build.VERSION.SDK_INT >= 30) {
            val b = wm.maximumWindowMetrics.bounds
            b.width() to b.height()
        } else {
            val m = android.util.DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(m)
            m.widthPixels to m.heightPixels
        }
    }

    /** Encodes until the screen size changes (returns the new size) or sharing stops (null). */
    private fun encode(out: OutputStream, vw: Int, vh: Int): Pair<Int, Int>? {
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, vw, vh).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, BITRATE)
            setInteger(MediaFormat.KEY_FRAME_RATE, 60)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 10)
            setLong(MediaFormat.KEY_REPEAT_PREVIOUS_FRAME_AFTER, 100_000)
        }
        val c = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        c.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val surface = c.createInputSurface()
        c.start()
        codec = c
        val dpi = context.resources.displayMetrics.densityDpi
        val vd = display
        if (vd == null) {
            display = projection.createVirtualDisplay("PhoneInput", vw, vh, dpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, surface, null, null)
        } else {
            // A projection may make only one virtual display (Android 14+): reuse it.
            vd.resize(vw, vh, dpi)
            vd.surface = surface
        }
        val info = MediaCodec.BufferInfo()
        var lastCheck = System.currentTimeMillis()
        try {
            while (!closed) {
                val i = c.dequeueOutputBuffer(info, 100_000)
                if (i >= 0) {
                    val buf = c.getOutputBuffer(i)!!
                    val data = ByteArray(info.size)
                    buf.position(info.offset)
                    buf.get(data)
                    c.releaseOutputBuffer(i, false)
                    var flags = 0
                    if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) flags = flags or ScreenWire.FLAG_CONFIG
                    if (info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME != 0) flags = flags or ScreenWire.FLAG_KEY_FRAME
                    if (data.isNotEmpty()) send(out, ServerMsg.Frame(flags, info.presentationTimeUs, data).encode())
                }
                val now = System.currentTimeMillis()
                if (now - lastCheck > 500) {
                    lastCheck = now
                    tellControl(out)
                    val size = screenSize()
                    if (size.first != screenW || size.second != screenH) return size
                }
            }
            return null
        } finally {
            codec = null
            runCatching { c.stop() }
            runCatching { c.release() }
            runCatching { surface.release() }
        }
    }

    private var controlReady = false

    /** Tells the computer (and this app's own UI) whether taps can work: the Accessibility service is on. */
    private fun tellControl(out: OutputStream, force: Boolean = false) {
        val ready = ControlService.instance != null
        if (!force && ready == controlReady) return
        controlReady = ready
        StreamController.update { it.copy(basicControlReady = ready) }
        send(out, ServerMsg.ControlReady(ready).encode())
    }

    private fun send(out: OutputStream, bytes: ByteArray) {
        synchronized(out) {
            out.write(bytes)
            out.flush()
        }
    }

    private fun readInput(ch: SecureChannel) {
        val reader = ScreenFrameReader()
        val buf = ByteArray(16 * 1024)
        try {
            while (!closed) {
                val n = ch.input.read(buf)
                if (n < 0) break
                for ((type, payload) in reader.feed(buf, 0, n)) {
                    when (val m = ControlMsg.decode(type, payload)) {
                        is ControlMsg.KeyFrame -> codec?.let { c ->
                            runCatching { c.setParameters(Bundle().apply { putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0) }) }
                        }
                        is ControlMsg.Pause -> setPaused(m.paused)
                        null -> Unit
                        else -> if (StreamController.state.value.screenControl) ControlService.instance?.apply(m, screenW, screenH)
                    }
                }
            }
        } catch (_: Exception) {
        } finally {
            close()
        }
    }

    fun setPaused(p: Boolean) {
        paused = p
        codec?.let { c ->
            runCatching { c.setParameters(Bundle().apply { putInt(MediaCodec.PARAMETER_KEY_SUSPEND, if (p) 1 else 0) }) }
            if (!p) runCatching { c.setParameters(Bundle().apply { putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0) }) }
        }
    }

    private fun cleanup() {
        runCatching { socket?.close() }
        runCatching { display?.release() }
        display = null
    }

    override fun close() {
        closed = true
        runCatching { socket?.close() }
    }

    private companion object {
        const val TAG = "PhoneInput"
        const val MAX_SIZE = 1600
        const val BITRATE = 6_000_000
    }
}
