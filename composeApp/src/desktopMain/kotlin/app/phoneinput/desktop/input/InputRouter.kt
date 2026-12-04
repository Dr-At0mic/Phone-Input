package app.phoneinput.desktop.input

import app.phoneinput.desktop.Log
import app.phoneinput.protocol.InputEvent
import app.phoneinput.protocol.InputIds
import app.phoneinput.protocol.Packet

/**
 * Applies [Packet.Input] from allowed phones: motion and scrolling straight away, each discrete
 * event once (the phone repeats them), and remembers what each phone holds down so it can be
 * released when the phone goes away.
 */
class InputRouter(private val injector: InputInjector) : AutoCloseable {
    private class State {
        var lastId: Int? = null
        val buttons = HashSet<Int>()
        val keys = HashSet<Int>()
    }

    private val states = HashMap<Int, State>()

    @Synchronized
    fun unavailableReason(): String? = injector.unavailableReason()

    @Synchronized
    fun apply(sessionId: Int, p: Packet.Input) {
        val s = states.getOrPut(sessionId) { State() }
        if (p.dx != 0 || p.dy != 0) injector.move(p.dx, p.dy)
        if (p.scrollX != 0 || p.scrollY != 0) injector.scroll(p.scrollX, p.scrollY)
        for (e in p.events) {
            val last = s.lastId
            if (last != null && !InputIds.newer(e.id, last)) continue
            s.lastId = e.id
            try {
                when (e) {
                    is InputEvent.Button -> {
                        injector.button(e.button, e.down)
                        if (e.down) s.buttons += e.button else s.buttons -= e.button
                    }
                    is InputEvent.Key -> if (injector.key(e.code, e.down)) {
                        if (e.down) s.keys += e.code else s.keys -= e.code
                    }
                    is InputEvent.Tap -> injector.tap(e.code, e.mods)
                    is InputEvent.Text -> injector.text(e.text)
                    is InputEvent.Action -> injector.action(e.action)
                }
            } catch (ex: RuntimeException) {
                // Never write typed text to the log: it can be a password.
                val what = if (e is InputEvent.Text) "Text(${e.text.length} chars)" else e.toString()
                Log.w("Input event $what failed: ${ex.message}")
            }
        }
    }

    /** The phone left: let go of anything it was holding. */
    @Synchronized
    fun release(sessionId: Int) {
        val s = states.remove(sessionId) ?: return
        s.buttons.forEach { injector.button(it, false) }
        s.keys.forEach { injector.key(it, false) }
    }

    @Synchronized
    override fun close() {
        states.keys.toList().forEach(::release)
        injector.close()
    }
}
