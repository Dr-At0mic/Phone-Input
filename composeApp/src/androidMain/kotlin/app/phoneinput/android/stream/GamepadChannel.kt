package app.phoneinput.android.stream

import android.os.Process
import android.os.SystemClock
import app.phoneinput.android.Transport
import app.phoneinput.gamepad.PadFrame
import app.phoneinput.gamepad.PadMapper
import app.phoneinput.gamepad.PadProfile
import app.phoneinput.protocol.InputAccess
import app.phoneinput.protocol.Packet
import app.phoneinput.protocol.PadState
import app.phoneinput.protocol.PadStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.thread
import kotlin.concurrent.withLock

/**
 * The game controller's line to the computer. Touches and motion change the [PadMapper]; a
 * dedicated thread sends the controller's whole state the moment it changes. Over Wi-Fi (UDP) each
 * change is repeated for [BURST_MS], and while anything is held the state is repeated on every link,
 * so the computer can let go by itself if this phone vanishes.
 *
 * Keys and mouse moves (keyboard mode, or controls set to them) go through [InputChannel].
 */
object GamepadChannel {
    data class Ui(
        /** The computer's answer; null until it comes. */
        val status: PadStatus? = null,
        val player: Int = 0,
        val message: String = "",
        /** One way to the computer, estimated as half the round trip. */
        val delayMs: Float? = null,
    )

    private val _ui = MutableStateFlow(Ui())
    val ui: StateFlow<Ui> = _ui.asStateFlow()

    /** The game's vibration: strong and weak motor, 0..255 each. Called from the network thread. */
    @Volatile
    var onRumble: (Int, Int) -> Unit = { _, _ -> }

    private val lock = ReentrantLock()
    private val wake = lock.newCondition()
    private var mapper: PadMapper? = null
    private var link: Link? = null
    private var sessionId = 0

    /** A new session: the computer knows nothing about this controller yet. */
    private var fresh = true
    private var started = false

    fun attach(link: Link, sessionId: Int) = lock.withLock {
        if (this.link === link && this.sessionId == sessionId) return@withLock
        this.link = link
        if (this.sessionId != sessionId) {
            this.sessionId = sessionId
            fresh = true
            _ui.value = Ui()
        }
        wake.signal()
    }

    fun detach() = lock.withLock {
        if (link == null) return@withLock
        link = null
        fresh = true
        _ui.value = Ui()
    }

    /** The controller screen opened. */
    fun open(profile: PadProfile, keyboardMode: Boolean) = lock.withLock {
        mapper = PadMapper(profile, keyboardMode)
        fresh = true
        if (!started) {
            started = true
            thread(name = "pi-pad", isDaemon = true) {
                Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_DISPLAY)
                loop()
            }
        }
        wake.signal()
    }

    fun close() = lock.withLock {
        mapper = null
        _ui.value = Ui()
        wake.signal()
    }

    /** Changes the controller (touches, motion, profile) and sends the result at once. */
    fun input(change: PadMapper.(nowMs: Long) -> Unit) = lock.withLock {
        val m = mapper ?: return@withLock
        m.change(SystemClock.uptimeMillis())
        wake.signal()
    }

    /** Reads the controller for drawing. */
    fun <T> read(default: T, block: PadMapper.() -> T): T = lock.withLock { mapper?.block() ?: default }

    // --- From the computer ---------------------------------------------------------------

    fun onPacket(p: Packet) {
        when (p) {
            is Packet.PadInfo -> _ui.update { it.copy(status = p.status, player = p.player, message = p.message) }
            is Packet.PadRumble -> onRumble(p.strong, p.weak)
            is Packet.PadPing -> {
                val oneWay = (System.nanoTime() - p.timestampNs) / 2_000_000f
                // Smoothed: a single number should not jump around on screen.
                if (oneWay in 0f..2_000f) _ui.update { u -> u.copy(delayMs = u.delayMs?.let { it * 0.7f + oneWay * 0.3f } ?: oneWay) }
            }
            else -> Unit
        }
    }

    // --- Sender --------------------------------------------------------------------------

    private fun loop() {
        var sent = PadState.Neutral
        var seq = 0
        var changedAt = 0L
        var sentAt = 0L
        var askedAt = 0L
        var firstAskAt = 0L
        var movedAt = 0L
        /** The computer was asked for a controller and not yet told it's no longer needed. */
        var plugged = false
        val keys = HashSet<Int>()
        val mouse = HashSet<Int>()
        val out = ArrayList<Packet>()

        while (true) {
            val target: Link?
            lock.lock()
            try {
                val now = SystemClock.uptimeMillis()
                val m = mapper
                val l = link
                target = l
                val live = l != null && StreamController.state.value.inputAccess == InputAccess.Allowed
                val frame = (if (live) m?.evaluate(now) else null) ?: PadFrame(PadState.Neutral)
                var next = frame.nextAtMs ?: Long.MAX_VALUE

                hold(frame.keys, keys, InputChannel::key)
                hold(frame.mouse, mouse, InputChannel::button)
                if (frame.moveX != 0f || frame.moveY != 0f) {
                    val dt = (now - movedAt).coerceIn(1, 20)
                    if (now - movedAt >= 1) InputChannel.move(frame.moveX * dt, frame.moveY * dt)
                    movedAt = now
                    next = minOf(next, now + 8)
                }

                if (fresh) {
                    fresh = false
                    plugged = false
                    askedAt = 0
                    firstAskAt = 0
                    sent = PadState.Neutral
                }
                val wantsPad = m != null && !m.keyboardMode
                if (live && wantsPad) {
                    if (now - askedAt >= ASK_MS || askedAt == 0L) {
                        askedAt = now
                        if (firstAskAt == 0L) firstAskAt = now
                        plugged = true
                        out += Packet.PadRequest(sessionId, true)
                        out += Packet.PadPing(sessionId, System.nanoTime())
                    }
                    // Computers with an older PhoneInput don't answer at all.
                    if (_ui.value.status == null && now - firstAskAt > NO_ANSWER_MS) _ui.update { it.copy(status = PadStatus.Unsupported) }
                    next = minOf(next, askedAt + ASK_MS)
                } else if (m != null) {
                    next = minOf(next, now + 250) // waiting for permission or the connection
                }

                if (live && (wantsPad || plugged)) {
                    val s = frame.state
                    val changed = s != sent
                    // Buttons go out at once; stick and motion streams are paced to what the link can take.
                    val onlyAxes = s.buttons == sent.buttons && !s.isNeutral
                    val gap = if (StreamController.state.value.host?.transport == Transport.Bluetooth) 12L else 4L
                    if (changed && onlyAxes && now - sentAt < gap) {
                        next = minOf(next, sentAt + gap)
                    } else {
                        val burst = l is UdpLink && now - changedAt < BURST_MS && now - sentAt >= BURST_STEP_MS
                        val hold = !s.isNeutral && now - sentAt >= KEEP_ALIVE_MS
                        if (changed) changedAt = now
                        if (changed || burst || hold) {
                            sent = s
                            sentAt = now
                            seq = (seq + 1) and 0xFFFF
                            out += Packet.PadUpdate(sessionId, seq, s)
                        }
                        if (l is UdpLink && now - changedAt < BURST_MS) next = minOf(next, sentAt + BURST_STEP_MS)
                        if (!s.isNeutral) next = minOf(next, sentAt + KEEP_ALIVE_MS)
                    }
                    if (!wantsPad) {
                        // Leaving, or switched to keyboard mode: let go and unplug. If this is lost, the computer notices the silence.
                        plugged = false
                        repeat(if (l is UdpLink) 2 else 1) { out += Packet.PadRequest(sessionId, false) }
                    }
                }

                if (out.isEmpty()) {
                    if (next == Long.MAX_VALUE) wake.await() else wake.awaitNanos((next - now).coerceAtLeast(1) * 1_000_000)
                }
            } catch (_: InterruptedException) {
                continue
            } finally {
                lock.unlock()
            }
            for (p in out) runCatching { target?.send(p) }
            out.clear()
        }
    }

    /** Presses what's newly in [want] and lets go of what no longer is. */
    private inline fun hold(want: Set<Int>, held: HashSet<Int>, send: (Int, Boolean) -> Unit) {
        if (want.isEmpty() && held.isEmpty()) return
        for (k in held - want) send(k, false)
        for (k in want - held) send(k, true)
        held.clear()
        held += want
    }

    private const val BURST_MS = 48L
    private const val BURST_STEP_MS = 8L
    private const val KEEP_ALIVE_MS = 100L
    private const val ASK_MS = 1_000L
    private const val NO_ANSWER_MS = 3_500L
}
