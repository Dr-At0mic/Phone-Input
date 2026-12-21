package app.phoneinput.desktop.pad

import app.phoneinput.desktop.Log
import app.phoneinput.desktop.input.LinuxUinput
import app.phoneinput.protocol.PadButton
import app.phoneinput.protocol.PadState
import app.phoneinput.protocol.PadStatus
import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.NativeLong
import com.sun.jna.Pointer
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/**
 * Controllers through /dev/uinput with the same buttons, axes and ids as the kernel's own Xbox 360
 * driver (xpad), so games and Steam recognize them. Needs the same one-time access as [LinuxUinput].
 */
internal class UinputPads : PadBackend {
    @Suppress("FunctionName")
    private interface LibC : Library {
        fun open(path: String, flags: Int): Int
        fun ioctl(fd: Int, request: NativeLong, value: Int): Int
        fun ioctl(fd: Int, request: NativeLong, value: Pointer?): Int
        fun write(fd: Int, buf: Pointer, count: Long): Long
        fun read(fd: Int, buf: Pointer, count: Long): Long
        fun poll(fds: Pointer, count: NativeLong, timeoutMs: Int): Int
        fun close(fd: Int): Int
    }

    private val libc: LibC by lazy { Native.load("c", LibC::class.java) }

    override fun availability(): Pair<PadStatus, String> {
        val dev = File(DEVICE)
        return when {
            !dev.exists() -> PadStatus.Failed to "This computer has no $DEVICE (the uinput kernel module isn't loaded)."
            !dev.canWrite() -> PadStatus.Failed to LinuxUinput.NO_ACCESS
            else -> PadStatus.Ready to ""
        }
    }

    override fun plug(onRumble: (Int, Int) -> Unit): PadDevice {
        val c = libc
        val fd = c.open(DEVICE, O_RDWR or O_NONBLOCK)
        if (fd < 0) throw IllegalStateException("Couldn't open $DEVICE (error ${Native.getLastError()})")
        fun check(r: Int, what: String) {
            if (r < 0) {
                val err = Native.getLastError()
                c.close(fd)
                throw IllegalStateException("uinput $what failed (error $err)")
            }
        }
        check(c.ioctl(fd, NativeLong(UI_SET_EVBIT), EV_KEY), "EV_KEY")
        BUTTONS.forEach { (_, code) -> check(c.ioctl(fd, NativeLong(UI_SET_KEYBIT), code), "button $code") }
        check(c.ioctl(fd, NativeLong(UI_SET_EVBIT), EV_ABS), "EV_ABS")
        fun axis(code: Int, min: Int, max: Int, fuzz: Int = 0, flat: Int = 0) {
            // struct uinput_abs_setup { u16 code; input_absinfo { value, min, max, fuzz, flat, resolution } s32 x6 }
            val a = Memory(28).apply {
                clear()
                setShort(0, code.toShort())
                setInt(8, min)
                setInt(12, max)
                setInt(16, fuzz)
                setInt(20, flat)
            }
            check(c.ioctl(fd, NativeLong(UI_SET_ABSBIT), code), "axis $code")
            check(c.ioctl(fd, NativeLong(UI_ABS_SETUP), a), "axis $code setup")
        }
        for (a in listOf(ABS_X, ABS_Y, ABS_RX, ABS_RY)) axis(a, -32768, 32767, fuzz = 16, flat = 128)
        for (a in listOf(ABS_Z, ABS_RZ)) axis(a, 0, 255)
        for (a in listOf(ABS_HAT0X, ABS_HAT0Y)) axis(a, -1, 1)
        check(c.ioctl(fd, NativeLong(UI_SET_EVBIT), EV_FF), "EV_FF")
        check(c.ioctl(fd, NativeLong(UI_SET_FFBIT), FF_RUMBLE), "rumble")
        // struct uinput_setup { input_id { bustype, vendor, product, version } u16 x4; char name[80]; u32 ff_effects_max; }
        val setup = Memory(92).apply {
            clear()
            setShort(0, BUS_USB.toShort())
            setShort(2, 0x045e.toShort())
            setShort(4, 0x028e.toShort())
            setShort(6, 0x0110.toShort())
            val name = NAME.encodeToByteArray()
            write(8, name, 0, name.size)
            setInt(88, MAX_EFFECTS)
        }
        check(c.ioctl(fd, NativeLong(UI_DEV_SETUP), setup), "setup")
        check(c.ioctl(fd, NativeLong(UI_DEV_CREATE), 0), "create")
        return Pad(fd, onRumble)
    }

    /** A vibration a game stored: its strength and how long one play lasts (0 = until stopped). */
    private class Effect(val strong: Int, val weak: Int, val lengthMs: Int, var untilMs: Long)

    private inner class Pad(private val fd: Int, private val onRumble: (Int, Int) -> Unit) : PadDevice {
        override val player = 0
        private val events = Memory(EVENT_SIZE * 32L)
        private var queued = 0
        private var last = PadState.Neutral
        private val closed = AtomicBoolean()
        private val reader = thread(name = "pi-pad-rumble", isDaemon = true) {
            runCatching { rumbleLoop() }.onFailure { Log.w("Controller rumble stopped: ${it.message}") }
        }

        private fun ev(type: Int, code: Int, value: Int) {
            val o = queued++ * EVENT_SIZE.toLong()
            events.setLong(o, 0)
            events.setLong(o + 8, 0)
            events.setShort(o + 16, type.toShort())
            events.setShort(o + 18, code.toShort())
            events.setInt(o + 20, value)
        }

        @Synchronized
        override fun update(state: PadState) {
            if (closed.get()) return
            val changed = state.buttons xor last.buttons
            for ((bit, code) in BUTTONS) if (changed and bit != 0) ev(EV_KEY, code, if (state.buttons and bit != 0) 1 else 0)
            fun abs(code: Int, old: Int, new: Int) {
                if (old != new) ev(EV_ABS, code, new)
            }
            abs(ABS_HAT0X, hat(last, PadButton.LEFT, PadButton.RIGHT), hat(state, PadButton.LEFT, PadButton.RIGHT))
            abs(ABS_HAT0Y, hat(last, PadButton.UP, PadButton.DOWN), hat(state, PadButton.UP, PadButton.DOWN))
            abs(ABS_X, last.lx, state.lx)
            abs(ABS_Y, flip(last.ly), flip(state.ly))
            abs(ABS_RX, last.rx, state.rx)
            abs(ABS_RY, flip(last.ry), flip(state.ry))
            abs(ABS_Z, last.lt, state.lt)
            abs(ABS_RZ, last.rt, state.rt)
            last = state
            if (queued == 0) return
            ev(EV_SYN, 0, 0)
            val n = queued
            queued = 0
            if (libc.write(fd, events, n * EVENT_SIZE.toLong()) < 0) {
                throw IllegalStateException("uinput write failed (error ${Native.getLastError()})")
            }
        }

        /** evdev's y axes point down. The complement keeps -32768 in range, as xpad does it. */
        private fun flip(y: Int) = if (y == 0) 0 else y.inv()

        private fun hat(s: PadState, negative: Int, positive: Int): Int =
            (if (s.buttons and positive != 0) 1 else 0) - (if (s.buttons and negative != 0) 1 else 0)

        /** Games store effects in the device, then play and stop them; the kernel asks us to handle each step. */
        private fun rumbleLoop() {
            val fds = Memory(8).apply {
                setInt(0, fd)
                setShort(4, POLLIN)
                setShort(6, 0)
            }
            val buf = Memory(EVENT_SIZE.toLong())
            val upload = Memory(UPLOAD_SIZE)
            val erase = Memory(12)
            val effects = HashMap<Int, Effect>()
            var gain = 0xFFFF
            var sent = 0 to 0
            while (!closed.get()) {
                libc.poll(fds, NativeLong(1), 20)
                while (!closed.get() && libc.read(fd, buf, EVENT_SIZE.toLong()) == EVENT_SIZE.toLong()) {
                    val type = buf.getShort(16).toInt() and 0xFFFF
                    val code = buf.getShort(18).toInt() and 0xFFFF
                    val value = buf.getInt(20)
                    when {
                        type == EV_UINPUT && code == UI_FF_UPLOAD -> {
                            // struct uinput_ff_upload { u32 request_id; s32 retval; ff_effect effect; ff_effect old }
                            upload.clear()
                            upload.setInt(0, value)
                            if (libc.ioctl(fd, NativeLong(UI_BEGIN_FF_UPLOAD), upload) < 0) continue
                            val id = upload.getShort(EFFECT + 2).toInt()
                            if (upload.getShort(EFFECT).toInt() == FF_RUMBLE) {
                                effects[id] = Effect(
                                    strong = upload.getShort(EFFECT + 16).toInt() and 0xFFFF,
                                    weak = upload.getShort(EFFECT + 18).toInt() and 0xFFFF,
                                    lengthMs = upload.getShort(EFFECT + 10).toInt() and 0xFFFF,
                                    // Games change an effect while it plays.
                                    untilMs = effects[id]?.untilMs ?: 0L,
                                )
                            }
                            upload.setInt(4, 0)
                            libc.ioctl(fd, NativeLong(UI_END_FF_UPLOAD), upload)
                        }
                        type == EV_UINPUT && code == UI_FF_ERASE -> {
                            erase.clear()
                            erase.setInt(0, value)
                            if (libc.ioctl(fd, NativeLong(UI_BEGIN_FF_ERASE), erase) < 0) continue
                            effects.remove(erase.getInt(8))
                            erase.setInt(4, 0)
                            libc.ioctl(fd, NativeLong(UI_END_FF_ERASE), erase)
                        }
                        type == EV_FF && code == FF_GAIN -> gain = value.coerceIn(0, 0xFFFF)
                        type == EV_FF -> effects[code]?.let {
                            it.untilMs = when {
                                value <= 0 -> 0L
                                it.lengthMs == 0 -> Long.MAX_VALUE
                                else -> now() + it.lengthMs.toLong() * value
                            }
                        }
                    }
                }
                val t = now()
                val playing = effects.values.filter { it.untilMs > t }
                fun level(of: (Effect) -> Int) = ((playing.maxOfOrNull(of) ?: 0).toLong() * gain / 0xFFFF).toInt() shr 8
                val next = level { it.strong } to level { it.weak }
                if (next != sent && !closed.get()) {
                    sent = next
                    onRumble(next.first, next.second)
                }
            }
        }

        private fun now() = System.nanoTime() / 1_000_000

        override fun close() {
            if (!closed.compareAndSet(false, true)) return
            reader.join(500)
            synchronized(this) {
                libc.ioctl(fd, NativeLong(UI_DEV_DESTROY), 0)
                libc.close(fd)
            }
        }
    }

    private companion object {
        const val DEVICE = "/dev/uinput"
        const val NAME = "PhoneInput Xbox 360 Controller"
        const val MAX_EFFECTS = 16

        const val O_RDWR = 2
        const val O_NONBLOCK = 0x800
        const val POLLIN: Short = 1
        const val EVENT_SIZE = 24
        const val BUS_USB = 3

        /** Offset of the effect in uinput_ff_upload, and its size: 8 + 2 × 48. */
        const val EFFECT = 8L
        const val UPLOAD_SIZE = 104L

        const val UI_SET_EVBIT = 0x40045564L
        const val UI_SET_KEYBIT = 0x40045565L
        const val UI_SET_ABSBIT = 0x40045567L
        const val UI_SET_FFBIT = 0x4004556BL
        const val UI_DEV_SETUP = 0x405C5503L
        const val UI_ABS_SETUP = 0x401C5504L
        const val UI_DEV_CREATE = 0x5501L
        const val UI_DEV_DESTROY = 0x5502L
        const val UI_BEGIN_FF_UPLOAD = 0xC06855C8L
        const val UI_END_FF_UPLOAD = 0x406855C9L
        const val UI_BEGIN_FF_ERASE = 0xC00C55CAL
        const val UI_END_FF_ERASE = 0x400C55CBL

        const val EV_SYN = 0
        const val EV_KEY = 1
        const val EV_ABS = 3
        const val EV_FF = 0x15
        const val EV_UINPUT = 0x0101
        const val UI_FF_UPLOAD = 1
        const val UI_FF_ERASE = 2
        const val FF_RUMBLE = 0x50
        const val FF_GAIN = 0x60

        const val ABS_X = 0
        const val ABS_Y = 1
        const val ABS_Z = 2
        const val ABS_RX = 3
        const val ABS_RY = 4
        const val ABS_RZ = 5
        const val ABS_HAT0X = 0x10
        const val ABS_HAT0Y = 0x11

        /** Our bit → evdev button, as in xpad. The d-pad is the hat. */
        val BUTTONS = listOf(
            PadButton.A to 0x130, PadButton.B to 0x131, PadButton.X to 0x133, PadButton.Y to 0x134,
            PadButton.LB to 0x136, PadButton.RB to 0x137, PadButton.VIEW to 0x13a, PadButton.MENU to 0x13b,
            PadButton.GUIDE to 0x13c, PadButton.LS to 0x13d, PadButton.RS to 0x13e,
        )
    }
}
