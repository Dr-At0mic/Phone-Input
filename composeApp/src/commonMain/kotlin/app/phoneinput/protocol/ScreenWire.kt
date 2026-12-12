package app.phoneinput.protocol

/**
 * The phone-screen link: a byte stream between the desktop and the screen server that runs on the
 * phone as the adb shell user (see ScreenServer on Android). The desktop reaches it with
 * `adb forward tcp:<port> localabstract:<[SOCKET_NAME]>`, so the link is the USB cable or an
 * adb Wireless-debugging connection (TLS), never plain Wi-Fi.
 *
 * Every message is <u8 type><u32 length><payload>. The server speaks first with [ServerMsg.Hello].
 */
object ScreenWire {
    const val SOCKET_NAME = "phoneinput_screen"
    const val VERSION = 1

    /** Fully-qualified class the desktop starts with app_process. */
    const val SERVER_CLASS = "app.phoneinput.android.screen.ScreenServer"
    const val PACKAGE = "app.phoneinput"

    /** Longest side of the video by default; the phone's own resolution if smaller. */
    const val DEFAULT_MAX_SIZE = 1920
    const val DEFAULT_BITRATE = 8_000_000
    const val MAX_MESSAGE_BYTES = 8 * 1024 * 1024

    const val FLAG_CONFIG = 1
    const val FLAG_KEY_FRAME = 2

    // Server → desktop
    const val T_HELLO = 1
    const val T_VIDEO_SIZE = 2
    const val T_FRAME = 3
    const val T_ERROR = 4

    /** Computer → phone (PC screen on the phone): the computer's displays, and whether control is on. */
    const val T_DISPLAYS = 5
    const val T_STATE = 6

    /** Basic mode, phone → computer: whether its Accessibility service is on, so input can work at all. */
    const val T_CONTROL_READY = 7

    /** TCP port of the computer's screen service (PC screen on the phone; Basic mode). Encrypted. */
    const val SCREEN_PORT = 5826

    // Desktop → server
    const val T_TOUCH = 20
    const val T_SCROLL = 21
    const val T_KEY = 22
    const val T_TEXT = 23
    const val T_BUTTON = 24
    const val T_KEY_FRAME = 25
    const val T_PAUSE = 26

    /** Phone → computer (PC screen on the phone). */
    const val T_SELECT_DISPLAY = 27
    const val T_TAP = 28
    const val T_CLICK = 29
    const val T_VIEW_HELLO = 30

    /** Phone → computer: Basic mode, the phone sends its own screen (no adb). */
    const val T_SOURCE_HELLO = 31

    const val TOUCH_DOWN = 0
    const val TOUCH_UP = 1
    const val TOUCH_MOVE = 2
    const val TOUCH_CANCEL = 3

    /** Pointer moves without a press (touchpad mode on the PC screen). */
    const val TOUCH_HOVER = 4

    fun frame(type: Int, payload: ByteArray): ByteArray {
        val out = ByteArray(5 + payload.size)
        out[0] = type.toByte()
        val n = payload.size
        out[1] = (n ushr 24).toByte(); out[2] = (n ushr 16).toByte(); out[3] = (n ushr 8).toByte(); out[4] = n.toByte()
        payload.copyInto(out, 5)
        return out
    }
}

/** Phone buttons the desktop can press; the server maps each to a key or a shell command. */
enum class PhoneButton(val code: Int) {
    Back(1), Home(2), Recents(3), VolumeUp(4), VolumeDown(5), Power(6), Notifications(7), Screenshot(8), Rotate(9);

    companion object {
        fun of(code: Int): PhoneButton? = entries.firstOrNull { it.code == code }
    }
}

sealed class ServerMsg {
    data class Hello(val version: Int, val model: String, val sdk: Int) : ServerMsg()

    /** Size of the video that follows, and of the phone's screen (for mapping clicks). */
    data class VideoSize(val width: Int, val height: Int, val screenWidth: Int, val screenHeight: Int) : ServerMsg()

    class Frame(val flags: Int, val ptsUs: Long, val data: ByteArray) : ServerMsg() {
        val config: Boolean get() = flags and ScreenWire.FLAG_CONFIG != 0
        val keyFrame: Boolean get() = flags and ScreenWire.FLAG_KEY_FRAME != 0
    }

    data class Error(val message: String) : ServerMsg()

    data class Display(val width: Int, val height: Int, val name: String)

    /** The computer's displays and which one is shown. */
    data class Displays(val displays: List<Display>, val current: Int) : ServerMsg()

    /** The computer lets the phone control it (false: view only); paused freezes the picture. */
    data class State(val control: Boolean, val paused: Boolean) : ServerMsg()

    /** Basic mode: the phone can be controlled (its "PhoneInput control" service is on). */
    data class ControlReady(val ready: Boolean) : ServerMsg()

    fun encode(): ByteArray = when (this) {
        is Hello -> ScreenWire.frame(ScreenWire.T_HELLO, Bytes().u8(version).u16(sdk).str(model).done())
        is VideoSize -> ScreenWire.frame(ScreenWire.T_VIDEO_SIZE, Bytes().u16(width).u16(height).u16(screenWidth).u16(screenHeight).done())
        is Frame -> ScreenWire.frame(ScreenWire.T_FRAME, Bytes(data.size + 9).u8(flags).i64(ptsUs).raw(data).done())
        is Error -> ScreenWire.frame(ScreenWire.T_ERROR, Bytes().str(message).done())
        is Displays -> ScreenWire.frame(
            ScreenWire.T_DISPLAYS,
            Bytes().u8(current).u8(displays.size).apply { displays.forEach { u16(it.width).u16(it.height).str(it.name) } }.done(),
        )
        is State -> ScreenWire.frame(ScreenWire.T_STATE, Bytes().u8((if (control) 1 else 0) or (if (paused) 2 else 0)).done())
        is ControlReady -> ScreenWire.frame(ScreenWire.T_CONTROL_READY, Bytes().u8(if (ready) 1 else 0).done())
    }

    companion object {
        fun decode(type: Int, p: ByteArray): ServerMsg? {
            val r = Reader(p)
            return when (type) {
                ScreenWire.T_HELLO -> {
                    val version = r.u8()
                    val sdk = r.u16()
                    Hello(version, r.str(), sdk)
                }
                ScreenWire.T_VIDEO_SIZE -> VideoSize(r.u16(), r.u16(), r.u16(), r.u16())
                ScreenWire.T_FRAME -> Frame(r.u8(), r.i64(), r.rest())
                ScreenWire.T_ERROR -> Error(r.str())
                ScreenWire.T_DISPLAYS -> {
                    val current = r.u8()
                    Displays(List(r.u8()) { Display(r.u16(), r.u16(), r.str()) }, current)
                }
                ScreenWire.T_STATE -> r.u8().let { State(it and 1 != 0, it and 2 != 0) }
                ScreenWire.T_CONTROL_READY -> ControlReady(r.u8() == 1)
                else -> null
            }
        }
    }
}

sealed class ControlMsg {
    /** A finger at ([x], [y]) in a [width]×[height] video picture. */
    data class Touch(val action: Int, val x: Int, val y: Int, val width: Int, val height: Int) : ControlMsg()

    /** Wheel notches (positive = up / right) at a point of the picture. */
    data class Scroll(val x: Int, val y: Int, val width: Int, val height: Int, val h: Float, val v: Float) : ControlMsg()

    /** An Android KeyEvent keycode and meta state. */
    data class Key(val down: Boolean, val keyCode: Int, val metaState: Int) : ControlMsg()

    data class Text(val text: String) : ControlMsg()

    data class Button(val button: PhoneButton) : ControlMsg()

    data object KeyFrame : ControlMsg()

    /** Paused: the phone stops sending pictures (the desktop keeps the last one). */
    data class Pause(val paused: Boolean) : ControlMsg()

    /** PC screen on the phone: show display [index]. */
    data class SelectDisplay(val index: Int) : ControlMsg()

    /** PC screen on the phone: press [code] (a [Keys] code) with [mods] ([Mods]) held. */
    data class Tap(val code: Int, val mods: Int) : ControlMsg()

    /** PC screen on the phone: a click with [button] ([MouseButton]) at a picture position. */
    data class Click(val x: Int, val y: Int, val width: Int, val height: Int, val button: Int) : ControlMsg()

    /** First message from a phone that wants to see the computer's screen. */
    data class ViewHello(val version: Int, val name: String, val control: Boolean) : ControlMsg()

    /** First message from a phone that shows its own screen (Basic mode); then it sends [ServerMsg]s. */
    data class SourceHello(val version: Int, val name: String, val model: String) : ControlMsg()

    fun encode(): ByteArray = when (this) {
        is Touch -> ScreenWire.frame(ScreenWire.T_TOUCH, Bytes().u8(action).u16(x).u16(y).u16(width).u16(height).done())
        is Scroll -> ScreenWire.frame(ScreenWire.T_SCROLL, Bytes().u16(x).u16(y).u16(width).u16(height).i32(h.toRawBits()).i32(v.toRawBits()).done())
        is Key -> ScreenWire.frame(ScreenWire.T_KEY, Bytes().u8(if (down) 1 else 0).i32(keyCode).i32(metaState).done())
        is Text -> ScreenWire.frame(ScreenWire.T_TEXT, text.encodeToByteArray())
        is Button -> ScreenWire.frame(ScreenWire.T_BUTTON, Bytes().u8(button.code).done())
        KeyFrame -> ScreenWire.frame(ScreenWire.T_KEY_FRAME, ByteArray(0))
        is Pause -> ScreenWire.frame(ScreenWire.T_PAUSE, Bytes().u8(if (paused) 1 else 0).done())
        is SelectDisplay -> ScreenWire.frame(ScreenWire.T_SELECT_DISPLAY, Bytes().u8(index).done())
        is Tap -> ScreenWire.frame(ScreenWire.T_TAP, Bytes().u8(code).u8(mods).done())
        is Click -> ScreenWire.frame(ScreenWire.T_CLICK, Bytes().u16(x).u16(y).u16(width).u16(height).u8(button).done())
        is ViewHello -> ScreenWire.frame(ScreenWire.T_VIEW_HELLO, Bytes().u8(version).u8(if (control) 1 else 0).str(name).done())
        is SourceHello -> ScreenWire.frame(ScreenWire.T_SOURCE_HELLO, Bytes().u8(version).str(name).str(model).done())
    }

    companion object {
        fun decode(type: Int, p: ByteArray): ControlMsg? {
            val r = Reader(p)
            return when (type) {
                ScreenWire.T_TOUCH -> Touch(r.u8(), r.u16(), r.u16(), r.u16(), r.u16())
                ScreenWire.T_SCROLL -> Scroll(r.u16(), r.u16(), r.u16(), r.u16(), Float.fromBits(r.i32()), Float.fromBits(r.i32()))
                ScreenWire.T_KEY -> Key(r.u8() == 1, r.i32(), r.i32())
                ScreenWire.T_TEXT -> Text(p.decodeToString())
                ScreenWire.T_BUTTON -> PhoneButton.of(r.u8())?.let(::Button)
                ScreenWire.T_KEY_FRAME -> KeyFrame
                ScreenWire.T_PAUSE -> Pause(r.u8() == 1)
                ScreenWire.T_SELECT_DISPLAY -> SelectDisplay(r.u8())
                ScreenWire.T_TAP -> Tap(r.u8(), r.u8())
                ScreenWire.T_CLICK -> Click(r.u16(), r.u16(), r.u16(), r.u16(), r.u8())
                ScreenWire.T_VIEW_HELLO -> {
                    val version = r.u8()
                    val control = r.u8() == 1
                    ViewHello(version, r.str(), control)
                }
                ScreenWire.T_SOURCE_HELLO -> SourceHello(r.u8(), r.str(), r.str())
                else -> null
            }
        }
    }
}

/**
 * Reassembles messages from a byte stream, whatever chunks they arrive in. [feed] returns every
 * complete (type, payload) pair; a message claiming more than [ScreenWire.MAX_MESSAGE_BYTES] throws.
 */
class ScreenFrameReader {
    private var buf = ByteArray(64 * 1024)
    private var len = 0

    fun feed(data: ByteArray, offset: Int = 0, count: Int = data.size): List<Pair<Int, ByteArray>> {
        if (len + count > buf.size) buf = buf.copyOf(maxOf(buf.size * 2, len + count))
        data.copyInto(buf, len, offset, offset + count)
        len += count
        val out = ArrayList<Pair<Int, ByteArray>>()
        var pos = 0
        while (len - pos >= 5) {
            val n = ((buf[pos + 1].toInt() and 0xFF) shl 24) or ((buf[pos + 2].toInt() and 0xFF) shl 16) or
                ((buf[pos + 3].toInt() and 0xFF) shl 8) or (buf[pos + 4].toInt() and 0xFF)
            require(n in 0..ScreenWire.MAX_MESSAGE_BYTES) { "Bad screen message length $n" }
            if (len - pos - 5 < n) break
            out += (buf[pos].toInt() and 0xFF) to buf.copyOfRange(pos + 5, pos + 5 + n)
            pos += 5 + n
        }
        if (pos > 0) {
            buf.copyInto(buf, 0, pos, len)
            len -= pos
        }
        return out
    }
}

private class Bytes(capacity: Int = 32) {
    private var b = ByteArray(capacity)
    private var n = 0

    private fun ensure(k: Int) {
        if (n + k > b.size) b = b.copyOf(maxOf(b.size * 2, n + k))
    }

    fun u8(v: Int) = apply { ensure(1); b[n++] = v.toByte() }
    fun u16(v: Int) = apply { u8(v ushr 8); u8(v) }
    fun i32(v: Int) = apply { u16(v ushr 16); u16(v) }
    fun i64(v: Long) = apply { i32((v ushr 32).toInt()); i32(v.toInt()) }
    fun raw(d: ByteArray) = apply { ensure(d.size); d.copyInto(b, n); n += d.size }
    fun str(s: String) = apply {
        val d = PacketCodec.utf8Prefix(s, 255)
        u8(d.size); raw(d)
    }
    fun done(): ByteArray = b.copyOf(n)
}

private class Reader(private val b: ByteArray) {
    private var p = 0
    fun u8(): Int {
        require(p < b.size) { "Short screen message" }
        return b[p++].toInt() and 0xFF
    }
    fun u16(): Int = (u8() shl 8) or u8()
    fun i32(): Int = (u16() shl 16) or u16()
    fun i64(): Long = (i32().toLong() shl 32) or (i32().toLong() and 0xFFFF_FFFFL)
    fun str(): String {
        val k = u8()
        require(p + k <= b.size) { "Short screen message" }
        return b.decodeToString(p, p + k).also { p += k }
    }
    fun rest(): ByteArray = b.copyOfRange(p, b.size).also { p = b.size }
}
