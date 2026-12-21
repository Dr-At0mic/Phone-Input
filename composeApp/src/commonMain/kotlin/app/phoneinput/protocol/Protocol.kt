package app.phoneinput.protocol

/**
 * PhoneInput wire protocol (UDP, big-endian header, little-endian PCM).
 *
 * Every datagram starts with a 4-byte header: 'P' 'I' <version> <type>.
 * The phone discovers computers by broadcasting [Packet.Discover] to [DISCOVERY_PORT];
 * each desktop answers with [Packet.Announce]. Streaming happens on [AUDIO_PORT]:
 * Hello → HelloAck, then a stream of Audio frames plus Ping/Pong once per second.
 * Several phones may be connected; the desktop plays one (the active one) and tells each
 * phone its role with [Packet.State], sent on every change and after each Pong.
 */
object PhoneInputProtocol {
    const val VERSION = 2
    const val AUDIO_PORT = 5823
    const val DISCOVERY_PORT = 5824

    /**
     * USB: TCP on the computer's loopback, reached from the phone through `adb reverse`
     * (adb only forwards TCP). Packets are framed as <u16 length><packet>.
     */
    const val USB_PORT = 5825

    /** HTTPS + WebSocket for the browser mic page (desktop app; phones without the app). */
    const val BROWSER_PORT = 5827

    /**
     * Bluetooth: an RFCOMM stream from the phone to the (already paired) computer, framed like USB.
     * Windows advertises this service UUID over SDP. BlueZ only allows SDP records through D-Bus,
     * so on Linux the desktop listens on the first free channel of [BLUETOOTH_CHANNELS] and the
     * phone tries them in order.
     */
    const val BLUETOOTH_SERVICE_UUID = "5f1d6c2a-8b3e-4a7d-9c55-2e7b1f0a9d43"
    val BLUETOOTH_CHANNELS = listOf(22, 23, 24, 25)

    const val SAMPLE_RATE = 48_000
    const val CHANNELS = 1

    /** 10 ms of mono audio at [SAMPLE_RATE]. */
    const val FRAME_SAMPLES = 480
    const val FRAME_MS = 10

    /** The phone treats the link as lost after this long without a Pong, and says Hello again. */
    const val SESSION_TIMEOUT_MS = 3_000L

    /**
     * The computer keeps a silent session this long before ending it. Longer than
     * [SESSION_TIMEOUT_MS] on purpose: Wi-Fi can drop every packet between phone and computer for
     * several seconds (e.g. a failed TDLS direct-link setup), and a phone that comes back within
     * this window resumes its session (active device, mouse permission) instead of reconnecting.
     */
    const val HOST_SESSION_TIMEOUT_MS = 15_000L

    const val MAX_PACKET_BYTES = 1500

    /**
     * Bitrate for [Codec.Opus]: about 12 KB/s instead of 96 KB/s of PCM, which is what lets
     * Bluetooth (and adb tunnels) keep up without stalls.
     */
    const val OPUS_BITRATE = 96_000

    /** Computer → phone audio ("use the phone as a speaker"): always Opus, stereo. */
    const val SPEAKER_CHANNELS = 2
    const val SPEAKER_BITRATE = 128_000
    const val MAX_NAME_CHARS = 64
}

enum class HostOs(val code: Int, val label: String) {
    Unknown(0, "Computer"),
    Windows(1, "Windows"),
    Linux(2, "Linux"),
    MacOs(3, "macOS");

    companion object {
        fun of(code: Int): HostOs = entries.firstOrNull { it.code == code } ?: Unknown
    }
}

/**
 * Audio encodings. The phone offers what it can send in [Packet.Hello.codecs] (a bit set) and the
 * computer picks one in [Packet.HelloAck.codec]. Both fields are optional trailing bytes, so older
 * builds simply see PCM.
 */
enum class Codec(val id: Int, val label: String) {
    Pcm(0, "PCM"),
    Opus(1, "Opus");

    val bit: Int get() = 1 shl id

    companion object {
        fun of(id: Int): Codec = entries.firstOrNull { it.id == id } ?: Pcm
    }
}

sealed class Packet {
    data class Discover(val nonce: Int) : Packet()

    data class Announce(val nonce: Int, val audioPort: Int, val os: HostOs, val name: String) : Packet()

    data class Hello(
        val sessionId: Int,
        val sampleRate: Int,
        val channels: Int,
        val deviceName: String,
        /** Bit set of [Codec.bit]; PCM is always supported. */
        val codecs: Int = Codec.Pcm.bit,
    ) : Packet()

    data class HelloAck(val sessionId: Int, val accepted: Boolean, val codec: Codec = Codec.Pcm) : Packet()

    class Audio(val sessionId: Int, val seq: Int, val samples: ShortArray) : Packet()

    /** One [PhoneInputProtocol.FRAME_MS] frame compressed with Opus. */
    class OpusAudio(val sessionId: Int, val seq: Int, val data: ByteArray) : Packet()

    /** [rttMs]: the phone's last measured round trip, so the computer can show it (optional, newer phones). */
    data class Ping(val sessionId: Int, val timestampMs: Long, val rttMs: Int? = null) : Packet()

    /**
     * [bufferMs] and [lossPermille]: how the computer's buffer is doing with this phone's audio
     * (optional; only for the phone that is the active microphone, on newer computers).
     */
    data class Pong(val sessionId: Int, val timestampMs: Long, val bufferMs: Int? = null, val lossPermille: Int? = null) : Packet()

    data class Bye(val sessionId: Int) : Packet()

    /** Desktop → phone: whether this phone is the one currently feeding the virtual microphone. */
    data class State(val sessionId: Int, val active: Boolean) : Packet()

    /** Phone → desktop: start/stop sending the computer's audio to this phone. Repeated every second while on. */
    data class SpeakerRequest(val sessionId: Int, val on: Boolean) : Packet()

    /** Desktop → phone: one 10 ms frame of the computer's audio, Opus stereo. */
    class SpeakerAudio(val sessionId: Int, val seq: Int, val data: ByteArray) : Packet()

    /** Desktop → phone: whether computer audio is being sent; [message] explains a failure. */
    data class SpeakerState(val sessionId: Int, val on: Boolean, val message: String) : Packet()

    /**
     * Phone → desktop: pointer motion ([dx], [dy] in pixels), scrolling ([scrollX], [scrollY] in
     * 1/120 of a wheel notch) and recent discrete [events] (repeated; see [InputEvent]).
     */
    class Input(
        val sessionId: Int,
        val dx: Int,
        val dy: Int,
        val scrollX: Int,
        val scrollY: Int,
        val events: List<InputEvent>,
    ) : Packet()

    /** Phone → desktop: asks to control the mouse and keyboard. [clientId] stays the same across sessions. */
    data class InputRequest(val sessionId: Int, val clientId: String) : Packet()

    /** Desktop → phone: answer to [InputRequest] (and to [Input] while not allowed). */
    data class InputState(val sessionId: Int, val access: InputAccess, val message: String) : Packet()

    /**
     * Desktop → phone: asks to show this phone's screen on the computer (and, with [control], to
     * use it with the computer's mouse and keyboard). Repeated every second until answered.
     */
    data class ScreenAsk(val sessionId: Int, val requestId: Int, val control: Boolean) : Packet()

    /** Phone → desktop: the user's answer. [model] (Build.MODEL) picks the phone among adb devices. */
    data class ScreenAnswer(
        val sessionId: Int,
        val requestId: Int,
        val allow: Boolean,
        val control: Boolean,
        val model: String,
        /** Basic mode: the phone sends its own screen to [ScreenWire.SCREEN_PORT] (no adb). */
        val basic: Boolean = false,
    ) : Packet()

    /** Desktop → phone: whether the screen is being shown, sent on change and every second while on. */
    data class ScreenState(val sessionId: Int, val on: Boolean, val control: Boolean, val paused: Boolean, val message: String) : Packet()

    /** Phone → desktop: the user changed sharing on the phone (Stop, Pause, Control switch). */
    data class ScreenCommand(val sessionId: Int, val stop: Boolean, val control: Boolean, val paused: Boolean) : Packet()

    /** Phone → computer: open this phone's screen now (the user tapped it on the phone, so it won't ask again). */
    data class ScreenOffer(val sessionId: Int) : Packet()

    /** Phone → computer: the phone's own sound (Opus, like [SpeakerAudio]) to play on the computer. */
    class PhoneAudio(val sessionId: Int, val seq: Int, val data: ByteArray) : Packet()

    /**
     * Phone → desktop: this phone wants a virtual controller ([on]) or is done with it. Repeated every
     * second while the controller screen is open.
     */
    data class PadRequest(val sessionId: Int, val on: Boolean) : Packet()

    /** Phone → desktop: the controller's whole state. [seq] is 16-bit, wrapping; older ones are ignored. */
    data class PadUpdate(val sessionId: Int, val seq: Int, val state: PadState) : Packet()

    /** Desktop → phone: answer to [PadRequest]. [player]: 1–4, or 0 when unknown. */
    data class PadInfo(val sessionId: Int, val status: PadStatus, val player: Int, val message: String) : Packet()

    /** Desktop → phone: vibration from the game (0..255 each); repeated while it lasts. */
    data class PadRumble(val sessionId: Int, val strong: Int, val weak: Int) : Packet()

    /** Measures the controller's delay: the desktop sends the packet back at once. */
    data class PadPing(val sessionId: Int, val timestampNs: Long) : Packet()
}

object PacketCodec {
    private const val MAGIC_0 = 'P'.code
    private const val MAGIC_1 = 'I'.code

    private const val TYPE_DISCOVER = 1
    private const val TYPE_ANNOUNCE = 2
    private const val TYPE_HELLO = 3
    private const val TYPE_HELLO_ACK = 4
    private const val TYPE_AUDIO = 5
    private const val TYPE_PING = 6
    private const val TYPE_PONG = 7
    private const val TYPE_BYE = 8
    private const val TYPE_STATE = 9
    private const val TYPE_OPUS_AUDIO = 10
    private const val TYPE_SPEAKER_REQUEST = 11
    private const val TYPE_SPEAKER_AUDIO = 12
    private const val TYPE_SPEAKER_STATE = 13
    private const val TYPE_INPUT = 14
    private const val TYPE_INPUT_REQUEST = 15
    private const val TYPE_INPUT_STATE = 16
    private const val TYPE_SCREEN_ASK = 17
    private const val TYPE_SCREEN_ANSWER = 18
    private const val TYPE_SCREEN_STATE = 19
    private const val TYPE_SCREEN_COMMAND = 20
    private const val TYPE_SCREEN_OFFER = 21
    private const val TYPE_PHONE_AUDIO = 22
    private const val TYPE_PAD_REQUEST = 23
    private const val TYPE_PAD_UPDATE = 24
    private const val TYPE_PAD_INFO = 25
    private const val TYPE_PAD_RUMBLE = 26
    private const val TYPE_PAD_PING = 27

    private const val EV_BUTTON = 1
    private const val EV_KEY = 2
    private const val EV_TAP = 3
    private const val EV_TEXT = 4
    private const val EV_ACTION = 5

    /** Longest text one [InputEvent.Text] carries, in UTF-8 bytes; the phone splits longer text. */
    const val MAX_TEXT_BYTES = 200

    fun encode(packet: Packet): ByteArray {
        val w = ByteWriter(PhoneInputProtocol.MAX_PACKET_BYTES.coerceAtLeast(sizeHint(packet)))
        w.u8(MAGIC_0)
        w.u8(MAGIC_1)
        w.u8(PhoneInputProtocol.VERSION)
        when (packet) {
            is Packet.Discover -> {
                w.u8(TYPE_DISCOVER)
                w.i32(packet.nonce)
            }
            is Packet.Announce -> {
                w.u8(TYPE_ANNOUNCE)
                w.i32(packet.nonce)
                w.u16(packet.audioPort)
                w.u8(packet.os.code)
                w.str(packet.name)
            }
            is Packet.Hello -> {
                w.u8(TYPE_HELLO)
                w.i32(packet.sessionId)
                w.i32(packet.sampleRate)
                w.u8(packet.channels)
                w.str(packet.deviceName)
                w.u8(packet.codecs)
            }
            is Packet.HelloAck -> {
                w.u8(TYPE_HELLO_ACK)
                w.i32(packet.sessionId)
                w.u8(if (packet.accepted) 1 else 0)
                w.u8(packet.codec.id)
            }
            is Packet.Audio -> {
                w.u8(TYPE_AUDIO)
                w.i32(packet.sessionId)
                w.i32(packet.seq)
                w.pcm16le(packet.samples)
            }
            is Packet.SpeakerRequest -> {
                w.u8(TYPE_SPEAKER_REQUEST)
                w.i32(packet.sessionId)
                w.u8(if (packet.on) 1 else 0)
            }
            is Packet.SpeakerAudio -> {
                w.u8(TYPE_SPEAKER_AUDIO)
                w.i32(packet.sessionId)
                w.i32(packet.seq)
                w.bytes(packet.data)
            }
            is Packet.SpeakerState -> {
                w.u8(TYPE_SPEAKER_STATE)
                w.i32(packet.sessionId)
                w.u8(if (packet.on) 1 else 0)
                w.str(packet.message)
            }
            is Packet.OpusAudio -> {
                w.u8(TYPE_OPUS_AUDIO)
                w.i32(packet.sessionId)
                w.i32(packet.seq)
                w.bytes(packet.data)
            }
            is Packet.Ping -> {
                w.u8(TYPE_PING)
                w.i32(packet.sessionId)
                w.i64(packet.timestampMs)
                packet.rttMs?.let { w.i32(it) }
            }
            is Packet.Pong -> {
                w.u8(TYPE_PONG)
                w.i32(packet.sessionId)
                w.i64(packet.timestampMs)
                if (packet.bufferMs != null && packet.lossPermille != null) {
                    w.i32(packet.bufferMs)
                    w.i32(packet.lossPermille)
                }
            }
            is Packet.Bye -> {
                w.u8(TYPE_BYE)
                w.i32(packet.sessionId)
            }
            is Packet.State -> {
                w.u8(TYPE_STATE)
                w.i32(packet.sessionId)
                w.u8(if (packet.active) 1 else 0)
            }
            is Packet.Input -> {
                w.u8(TYPE_INPUT)
                w.i32(packet.sessionId)
                w.s16(packet.dx)
                w.s16(packet.dy)
                w.s16(packet.scrollX)
                w.s16(packet.scrollY)
                w.u8(packet.events.size)
                packet.events.forEach { writeEvent(w, it) }
            }
            is Packet.InputRequest -> {
                w.u8(TYPE_INPUT_REQUEST)
                w.i32(packet.sessionId)
                w.str(packet.clientId)
            }
            is Packet.InputState -> {
                w.u8(TYPE_INPUT_STATE)
                w.i32(packet.sessionId)
                w.u8(packet.access.code)
                w.longStr(packet.message)
            }
            is Packet.ScreenAsk -> {
                w.u8(TYPE_SCREEN_ASK)
                w.i32(packet.sessionId)
                w.i32(packet.requestId)
                w.u8(if (packet.control) 1 else 0)
            }
            is Packet.ScreenAnswer -> {
                w.u8(TYPE_SCREEN_ANSWER)
                w.i32(packet.sessionId)
                w.i32(packet.requestId)
                w.u8((if (packet.allow) 1 else 0) or (if (packet.control) 2 else 0) or (if (packet.basic) 4 else 0))
                w.str(packet.model)
            }
            is Packet.ScreenState -> {
                w.u8(TYPE_SCREEN_STATE)
                w.i32(packet.sessionId)
                w.u8((if (packet.on) 1 else 0) or (if (packet.control) 2 else 0) or (if (packet.paused) 4 else 0))
                w.longStr(packet.message)
            }
            is Packet.ScreenCommand -> {
                w.u8(TYPE_SCREEN_COMMAND)
                w.i32(packet.sessionId)
                w.u8((if (packet.stop) 1 else 0) or (if (packet.control) 2 else 0) or (if (packet.paused) 4 else 0))
            }
            is Packet.ScreenOffer -> {
                w.u8(TYPE_SCREEN_OFFER)
                w.i32(packet.sessionId)
            }
            is Packet.PhoneAudio -> {
                w.u8(TYPE_PHONE_AUDIO)
                w.i32(packet.sessionId)
                w.i32(packet.seq)
                w.bytes(packet.data)
            }
            is Packet.PadRequest -> {
                w.u8(TYPE_PAD_REQUEST)
                w.i32(packet.sessionId)
                w.u8(if (packet.on) 1 else 0)
            }
            is Packet.PadUpdate -> {
                w.u8(TYPE_PAD_UPDATE)
                w.i32(packet.sessionId)
                w.u16(packet.seq and 0xFFFF)
                val s = packet.state
                w.u16(s.buttons)
                w.s16(s.lx)
                w.s16(s.ly)
                w.s16(s.rx)
                w.s16(s.ry)
                w.u8(s.lt)
                w.u8(s.rt)
            }
            is Packet.PadInfo -> {
                w.u8(TYPE_PAD_INFO)
                w.i32(packet.sessionId)
                w.u8(packet.status.code)
                w.u8(packet.player)
                w.longStr(packet.message)
            }
            is Packet.PadRumble -> {
                w.u8(TYPE_PAD_RUMBLE)
                w.i32(packet.sessionId)
                w.u8(packet.strong)
                w.u8(packet.weak)
            }
            is Packet.PadPing -> {
                w.u8(TYPE_PAD_PING)
                w.i32(packet.sessionId)
                w.i64(packet.timestampNs)
            }
        }
        return w.toByteArray()
    }

    /** Returns null for anything that is not a well-formed PhoneInput packet of our version. */
    fun decode(data: ByteArray, length: Int = data.size): Packet? = try {
        val r = ByteReader(data, length.coerceAtMost(data.size))
        if (r.u8() != MAGIC_0 || r.u8() != MAGIC_1 || r.u8() != PhoneInputProtocol.VERSION) {
            null
        } else {
            when (r.u8()) {
                TYPE_DISCOVER -> Packet.Discover(r.i32())
                TYPE_ANNOUNCE -> Packet.Announce(r.i32(), r.u16(), HostOs.of(r.u8()), r.str())
                TYPE_HELLO -> Packet.Hello(r.i32(), r.i32(), r.u8(), r.str(), (r.optU8() ?: 0) or Codec.Pcm.bit)
                TYPE_HELLO_ACK -> Packet.HelloAck(r.i32(), r.u8() == 1, Codec.of(r.optU8() ?: Codec.Pcm.id))
                TYPE_AUDIO -> Packet.Audio(r.i32(), r.i32(), r.pcm16le())
                TYPE_OPUS_AUDIO -> Packet.OpusAudio(r.i32(), r.i32(), r.rest())
                TYPE_SPEAKER_REQUEST -> Packet.SpeakerRequest(r.i32(), r.u8() == 1)
                TYPE_SPEAKER_AUDIO -> Packet.SpeakerAudio(r.i32(), r.i32(), r.rest())
                TYPE_SCREEN_OFFER -> Packet.ScreenOffer(r.i32())
                TYPE_PHONE_AUDIO -> Packet.PhoneAudio(r.i32(), r.i32(), r.rest())
                TYPE_SPEAKER_STATE -> Packet.SpeakerState(r.i32(), r.u8() == 1, r.str())
                TYPE_PING -> Packet.Ping(r.i32(), r.i64(), r.optI32())
                TYPE_PONG -> {
                    val id = r.i32()
                    val ts = r.i64()
                    val bufferMs = r.optI32()
                    Packet.Pong(id, ts, bufferMs, if (bufferMs != null) r.optI32() else null)
                }
                TYPE_BYE -> Packet.Bye(r.i32())
                TYPE_STATE -> Packet.State(r.i32(), r.u8() == 1)
                TYPE_INPUT -> {
                    val id = r.i32()
                    val dx = r.s16()
                    val dy = r.s16()
                    val sx = r.s16()
                    val sy = r.s16()
                    val n = r.u8()
                    Packet.Input(id, dx, dy, sx, sy, List(n) { readEvent(r) }.filterNotNull())
                }
                TYPE_INPUT_REQUEST -> Packet.InputRequest(r.i32(), r.str())
                TYPE_INPUT_STATE -> Packet.InputState(r.i32(), InputAccess.of(r.u8()), r.longStr())
                TYPE_SCREEN_ASK -> Packet.ScreenAsk(r.i32(), r.i32(), r.u8() == 1)
                TYPE_SCREEN_ANSWER -> {
                    val id = r.i32()
                    val req = r.i32()
                    val f = r.u8()
                    Packet.ScreenAnswer(id, req, f and 1 != 0, f and 2 != 0, r.str(), basic = f and 4 != 0)
                }
                TYPE_SCREEN_STATE -> {
                    val id = r.i32()
                    val f = r.u8()
                    Packet.ScreenState(id, f and 1 != 0, f and 2 != 0, f and 4 != 0, r.longStr())
                }
                TYPE_SCREEN_COMMAND -> {
                    val id = r.i32()
                    val f = r.u8()
                    Packet.ScreenCommand(id, f and 1 != 0, f and 2 != 0, f and 4 != 0)
                }
                TYPE_PAD_REQUEST -> Packet.PadRequest(r.i32(), r.u8() == 1)
                TYPE_PAD_UPDATE -> Packet.PadUpdate(
                    r.i32(), r.u16(),
                    PadState(buttons = r.u16(), lx = r.s16(), ly = r.s16(), rx = r.s16(), ry = r.s16(), lt = r.u8(), rt = r.u8()),
                )
                TYPE_PAD_INFO -> Packet.PadInfo(r.i32(), PadStatus.of(r.u8()), r.u8(), r.longStr())
                TYPE_PAD_RUMBLE -> Packet.PadRumble(r.i32(), r.u8(), r.u8())
                TYPE_PAD_PING -> Packet.PadPing(r.i32(), r.i64())
                else -> null
            }
        }
    } catch (_: MalformedPacketException) {
        null
    }

    /** id u16, kind u8, payload length u8, payload: unknown kinds can be skipped. */
    private fun writeEvent(w: ByteWriter, e: InputEvent) {
        w.u16(e.id and 0xFFFF)
        when (e) {
            is InputEvent.Button -> { w.u8(EV_BUTTON); w.u8(2); w.u8(e.button); w.u8(if (e.down) 1 else 0) }
            is InputEvent.Key -> { w.u8(EV_KEY); w.u8(3); w.u16(e.code); w.u8(if (e.down) 1 else 0) }
            is InputEvent.Tap -> { w.u8(EV_TAP); w.u8(3); w.u16(e.code); w.u8(e.mods) }
            is InputEvent.Text -> {
                val bytes = utf8Prefix(e.text, MAX_TEXT_BYTES)
                w.u8(EV_TEXT)
                w.u8(bytes.size)
                w.bytes(bytes)
            }
            is InputEvent.Action -> { w.u8(EV_ACTION); w.u8(1); w.u8(e.action.code) }
        }
    }

    private fun readEvent(r: ByteReader): InputEvent? {
        val id = r.u16()
        val kind = r.u8()
        val len = r.u8()
        val payload = r.take(len)
        val p = ByteReader(payload, payload.size)
        return when (kind) {
            EV_BUTTON -> InputEvent.Button(id, p.u8(), p.u8() == 1)
            EV_KEY -> InputEvent.Key(id, p.u16(), p.u8() == 1)
            EV_TAP -> InputEvent.Tap(id, p.u16(), p.u8())
            EV_TEXT -> InputEvent.Text(id, payload.decodeToString())
            EV_ACTION -> InputAction.of(p.u8())?.let { InputEvent.Action(id, it) }
            else -> null
        }
    }

    /** At most [max] bytes of [s] in UTF-8, cut on a character boundary. */
    fun utf8Prefix(s: String, max: Int): ByteArray {
        val bytes = s.encodeToByteArray()
        if (bytes.size <= max) return bytes
        var end = max
        while (end > 0 && (bytes[end].toInt() and 0xC0) == 0x80) end--
        return bytes.copyOf(end)
    }

    /** Encoded size of one event, so the phone can keep packets under the MTU. */
    fun eventSize(e: InputEvent): Int = 4 + when (e) {
        is InputEvent.Button -> 2
        is InputEvent.Key, is InputEvent.Tap -> 3
        is InputEvent.Text -> utf8Prefix(e.text, MAX_TEXT_BYTES).size
        is InputEvent.Action -> 1
    }

    private fun sizeHint(packet: Packet): Int = when (packet) {
        is Packet.Audio -> 12 + packet.samples.size * 2
        is Packet.OpusAudio -> 12 + packet.data.size
        is Packet.SpeakerAudio -> 12 + packet.data.size
        is Packet.PhoneAudio -> 12 + packet.data.size
        else -> 0
    }
}

private class MalformedPacketException : Exception()

private class ByteWriter(capacity: Int) {
    private val buf = ByteArray(capacity)
    private var size = 0

    fun u8(v: Int) {
        buf[size++] = v.toByte()
    }

    fun u16(v: Int) {
        u8(v ushr 8)
        u8(v)
    }

    fun s16(v: Int) = u16(v.coerceIn(-32768, 32767) and 0xFFFF)

    /** Up to 255 UTF-8 bytes (messages longer than a name). */
    fun longStr(s: String) {
        val data = PacketCodec.utf8Prefix(s, 255)
        u8(data.size)
        bytes(data)
    }

    fun i32(v: Int) {
        u8(v ushr 24)
        u8(v ushr 16)
        u8(v ushr 8)
        u8(v)
    }

    fun i64(v: Long) {
        i32((v ushr 32).toInt())
        i32(v.toInt())
    }

    fun str(s: String) {
        var bytes = s.take(PhoneInputProtocol.MAX_NAME_CHARS).encodeToByteArray()
        if (bytes.size > 255) bytes = bytes.copyOf(255)
        u8(bytes.size)
        bytes.copyInto(buf, size)
        size += bytes.size
    }

    fun bytes(data: ByteArray) {
        data.copyInto(buf, size)
        size += data.size
    }

    fun pcm16le(samples: ShortArray) {
        for (s in samples) {
            val v = s.toInt()
            buf[size++] = v.toByte()
            buf[size++] = (v shr 8).toByte()
        }
    }

    fun toByteArray(): ByteArray = buf.copyOf(size)
}

private class ByteReader(private val buf: ByteArray, private val end: Int) {
    private var pos = 0

    private fun need(n: Int) {
        if (end - pos < n) throw MalformedPacketException()
    }

    fun u8(): Int {
        need(1)
        return buf[pos++].toInt() and 0xFF
    }

    /** A trailing field added in a later build; null when the sender didn't include it. */
    fun optU8(): Int? = if (pos < end) u8() else null

    /** Like [optU8], for a 32-bit trailing field. */
    fun optI32(): Int? = if (end - pos >= 4) i32() else null

    fun u16(): Int = (u8() shl 8) or u8()

    fun s16(): Int = u16().toShort().toInt()

    fun longStr(): String = str()

    fun take(n: Int): ByteArray {
        need(n)
        return buf.copyOfRange(pos, pos + n).also { pos += n }
    }

    fun i32(): Int = (u8() shl 24) or (u8() shl 16) or (u8() shl 8) or u8()

    fun i64(): Long = (i32().toLong() shl 32) or (i32().toLong() and 0xFFFF_FFFFL)

    fun str(): String {
        val n = u8()
        need(n)
        val s = buf.decodeToString(pos, pos + n)
        pos += n
        return s
    }

    fun rest(): ByteArray = buf.copyOfRange(pos, end).also { pos = end }

    fun pcm16le(): ShortArray {
        val bytes = end - pos
        if (bytes % 2 != 0) throw MalformedPacketException()
        val out = ShortArray(bytes / 2)
        for (i in out.indices) {
            val lo = buf[pos++].toInt() and 0xFF
            val hi = buf[pos++].toInt()
            out[i] = ((hi shl 8) or lo).toShort()
        }
        return out
    }
}
