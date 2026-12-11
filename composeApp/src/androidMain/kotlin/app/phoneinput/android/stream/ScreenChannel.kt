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

    /**
     * The user's answer to [StreamUiState.screenAsk]. [basic]: send the screen from this app
     * (no USB debugging); the app then asks Android for screen recording consent.
     */
    fun answer(allow: Boolean, control: Boolean, basic: Boolean = false) {
        val ask = StreamController.state.value.screenAsk ?: return
        StreamController.update {
            it.copy(screenAsk = null, screenControl = control, projectionAsk = if (allow && basic) ProjectionPurpose.Screen else it.projectionAsk)
        }
        // Twice over Wi-Fi in case one is lost; the computer takes the first.
        repeat(if (link is UdpLink) 2 else 1) {
            send { Packet.ScreenAnswer(it, ask.requestId, allow, control, android.os.Build.MODEL, basic = allow && basic) }
        }
    }

    /** Answers a request without asking ("Don't ask again", or the user just offered the screen here). */
    internal fun autoAllow(requestId: Int, control: Boolean, basic: Boolean) {
        if (basic) StreamController.update { it.copy(projectionAsk = ProjectionPurpose.Screen, screenControl = control) }
        send { Packet.ScreenAnswer(it, requestId, true, control, android.os.Build.MODEL, basic = basic) }
    }

    /** When the user last tapped "Show on the computer" here (elapsedRealtime); its ask is answered without asking. */
    @Volatile var offeredAtMs = 0L
        private set

    /** Asks the computer to open this phone's screen (from the Screen page). */
    fun offer() {
        offeredAtMs = android.os.SystemClock.elapsedRealtime()
        send { Packet.ScreenOffer(it) }
    }

    /** Sends on the calling thread (audio); dropped without a link. */
    internal fun sendNow(packet: (Int) -> Packet) {
        val l = link ?: return
        runCatching { l.send(packet(sessionId)) }
    }

    fun stop() = command(stop = true)

    /** The user declined Android's screen recording prompt after allowing Basic sharing: tell the computer. */
    fun cancelBasic() {
        StreamController.update { it.copy(screenShared = false, basicSharing = false) }
        send { Packet.ScreenCommand(it, stop = true, control = false, paused = false) }
    }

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
