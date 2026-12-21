package app.phoneinput.protocol

/** Controller buttons, with the bits XInput uses so the desktop can pass them straight on. */
object PadButton {
    const val UP = 0x0001
    const val DOWN = 0x0002
    const val LEFT = 0x0004
    const val RIGHT = 0x0008
    const val MENU = 0x0010
    const val VIEW = 0x0020
    const val LS = 0x0040
    const val RS = 0x0080
    const val LB = 0x0100
    const val RB = 0x0200
    const val GUIDE = 0x0400
    const val A = 0x1000
    const val B = 0x2000
    const val X = 0x4000
    const val Y = 0x8000
}

/**
 * Everything a controller is doing at one moment. Sent whole every time, never as changes, so a
 * lost datagram is repaired by the next one and nothing can stay pressed.
 *
 * Sticks are -32768..32767 with up and right positive (as XInput has them), triggers 0..255.
 */
data class PadState(
    val buttons: Int = 0,
    val lx: Int = 0,
    val ly: Int = 0,
    val rx: Int = 0,
    val ry: Int = 0,
    val lt: Int = 0,
    val rt: Int = 0,
) {
    val isNeutral: Boolean get() = this == Neutral

    companion object {
        val Neutral = PadState()
        const val STICK_MAX = 32767
        const val TRIGGER_MAX = 255
    }
}

/** What the computer says about this phone's virtual controller. */
enum class PadStatus(val code: Int) {
    /** This computer can't create controllers (macOS). */
    Unsupported(0),

    /** The user hasn't allowed this phone to control the computer (see [InputAccess]). */
    NotAllowed(1),

    /** Windows without the controller driver. */
    DriverMissing(2),

    /** Being plugged in. */
    Starting(3),
    Ready(4),

    /** Four controllers are in use already. */
    Full(5),

    /** It didn't work; the message says why. */
    Failed(6);

    companion object {
        fun of(code: Int): PadStatus = entries.firstOrNull { it.code == code } ?: Failed
    }
}
