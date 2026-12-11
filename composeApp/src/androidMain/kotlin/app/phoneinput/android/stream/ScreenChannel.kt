package app.phoneinput.android.stream

import app.phoneinput.protocol.Packet
import java.util.concurrent.Executors

/**
 * Screen sharing with the computer: answers its requests to show this phone's screen and tells it
 * when the user pauses, stops or turns control off. The picture itself goes over adb, not here.
 */
object ScreenChannel {
    /** Sends happen off the UI thread (network). */
    private val sender = Executors.newSingleThreadExecutor { r -> Thread(r, "pm-screen").apply { isDaemon = true } }

    @Volatile private var link: Link? = null
    @Volatile private var sessionId = 0

    /** When the user last paused, resumed or changed control here (elapsedRealtime). */
    @Volatile var lastCommandMs = 0L
        private set

    fun attach(link: Link, sessionId: Int) {
        this.link = link
        this.sessionId = sessionId
    }

    fun detach() {
        link = null
    }

    private fun send(packet: (Int) -> Packet) {
        val l = link ?: return
        val id = sessionId
        sender.execute { runCatching { l.send(packet(id)) } }
    }

    /** The user's answer to [StreamUiState.screenAsk]. */
    fun answer(allow: Boolean, control: Boolean) {
        val ask = StreamController.state.value.screenAsk ?: return
        StreamController.update { it.copy(screenAsk = null) }
        // Twice over Wi-Fi in case one is lost; the computer takes the first.
        repeat(if (link is UdpLink) 2 else 1) {
            send { Packet.ScreenAnswer(it, ask.requestId, allow, control, android.os.Build.MODEL) }
        }
    }

    /** Answers a request without asking ("Don't ask again" was chosen for this computer). */
    internal fun autoAllow(requestId: Int, control: Boolean) {
        send { Packet.ScreenAnswer(it, requestId, true, control, android.os.Build.MODEL) }
    }

    fun stop() = command(stop = true)

    fun setPaused(paused: Boolean) = command(paused = paused)

    fun setControl(on: Boolean) = command(control = on)

    private fun command(
        stop: Boolean = false,
        control: Boolean = StreamController.state.value.screenControl,
        paused: Boolean = StreamController.state.value.screenPaused,
    ) {
        if (!StreamController.state.value.screenShared) return
        lastCommandMs = android.os.SystemClock.elapsedRealtime()
        StreamController.update {
            if (stop) it.copy(screenShared = false, screenPaused = false) else it.copy(screenControl = control, screenPaused = paused)
        }
        send { Packet.ScreenCommand(it, stop, control, paused) }
    }
}
