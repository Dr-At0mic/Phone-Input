package app.phoneinput.desktop.pad

import app.phoneinput.protocol.HostOs
import app.phoneinput.protocol.PadState
import app.phoneinput.protocol.PadStatus

/** One virtual controller, plugged in until closed. */
interface PadDevice : AutoCloseable {
    /** 1–4 when the system says which player this is, else 0. */
    val player: Int

    fun update(state: PadState)
}

/** Creates virtual controllers that games see as real Xbox 360 ones. */
interface PadBackend : AutoCloseable {
    /** [PadStatus.Ready] when a controller could be plugged in now, else why not, with a message for the user. */
    fun availability(): Pair<PadStatus, String>

    /**
     * Plugs in a controller; blocks until the system accepts it. [onRumble] gets the motors' strength
     * (0..255: strong, weak) from another thread whenever the game changes it.
     */
    fun plug(onRumble: (Int, Int) -> Unit): PadDevice

    override fun close() {}

    companion object {
        fun forHost(os: HostOs): PadBackend? = when (os) {
            HostOs.Windows -> ViGEmPads()
            HostOs.Linux -> UinputPads()
            else -> null
        }
    }
}
