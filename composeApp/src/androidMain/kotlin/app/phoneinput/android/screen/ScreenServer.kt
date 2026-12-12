package app.phoneinput.android.screen

import android.graphics.Rect
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.net.LocalServerSocket
import android.net.LocalSocket
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import android.util.Log
import android.view.Surface
import app.phoneinput.protocol.ControlMsg
import app.phoneinput.protocol.ScreenFrameReader
import app.phoneinput.protocol.ScreenWire
import app.phoneinput.protocol.ServerMsg
import java.io.IOException
import java.io.OutputStream
import kotlin.concurrent.thread
import kotlin.system.exitProcess

/**
 * Shows this phone's screen on the computer and applies the computer's mouse and keyboard.
 *
 * Not part of the app at run time: the desktop starts it over adb as the shell user, which may
 * mirror the display and inject input (an app may not):
 *
 *     CLASSPATH=<this APK> app_process / app.phoneinput.android.screen.ScreenServer [maxSize] [bitrate]
 *
 * It listens on the abstract socket [ScreenWire.SOCKET_NAME] (reached through `adb forward`),
 * serves one connection, and exits when it closes. The screen is encoded as H.264 by the phone's
 * own encoder; see [ScreenWire] for the messages.
 */
object ScreenServer {
    private const val TAG = "PhoneInputScreen"

    @JvmStatic
    fun main(args: Array<String>) {
        val maxSize = args.getOrNull(0)?.toIntOrNull() ?: ScreenWire.DEFAULT_MAX_SIZE
        val bitrate = args.getOrNull(1)?.toIntOrNull() ?: ScreenWire.DEFAULT_BITRATE
        Looper.prepareMainLooper()
        val code = try {
            serve(maxSize, bitrate)
            0
        } catch (e: Throwable) {
            log("Screen server failed: $e")
            Log.e(TAG, "Screen server failed", e)
            1
        }
        exitProcess(code)
    }

    /** Both to logcat and to stdout, which the desktop reads from its `adb shell`. */
    private fun log(message: String) {
        Log.i(TAG, message)
        println(message)
        System.out.flush()
    }

    private fun serve(maxSize: Int, bitrate: Int) {
        val server = LocalServerSocket(ScreenWire.SOCKET_NAME)
        log("Listening on @${ScreenWire.SOCKET_NAME}")
        val socket = server.accept()
        server.close()
        log("Computer connected")
        val out = socket.outputStream
        val sender = Sender(out)
        sender.send(ServerMsg.Hello(ScreenWire.VERSION, Build.MODEL, Build.VERSION.SDK_INT).encode())

        val capture = Capture(sender, maxSize, bitrate)
        val injector = Injector()
        thread(name = "pi-screen-control", isDaemon = true) {
            try {
                readControl(socket, capture, injector, sender)
            } catch (e: Exception) {
                log("Control stream ended: ${e.message}")
            }
            // The computer closed the link: stop everything.
            log("Computer disconnected")
            exitProcess(0)
        }
        capture.run()
    }

    private fun readControl(socket: LocalSocket, capture: Capture, injector: Injector, sender: Sender) {
        var allowed = true
        val input = socket.inputStream
        val reader = ScreenFrameReader()
        val buf = ByteArray(16 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n < 0) return
            for ((type, payload) in reader.feed(buf, 0, n)) {
                val msg = try {
                    ControlMsg.decode(type, payload)
                } catch (_: IllegalArgumentException) {
                    null
                } ?: continue
                when (msg) {
                    ControlMsg.KeyFrame -> capture.requestKeyFrame()
                    is ControlMsg.Pause -> capture.setPaused(msg.paused)
                    else -> try {
                        injector.apply(msg, capture.screen)
                        if (!allowed) {
                            allowed = true
                            sender.send(ServerMsg.ControlReady(true).encode())
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "Input failed", e)
                        // Some phones (ColorOS, MIUI) refuse input from adb until another developer option is on.
                        if (allowed && generateSequence<Throwable>(e) { it.cause }.any { it is SecurityException }) {
                            allowed = false
                            log("This phone refuses input from USB debugging")
                            sender.send(ServerMsg.ControlReady(false).encode())
                        }
                    }
                }
            }
        }
    }

    /** Writes whole messages; one writer at a time. */
    class Sender(private val out: OutputStream) {
        @Synchronized
        fun send(bytes: ByteArray) {
            out.write(bytes)
            out.flush()
        }
    }

    /** The phone's screen as the computer sees it: real size and the size of the video picture. */
    data class Screen(val width: Int, val height: Int, val rotation: Int, val videoWidth: Int, val videoHeight: Int)

    /**
     * Mirrors display 0 into a MediaCodec H.264 encoder. When the screen turns (its size changes)
     * the encoder and the mirror are rebuilt at the new size.
     */
    private class Capture(private val sender: Sender, private val maxSize: Int, private val bitrate: Int) {
        @Volatile var screen: Screen? = null
        @Volatile private var codec: MediaCodec? = null
        @Volatile private var keyFrameWanted = false
        @Volatile private var paused = false

        fun requestKeyFrame() {
            keyFrameWanted = true
        }

        fun setPaused(p: Boolean) {
            paused = p
            codec?.setParameters(Bundle().apply { putInt(MediaCodec.PARAMETER_KEY_SUSPEND, if (p) 1 else 0) })
            if (!p) requestKeyFrame()
            log(if (p) "Paused" else "Resumed")
        }

        fun run() {
            while (true) {
                val info = DisplayInfo.read()
                val (vw, vh) = videoSize(info.width, info.height, maxSize)
                val s = Screen(info.width, info.height, info.rotation, vw, vh)
                screen = s
                log("Screen ${info.width}x${info.height} rotation ${info.rotation}, video ${vw}x$vh")
                sender.send(ServerMsg.VideoSize(vw, vh, info.width, info.height).encode())
                encode(s, info)
            }
        }

        /** Encodes until the screen's size or rotation changes. */
        private fun encode(s: Screen, info: DisplayInfo) {
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, s.videoWidth, s.videoHeight).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
                setInteger(MediaFormat.KEY_FRAME_RATE, 60)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 10)
                // A still screen produces no frames; repeat the last one so the computer stays current.
                setLong(MediaFormat.KEY_REPEAT_PREVIOUS_FRAME_AFTER, 100_000)
                setFloat("max-fps-to-encoder", 60f)
            }
            val c = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            c.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val surface = c.createInputSurface()
            val mirror = Mirror.create(surface, s, info)
            c.start()
            codec = c
            if (paused) setPaused(true)
            try {
                val bi = MediaCodec.BufferInfo()
                var lastCheck = System.nanoTime()
                while (true) {
                    if (keyFrameWanted) {
                        keyFrameWanted = false
                        c.setParameters(Bundle().apply { putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0) })
                    }
                    val idx = c.dequeueOutputBuffer(bi, 100_000)
                    if (idx >= 0) {
                        val buf = c.getOutputBuffer(idx)
                        if (buf != null && bi.size > 0) {
                            val data = ByteArray(bi.size)
                            buf.position(bi.offset)
                            buf.get(data)
                            var flags = 0
                            if (bi.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) flags = flags or ScreenWire.FLAG_CONFIG
                            if (bi.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME != 0) flags = flags or ScreenWire.FLAG_KEY_FRAME
                            sender.send(ServerMsg.Frame(flags, bi.presentationTimeUs, data).encode())
                        }
                        c.releaseOutputBuffer(idx, false)
                    }
                    val now = System.nanoTime()
                    if (now - lastCheck > 500_000_000L) {
                        lastCheck = now
                        val n = DisplayInfo.read()
                        if (n.width != info.width || n.height != info.height || n.rotation != info.rotation) {
                            log("Screen turned")
                            return
                        }
                    }
                }
            } catch (e: IOException) {
                throw e
            } finally {
                codec = null
                runCatching { c.stop() }
                c.release()
                mirror.release()
                surface.release()
            }
        }
    }

    /** Video size: the screen scaled so its longer side is at most [maxSize], both sides multiples of 8. */
    fun videoSize(w: Int, h: Int, maxSize: Int): Pair<Int, Int> {
        val longer = maxOf(w, h)
        val scale = if (maxSize in 1 until longer) maxSize.toDouble() / longer else 1.0
        fun align(v: Int) = (((v * scale).toInt() + 4) / 8 * 8).coerceAtLeast(8)
        return align(w) to align(h)
    }

    /** Display 0's size, rotation and layer stack, from the hidden DisplayManagerGlobal. */
    data class DisplayInfo(val width: Int, val height: Int, val rotation: Int, val layerStack: Int) {
        companion object {
            fun read(): DisplayInfo {
                val cls = Class.forName("android.hardware.display.DisplayManagerGlobal")
                val dmg = cls.getMethod("getInstance").invoke(null)
                val info = cls.getMethod("getDisplayInfo", Int::class.javaPrimitiveType).invoke(dmg, 0)
                    ?: throw IllegalStateException("No display 0")
                val ic = info.javaClass
                return DisplayInfo(
                    ic.getField("logicalWidth").getInt(info),
                    ic.getField("logicalHeight").getInt(info),
                    ic.getField("rotation").getInt(info),
                    ic.getField("layerStack").getInt(info),
                )
            }
        }
    }

    /**
     * A mirror of display 0 drawn into the encoder's surface. Android 14+ (and most earlier
     * versions) offer DisplayManager.createVirtualDisplay(name, w, h, displayIdToMirror, surface)
     * to the shell; older ones use SurfaceControl's display APIs.
     */
    private abstract class Mirror {
        abstract fun release()

        companion object {
            fun create(surface: Surface, s: Screen, info: DisplayInfo): Mirror = try {
                VirtualDisplayMirror(surface, s)
            } catch (e: Exception) {
                log("Virtual display unavailable (${e.cause ?: e}); using SurfaceControl")
                SurfaceControlMirror(surface, s, info)
            }
        }
    }

    private class VirtualDisplayMirror(surface: Surface, s: Screen) : Mirror() {
        private val display: Any = Class.forName("android.hardware.display.DisplayManager")
            .getMethod("createVirtualDisplay", String::class.java, Int::class.javaPrimitiveType, Int::class.javaPrimitiveType, Int::class.javaPrimitiveType, Surface::class.java)
            .invoke(null, "phoneinput", s.videoWidth, s.videoHeight, 0, surface)
            ?: throw IllegalStateException("createVirtualDisplay returned null")

        override fun release() {
            runCatching { display.javaClass.getMethod("release").invoke(display) }
        }
    }

    private class SurfaceControlMirror(surface: Surface, s: Screen, info: DisplayInfo) : Mirror() {
        private val sc = Class.forName("android.view.SurfaceControl")
        private val token: IBinder

        init {
            // Secure displays (that also show FLAG_SECURE windows) are refused to the shell from Android 12.
            val secure = Build.VERSION.SDK_INT < Build.VERSION_CODES.R
            token = sc.getMethod("createDisplay", String::class.java, Boolean::class.javaPrimitiveType).invoke(null, "phoneinput", secure) as IBinder
            sc.getMethod("openTransaction").invoke(null)
            try {
                sc.getMethod("setDisplaySurface", IBinder::class.java, Surface::class.java).invoke(null, token, surface)
                sc.getMethod("setDisplayProjection", IBinder::class.java, Int::class.javaPrimitiveType, Rect::class.java, Rect::class.java)
                    .invoke(null, token, 0, Rect(0, 0, s.width, s.height), Rect(0, 0, s.videoWidth, s.videoHeight))
                sc.getMethod("setDisplayLayerStack", IBinder::class.java, Int::class.javaPrimitiveType).invoke(null, token, info.layerStack)
            } finally {
                sc.getMethod("closeTransaction").invoke(null)
            }
        }

        override fun release() {
            runCatching { sc.getMethod("destroyDisplay", IBinder::class.java).invoke(null, token) }
        }
    }
}
