package app.phoneinput.desktop.input

import app.phoneinput.desktop.Log
import app.phoneinput.protocol.InputAction
import app.phoneinput.protocol.Keys
import app.phoneinput.protocol.Mods
import app.phoneinput.protocol.MouseButton
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.win32.StdCallLibrary

/**
 * SendInput. Each call goes out as one batch, so a shortcut's keys can't interleave with other
 * input. Windows doesn't let a normal program inject into elevated windows (UIPI) or the
 * Ctrl+Alt+Del / sign-in screens.
 */
internal class WindowsInput : InputInjector {
    @Suppress("FunctionName")
    private interface User32 : StdCallLibrary {
        fun SendInput(count: Int, inputs: Pointer, size: Int): Int
        fun MapVirtualKeyW(code: Int, mapType: Int): Int
        fun LockWorkStation(): Boolean
    }

    private val user32: User32 by lazy { Native.load("user32", User32::class.java) }

    /** INPUT on 64-bit Windows: type @0, union @8 (MOUSEINPUT / KEYBDINPUT), 40 bytes. */
    private class Batch(capacity: Int) {
        val mem = Memory(capacity.toLong() * SIZE).apply { clear() }
        var count = 0

        fun mouse(dx: Int, dy: Int, data: Int, flags: Int) {
            val o = count++ * SIZE.toLong()
            mem.setInt(o, TYPE_MOUSE)
            mem.setInt(o + 8, dx)
            mem.setInt(o + 12, dy)
            mem.setInt(o + 16, data)
            mem.setInt(o + 20, flags)
        }

        fun key(vk: Int, scan: Int, flags: Int) {
            val o = count++ * SIZE.toLong()
            mem.setInt(o, TYPE_KEYBOARD)
            mem.setShort(o + 8, vk.toShort())
            mem.setShort(o + 10, scan.toShort())
            mem.setInt(o + 12, flags)
        }
    }

    override fun unavailableReason(): String? = null

    private fun send(batch: Batch) {
        if (batch.count == 0) return
        val sent = user32.SendInput(batch.count, batch.mem, SIZE)
        if (sent != batch.count) Log.w("SendInput sent $sent of ${batch.count} (error ${Native.getLastError()})")
    }

    override fun move(dx: Int, dy: Int) {
        send(Batch(1).apply { mouse(dx, dy, 0, MOUSEEVENTF_MOVE) })
    }

    override fun scroll(h: Int, v: Int) {
        send(
            Batch(2).apply {
                if (v != 0) mouse(0, 0, v, MOUSEEVENTF_WHEEL)
                if (h != 0) mouse(0, 0, h, MOUSEEVENTF_HWHEEL)
            },
        )
    }

    override fun button(button: Int, down: Boolean) {
        val flags = when (button) {
            MouseButton.LEFT -> if (down) 0x0002 else 0x0004
            MouseButton.RIGHT -> if (down) 0x0008 else 0x0010
            MouseButton.MIDDLE -> if (down) 0x0020 else 0x0040
            else -> return
        }
        send(Batch(1).apply { mouse(0, 0, 0, flags) })
    }

    override fun key(code: Int, down: Boolean): Boolean {
        val b = Batch(1)
        if (!addKey(b, code, down)) return false
        send(b)
        return true
    }

    override fun tap(code: Int, mods: Int) {
        val b = Batch(10)
        val held = Keys.modifierKeys.filter { (bit, _) -> mods and bit != 0 }.map { it.second }
        held.forEach { addKey(b, it, true) }
        if (!addKey(b, code, true)) return
        addKey(b, code, false)
        held.asReversed().forEach { addKey(b, it, false) }
        send(b)
    }

    private fun addKey(b: Batch, code: Int, down: Boolean): Boolean {
        val vk = vkFor(code) ?: return false
        var flags = if (down) 0 else KEYEVENTF_KEYUP
        if (vk in EXTENDED) flags = flags or KEYEVENTF_EXTENDEDKEY
        b.key(vk, user32.MapVirtualKeyW(vk, 0), flags)
        return true
    }

    override fun text(text: String) {
        val b = Batch(text.length * 2 + 2)
        for (c in text) {
            if (c == '\n') {
                addKey(b, Keys.ENTER, true)
                addKey(b, Keys.ENTER, false)
                continue
            }
            if (c == '\r') continue
            b.key(0, c.code, KEYEVENTF_UNICODE)
            b.key(0, c.code, KEYEVENTF_UNICODE or KEYEVENTF_KEYUP)
        }
        send(b)
    }

    override fun action(action: InputAction) {
        when (action) {
            InputAction.SwitchApp -> tap(Keys.TAB, Mods.ALT)
            InputAction.SwitchAppBack -> tap(Keys.TAB, Mods.ALT or Mods.SHIFT)
            InputAction.ShowDesktop -> tap(Keys.letter('d'), Mods.META)
            InputAction.TaskView -> tap(Keys.TAB, Mods.META)
            // Win+L can't be injected; the API does the same thing.
            InputAction.LockScreen -> if (!user32.LockWorkStation()) Log.w("LockWorkStation failed (${Native.getLastError()})")
        }
    }

    private companion object {
        const val SIZE = 40
        const val TYPE_MOUSE = 0
        const val TYPE_KEYBOARD = 1
        const val MOUSEEVENTF_MOVE = 0x0001
        const val MOUSEEVENTF_WHEEL = 0x0800
        const val MOUSEEVENTF_HWHEEL = 0x1000
        const val KEYEVENTF_EXTENDEDKEY = 0x0001
        const val KEYEVENTF_KEYUP = 0x0002
        const val KEYEVENTF_UNICODE = 0x0004

        /** Navigation keys sit on the extended block; without the flag some apps read them as the numpad. */
        val EXTENDED = setOf(0x21, 0x22, 0x23, 0x24, 0x25, 0x26, 0x27, 0x28, 0x2D, 0x2E, 0x5B, 0x2C, 0xAD, 0xAE, 0xAF, 0xB0, 0xB1, 0xB3)

        fun vkFor(code: Int): Int? = when (code) {
            in Keys.A..Keys.A + 25 -> 'A'.code + (code - Keys.A)
            in Keys.N1..Keys.N1 + 8 -> '1'.code + (code - Keys.N1)
            Keys.N0 -> '0'.code
            in Keys.F1..Keys.F1 + 11 -> 0x70 + (code - Keys.F1)
            Keys.ENTER -> 0x0D
            Keys.ESCAPE -> 0x1B
            Keys.BACKSPACE -> 0x08
            Keys.TAB -> 0x09
            Keys.SPACE -> 0x20
            Keys.MINUS -> 0xBD
            Keys.EQUAL -> 0xBB
            Keys.LEFT_BRACKET -> 0xDB
            Keys.RIGHT_BRACKET -> 0xDD
            Keys.BACKSLASH -> 0xDC
            Keys.SEMICOLON -> 0xBA
            Keys.APOSTROPHE -> 0xDE
            Keys.GRAVE -> 0xC0
            Keys.COMMA -> 0xBC
            Keys.PERIOD -> 0xBE
            Keys.SLASH -> 0xBF
            Keys.PRINT_SCREEN -> 0x2C
            Keys.INSERT -> 0x2D
            Keys.HOME -> 0x24
            Keys.PAGE_UP -> 0x21
            Keys.DELETE -> 0x2E
            Keys.END -> 0x23
            Keys.PAGE_DOWN -> 0x22
            Keys.RIGHT -> 0x27
            Keys.LEFT -> 0x25
            Keys.DOWN -> 0x28
            Keys.UP -> 0x26
            Keys.CTRL -> 0xA2
            Keys.SHIFT -> 0xA0
            Keys.ALT -> 0xA4
            Keys.META -> 0x5B
            Keys.VOLUME_UP -> 0xAF
            Keys.VOLUME_DOWN -> 0xAE
            Keys.MUTE -> 0xAD
            Keys.PLAY_PAUSE -> 0xB3
            Keys.NEXT_TRACK -> 0xB0
            Keys.PREVIOUS_TRACK -> 0xB1
            else -> null
        }
    }
}
