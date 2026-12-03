package app.phoneinput.desktop.input

import app.phoneinput.protocol.HostOs
import app.phoneinput.protocol.InputAction
import app.phoneinput.protocol.Keys

/** Puts mouse and keyboard input into the desktop session. Calls come from network threads, one at a time. */
interface InputInjector : AutoCloseable {
    /** Null when input can be injected, else a short explanation for the user. */
    fun unavailableReason(): String?

    fun move(dx: Int, dy: Int)

    /** [h] and [v] in 1/120 of a wheel notch; [v] > 0 scrolls up, [h] > 0 scrolls right. */
    fun scroll(h: Int, v: Int)

    fun button(button: Int, down: Boolean)

    /** [code] from [Keys]; false if this desktop has no such key. */
    fun key(code: Int, down: Boolean): Boolean

    /** Presses [code] with [mods] held, then releases everything. */
    fun tap(code: Int, mods: Int) {
        val held = Keys.modifierKeys.filter { (bit, _) -> mods and bit != 0 }.map { it.second }
        held.forEach { key(it, true) }
        key(code, true)
        key(code, false)
        held.asReversed().forEach { key(it, false) }
    }

    fun text(text: String)

    fun action(action: InputAction)

    override fun close() {}

    companion object {
        fun forHost(os: HostOs): InputInjector? = when (os) {
            HostOs.Windows -> WindowsInput()
            HostOs.Linux -> LinuxUinput()
            else -> null
        }
    }
}
