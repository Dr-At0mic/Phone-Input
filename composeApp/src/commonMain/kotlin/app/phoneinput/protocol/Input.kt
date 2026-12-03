package app.phoneinput.protocol

/**
 * Mouse and keyboard input from the phone. Pointer motion and scrolling ride in every
 * [Packet.Input] as deltas (a lost datagram loses a few pixels, nothing more). Clicks, keys and
 * text are [InputEvent]s with an id; the phone repeats recent ones in the next packets and the
 * computer applies each id once, so a lost datagram can't leave a button or key stuck down.
 */
sealed class InputEvent {
    /** 16-bit, wrapping; compared with [InputIds.newer]. */
    abstract val id: Int

    /** [button]: [MouseButton]. */
    data class Button(override val id: Int, val button: Int, val down: Boolean) : InputEvent()

    /** A key held or released ([code] from [Keys]). */
    data class Key(override val id: Int, val code: Int, val down: Boolean) : InputEvent()

    /** Press and release [code] while holding [mods] ([Mods] bits). */
    data class Tap(override val id: Int, val code: Int, val mods: Int) : InputEvent()

    /** Text typed on the phone's keyboard; the computer types it with its own layout. */
    data class Text(override val id: Int, val text: String) : InputEvent()

    /** Something that needs a different key or API per OS (e.g. locking the screen). */
    data class Action(override val id: Int, val action: InputAction) : InputEvent()
}

object InputIds {
    /** True when [id] comes after [last] in 16-bit wrapping order. */
    fun newer(id: Int, last: Int): Boolean {
        val d = (id - last) and 0xFFFF
        return d in 1..0x7FFF
    }
}

object MouseButton {
    const val LEFT = 1
    const val RIGHT = 2
    const val MIDDLE = 3
}

object Mods {
    const val CTRL = 1
    const val SHIFT = 2
    const val ALT = 4
    const val META = 8
}

enum class InputAction(val code: Int) {
    SwitchApp(1),
    SwitchAppBack(2),
    ShowDesktop(3),
    LockScreen(4),
    TaskView(5);

    companion object {
        fun of(code: Int): InputAction? = entries.firstOrNull { it.code == code }
    }
}

/** Whether the computer lets this phone control its mouse and keyboard. */
enum class InputAccess(val code: Int) {
    /** This computer can't inject input (e.g. macOS, or an old PhoneInput). */
    Unsupported(0),

    /** Waiting for the user to answer on the computer. */
    Pending(1),
    Allowed(2),
    Denied(3),

    /** Supported but not set up yet (Linux without access to /dev/uinput); the message says why. */
    Unavailable(4);

    companion object {
        fun of(code: Int): InputAccess = entries.firstOrNull { it.code == code } ?: Unsupported
    }
}

/**
 * Key codes: USB HID usage ids (keyboard page) for ordinary keys, 0x100+ for media keys.
 * Each desktop maps them to its own codes.
 */
object Keys {
    const val A = 0x04 // through Z = 0x1D
    const val N1 = 0x1E // through N9 = 0x26
    const val N0 = 0x27
    const val ENTER = 0x28
    const val ESCAPE = 0x29
    const val BACKSPACE = 0x2A
    const val TAB = 0x2B
    const val SPACE = 0x2C
    const val MINUS = 0x2D
    const val EQUAL = 0x2E
    const val LEFT_BRACKET = 0x2F
    const val RIGHT_BRACKET = 0x30
    const val BACKSLASH = 0x31
    const val SEMICOLON = 0x33
    const val APOSTROPHE = 0x34
    const val GRAVE = 0x35
    const val COMMA = 0x36
    const val PERIOD = 0x37
    const val SLASH = 0x38
    const val F1 = 0x3A // through F12 = 0x45
    const val PRINT_SCREEN = 0x46
    const val INSERT = 0x49
    const val HOME = 0x4A
    const val PAGE_UP = 0x4B
    const val DELETE = 0x4C
    const val END = 0x4D
    const val PAGE_DOWN = 0x4E
    const val RIGHT = 0x4F
    const val LEFT = 0x50
    const val DOWN = 0x51
    const val UP = 0x52
    const val CTRL = 0xE0
    const val SHIFT = 0xE1
    const val ALT = 0xE2
    const val META = 0xE3

    const val VOLUME_UP = 0x100
    const val VOLUME_DOWN = 0x101
    const val MUTE = 0x102
    const val PLAY_PAUSE = 0x103
    const val NEXT_TRACK = 0x104
    const val PREVIOUS_TRACK = 0x105

    fun letter(c: Char): Int = A + (c.lowercaseChar() - 'a')

    fun function(n: Int): Int = F1 + (n - 1)

    /** Modifier keys in the order they're pressed for a [InputEvent.Tap]. */
    val modifierKeys: List<Pair<Int, Int>> = listOf(Mods.CTRL to CTRL, Mods.SHIFT to SHIFT, Mods.ALT to ALT, Mods.META to META)

    private const val SHIFTED_DIGITS = ")!@#$%^&*("
    private val punctuation: Map<Char, Pair<Int, Boolean>> = buildMap {
        fun put2(plain: Char, shifted: Char, code: Int) {
            put(plain, code to false)
            put(shifted, code to true)
        }
        put2('-', '_', MINUS)
        put2('=', '+', EQUAL)
        put2('[', '{', LEFT_BRACKET)
        put2(']', '}', RIGHT_BRACKET)
        put2('\\', '|', BACKSLASH)
        put2(';', ':', SEMICOLON)
        put2('\'', '"', APOSTROPHE)
        put2('`', '~', GRAVE)
        put2(',', '<', COMMA)
        put2('.', '>', PERIOD)
        put2('/', '?', SLASH)
        put(' ', SPACE to false)
        put('\n', ENTER to false)
        put('\t', TAB to false)
    }

    /** The key (and whether Shift is needed) that types [c] on a US layout; null if there is none. */
    fun forChar(c: Char): Pair<Int, Boolean>? = when (c) {
        in 'a'..'z' -> letter(c) to false
        in 'A'..'Z' -> letter(c) to true
        '0' -> N0 to false
        in '1'..'9' -> N1 + (c - '1') to false
        else -> {
            val i = SHIFTED_DIGITS.indexOf(c)
            if (i >= 0) (if (i == 0) N0 else N1 + i - 1) to true else punctuation[c]
        }
    }
}
