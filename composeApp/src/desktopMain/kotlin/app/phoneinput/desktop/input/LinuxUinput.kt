package app.phoneinput.desktop.input

import app.phoneinput.desktop.Log
import app.phoneinput.protocol.InputAction
import app.phoneinput.protocol.Keys
import app.phoneinput.protocol.Mods
import app.phoneinput.protocol.MouseButton
import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.NativeLong
import com.sun.jna.Pointer
import java.io.File

/**
 * Two virtual devices (a mouse and a keyboard) through /dev/uinput. The kernel feeds them to the
 * session like real hardware, so this works on Wayland and X11 alike. /dev/uinput is root-only by
 * default; [enableCommand] installs a udev rule that gives the logged-in user access.
 *
 * Text is typed key by key with a US layout; characters without a key are skipped.
 */
internal class LinuxUinput : InputInjector {
    @Suppress("FunctionName")
    private interface LibC : Library {
        fun open(path: String, flags: Int): Int
        fun ioctl(fd: Int, request: NativeLong, value: Int): Int
        fun ioctl(fd: Int, request: NativeLong, value: Pointer?): Int
        fun write(fd: Int, buf: Pointer, count: Long): Long
        fun close(fd: Int): Int
    }

    private val libc: LibC by lazy { Native.load("c", LibC::class.java) }
    private var mouseFd = -1
    private var keyboardFd = -1
    private var failure: String? = null
    private var wheelRemainder = 0
    private var hwheelRemainder = 0
    private val events = Memory(EVENT_SIZE * 64L)

    override fun unavailableReason(): String? {
        if (mouseFd >= 0 && keyboardFd >= 0) return null
        val dev = File(DEVICE)
        if (!dev.exists()) return "This computer has no $DEVICE (the uinput kernel module isn't loaded)."
        if (!dev.canWrite()) return NO_ACCESS
        if (!open()) return failure ?: "Couldn't create the virtual mouse and keyboard."
        return null
    }

    private fun open(): Boolean {
        try {
            if (mouseFd < 0) {
                mouseFd = create("PhoneInput Mouse", keys = listOf(BTN_LEFT, BTN_RIGHT, BTN_MIDDLE), rel = listOf(REL_X, REL_Y, REL_WHEEL, REL_HWHEEL, REL_WHEEL_HI_RES, REL_HWHEEL_HI_RES))
            }
            if (keyboardFd < 0) {
                keyboardFd = create("PhoneInput Keyboard", keys = KEYBOARD_CODES, rel = emptyList())
            }
            // The compositor needs a moment to pick up new devices before their first event.
            Thread.sleep(150)
            Log.i("uinput mouse and keyboard ready")
            return true
        } catch (e: Exception) {
            failure = e.message
            Log.w("uinput unavailable: ${e.message}")
            close()
            return false
        }
    }

    private fun create(name: String, keys: List<Int>, rel: List<Int>): Int {
        val c = libc
        val fd = c.open(DEVICE, O_WRONLY or O_NONBLOCK)
        if (fd < 0) throw IllegalStateException("Couldn't open $DEVICE (error ${Native.getLastError()})")
        fun check(r: Int, what: String) {
            if (r < 0) {
                val err = Native.getLastError()
                c.close(fd)
                throw IllegalStateException("uinput $what failed (error $err)")
            }
        }
        check(c.ioctl(fd, NativeLong(UI_SET_EVBIT), EV_KEY), "EV_KEY")
        keys.forEach { check(c.ioctl(fd, NativeLong(UI_SET_KEYBIT), it), "key $it") }
        if (rel.isNotEmpty()) {
            check(c.ioctl(fd, NativeLong(UI_SET_EVBIT), EV_REL), "EV_REL")
            rel.forEach { check(c.ioctl(fd, NativeLong(UI_SET_RELBIT), it), "rel $it") }
        }
        // struct uinput_setup { input_id { bustype, vendor, product, version } u16 x4; char name[80]; u32 ff_effects_max; }
        val setup = Memory(92).apply {
            clear()
            setShort(0, BUS_VIRTUAL.toShort())
            setShort(2, 0x1d6b.toShort())
            setShort(4, (if (rel.isEmpty()) 0x0104 else 0x0105).toShort())
            setShort(6, 1)
            val bytes = name.encodeToByteArray()
            write(8, bytes, 0, bytes.size.coerceAtMost(79))
        }
        check(c.ioctl(fd, NativeLong(UI_DEV_SETUP), setup), "setup")
        check(c.ioctl(fd, NativeLong(UI_DEV_CREATE), 0), "create")
        return fd
    }

    /** Queues one input_event (64-bit: timeval 16 bytes, type u16, code u16, value s32). */
    private var queued = 0

    private fun ev(type: Int, code: Int, value: Int) {
        if (queued == 63) return
        val o = queued++ * EVENT_SIZE.toLong()
        events.setLong(o, 0)
        events.setLong(o + 8, 0)
        events.setShort(o + 16, type.toShort())
        events.setShort(o + 18, code.toShort())
        events.setInt(o + 20, value)
    }

    private fun flush(fd: Int) {
        if (queued == 0) return
        if (fd >= 0) {
            ev(EV_SYN, SYN_REPORT, 0)
            libc.write(fd, events, queued * EVENT_SIZE.toLong())
        }
        queued = 0
    }

    override fun move(dx: Int, dy: Int) {
        if (dx != 0) ev(EV_REL, REL_X, dx)
        if (dy != 0) ev(EV_REL, REL_Y, dy)
        flush(mouseFd)
    }

    override fun scroll(h: Int, v: Int) {
        if (v != 0) {
            ev(EV_REL, REL_WHEEL_HI_RES, v)
            wheelRemainder += v
            val notches = wheelRemainder / 120
            if (notches != 0) {
                ev(EV_REL, REL_WHEEL, notches)
                wheelRemainder -= notches * 120
            }
        }
        if (h != 0) {
            ev(EV_REL, REL_HWHEEL_HI_RES, h)
            hwheelRemainder += h
            val notches = hwheelRemainder / 120
            if (notches != 0) {
                ev(EV_REL, REL_HWHEEL, notches)
                hwheelRemainder -= notches * 120
            }
        }
        flush(mouseFd)
    }

    override fun button(button: Int, down: Boolean) {
        val code = when (button) {
            MouseButton.LEFT -> BTN_LEFT
            MouseButton.RIGHT -> BTN_RIGHT
            MouseButton.MIDDLE -> BTN_MIDDLE
            else -> return
        }
        ev(EV_KEY, code, if (down) 1 else 0)
        flush(mouseFd)
    }

    override fun key(code: Int, down: Boolean): Boolean {
        val k = evdev(code) ?: return false
        ev(EV_KEY, k, if (down) 1 else 0)
        flush(keyboardFd)
        return true
    }

    override fun text(text: String) {
        for (c in text) {
            val (code, shift) = Keys.forChar(c) ?: continue
            tap(code, if (shift) Mods.SHIFT else 0)
        }
    }

    override fun action(action: InputAction) {
        when (action) {
            InputAction.SwitchApp -> tap(Keys.TAB, Mods.ALT)
            InputAction.SwitchAppBack -> tap(Keys.TAB, Mods.ALT or Mods.SHIFT)
            InputAction.ShowDesktop -> tap(Keys.letter('d'), Mods.META)
            InputAction.TaskView -> tap(Keys.META, 0)
            InputAction.LockScreen -> runCatching { ProcessBuilder("loginctl", "lock-session").start() }
                .onFailure { tap(Keys.letter('l'), Mods.META) }
        }
    }

    override fun close() {
        for (fd in listOf(mouseFd, keyboardFd)) {
            if (fd >= 0) {
                libc.ioctl(fd, NativeLong(UI_DEV_DESTROY), 0)
                libc.close(fd)
            }
        }
        mouseFd = -1
        keyboardFd = -1
    }

    companion object {
        private const val DEVICE = "/dev/uinput"
        const val NO_ACCESS = "PhoneInput needs permission to create a virtual mouse and keyboard. Click Enable on the computer."

        /** Shell command (run through pkexec) that lets the logged-in user use /dev/uinput, now and after reboots. */
        const val ENABLE_SCRIPT =
            "printf '%s\\n' 'KERNEL==\"uinput\", SUBSYSTEM==\"misc\", OPTIONS+=\"static_node=uinput\", TAG+=\"uaccess\"' " +
                "> /etc/udev/rules.d/70-phoneinput-uinput.rules && " +
                "(modprobe uinput || true) && " +
                "printf 'uinput\\n' > /etc/modules-load.d/phoneinput-uinput.conf && " +
                "udevadm control --reload-rules && udevadm trigger --name-match=uinput && udevadm settle"

        private const val O_WRONLY = 1
        private const val O_NONBLOCK = 0x800
        private const val EVENT_SIZE = 24
        private const val BUS_VIRTUAL = 0x06

        private const val UI_SET_EVBIT = 0x40045564L
        private const val UI_SET_KEYBIT = 0x40045565L
        private const val UI_SET_RELBIT = 0x40045566L
        private const val UI_DEV_SETUP = 0x405C5503L
        private const val UI_DEV_CREATE = 0x5501L
        private const val UI_DEV_DESTROY = 0x5502L

        private const val EV_SYN = 0
        private const val EV_KEY = 1
        private const val EV_REL = 2
        private const val SYN_REPORT = 0
        private const val REL_X = 0
        private const val REL_Y = 1
        private const val REL_HWHEEL = 6
        private const val REL_WHEEL = 8
        private const val REL_WHEEL_HI_RES = 11
        private const val REL_HWHEEL_HI_RES = 12
        private const val BTN_LEFT = 0x110
        private const val BTN_RIGHT = 0x111
        private const val BTN_MIDDLE = 0x112

        private const val LETTERS = "abcdefghijklmnopqrstuvwxyz"
        private val LETTER_CODES = intArrayOf(30, 48, 46, 32, 18, 33, 34, 35, 23, 36, 37, 38, 50, 49, 24, 25, 16, 19, 31, 20, 22, 47, 17, 45, 21, 44)

        fun evdev(code: Int): Int? = when (code) {
            in Keys.A..Keys.A + 25 -> LETTER_CODES[code - Keys.A]
            in Keys.N1..Keys.N1 + 8 -> 2 + (code - Keys.N1)
            Keys.N0 -> 11
            in Keys.F1..Keys.F1 + 9 -> 59 + (code - Keys.F1)
            Keys.F1 + 10 -> 87
            Keys.F1 + 11 -> 88
            Keys.ENTER -> 28
            Keys.ESCAPE -> 1
            Keys.BACKSPACE -> 14
            Keys.TAB -> 15
            Keys.SPACE -> 57
            Keys.MINUS -> 12
            Keys.EQUAL -> 13
            Keys.LEFT_BRACKET -> 26
            Keys.RIGHT_BRACKET -> 27
            Keys.BACKSLASH -> 43
            Keys.SEMICOLON -> 39
            Keys.APOSTROPHE -> 40
            Keys.GRAVE -> 41
            Keys.COMMA -> 51
            Keys.PERIOD -> 52
            Keys.SLASH -> 53
            Keys.PRINT_SCREEN -> 99
            Keys.INSERT -> 110
            Keys.HOME -> 102
            Keys.PAGE_UP -> 104
            Keys.DELETE -> 111
            Keys.END -> 107
            Keys.PAGE_DOWN -> 109
            Keys.RIGHT -> 106
            Keys.LEFT -> 105
            Keys.DOWN -> 108
            Keys.UP -> 103
            Keys.CTRL -> 29
            Keys.SHIFT -> 42
            Keys.ALT -> 56
            Keys.META -> 125
            Keys.VOLUME_UP -> 115
            Keys.VOLUME_DOWN -> 114
            Keys.MUTE -> 113
            Keys.PLAY_PAUSE -> 164
            Keys.NEXT_TRACK -> 163
            Keys.PREVIOUS_TRACK -> 165
            else -> null
        }

        private val KEYBOARD_CODES: List<Int> = buildList {
            for (c in 0..0x105) evdev(c)?.let { if (it !in this) add(it) }
        }

        init {
            check(LETTERS.length == LETTER_CODES.size)
        }
    }
}
