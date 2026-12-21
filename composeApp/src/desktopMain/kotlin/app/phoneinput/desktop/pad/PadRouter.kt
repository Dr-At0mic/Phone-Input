package app.phoneinput.desktop.pad

import app.phoneinput.desktop.Log
import app.phoneinput.protocol.InputIds
import app.phoneinput.protocol.Packet
import app.phoneinput.protocol.PadState
import app.phoneinput.protocol.PadStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Gives each phone that asks its own virtual controller (up to four) and passes its state on.
 * A phone that goes quiet while something is pressed is let go after [SILENCE_MS]; one that stops
 * asking is unplugged after [ASK_TIMEOUT_MS].
 */
class PadRouter(
    private val backend: PadBackend,
    private val clock: () -> Long = System::currentTimeMillis,
    /** Runs [checkTimeouts] by itself; tests call it by hand. */
    autoTick: Boolean = true,
) : AutoCloseable {
    private class Slot(val number: Int) {
        /** Null while being plugged in, and after it failed. */
        var device: PadDevice? = null
        var failed: String? = null
        var lastSeq: Int? = null
        var state = PadState.Neutral
        var lastStateMs = 0L
        var lastAskedMs = 0L
        @Volatile var strong = 0
        @Volatile var weak = 0
        var lastRumbleMs = 0L
    }

    /** Guards [slots] and everything in them. Never held while plugging or unplugging. */
    private val lock = Any()
    private val slots = HashMap<Int, Slot>()

    /** Set by the server: sends to a phone. */
    @Volatile
    var send: (sessionId: Int, Packet) -> Unit = { _, _ -> }

    private val _players = MutableStateFlow<Map<Int, Int>>(emptyMap())

    /** Phones with a working controller: session id → player number. */
    val players: StateFlow<Map<Int, Int>> = _players.asStateFlow()

    private val _wantsDriver = MutableStateFlow(false)

    /** A phone asked for a controller but the driver is missing. */
    val wantsDriver: StateFlow<Boolean> = _wantsDriver.asStateFlow()

    /** Plugging in and out can take a second, so neither runs on the network thread. */
    private val plugger = Executors.newSingleThreadExecutor { Thread(it, "pi-pad-plug").apply { isDaemon = true } }
    private val ticker = if (autoTick) {
        Executors.newSingleThreadScheduledExecutor { Thread(it, "pi-pad-tick").apply { isDaemon = true } }.also {
            it.scheduleWithFixedDelay({ runCatching { checkTimeouts() } }, TICK_MS, TICK_MS, TimeUnit.MILLISECONDS)
        }
    } else {
        null
    }

    /** The phone wants a controller; repeated while its controller screen is open. */
    fun request(sessionId: Int): Packet.PadInfo {
        synchronized(lock) {
            slots[sessionId]?.let { slot ->
                slot.lastAskedMs = clock()
                return info(sessionId, slot)
            }
        }
        val (status, message) = backend.availability()
        _wantsDriver.value = status == PadStatus.DriverMissing
        if (status != PadStatus.Ready) return Packet.PadInfo(sessionId, status, 0, message)
        synchronized(lock) {
            slots[sessionId]?.let { return info(sessionId, it) }
            val number = (1..MAX_PADS).firstOrNull { n -> slots.values.none { it.number == n } }
                ?: return Packet.PadInfo(sessionId, PadStatus.Full, 0, "")
            val slot = Slot(number).apply { lastAskedMs = clock() }
            slots[sessionId] = slot
            plugger.execute { plug(sessionId, slot) }
            return info(sessionId, slot)
        }
    }

    private fun info(sessionId: Int, slot: Slot): Packet.PadInfo {
        val device = slot.device
        val failed = slot.failed
        return when {
            device != null -> Packet.PadInfo(sessionId, PadStatus.Ready, playerOf(slot, device), "")
            failed != null -> Packet.PadInfo(sessionId, PadStatus.Failed, 0, failed)
            else -> Packet.PadInfo(sessionId, PadStatus.Starting, 0, "")
        }
    }

    private fun playerOf(slot: Slot, device: PadDevice) = device.player.takeIf { it in 1..MAX_PADS } ?: slot.number

    private fun plug(sessionId: Int, slot: Slot) {
        if (synchronized(lock) { slots[sessionId] !== slot }) return
        val result = runCatching {
            backend.plug { strong, weak ->
                slot.strong = strong
                slot.weak = weak
                send(sessionId, Packet.PadRumble(sessionId, strong, weak))
            }
        }
        val info = synchronized(lock) {
            if (slots[sessionId] !== slot) {
                null
            } else {
                result.onSuccess {
                    slot.device = it
                    Log.i("Controller ${playerOf(slot, it)} plugged in")
                    // What the phone pressed while waiting counts.
                    apply(slot, slot.state)
                }.onFailure {
                    slot.failed = it.message ?: it.javaClass.simpleName
                    Log.w("Couldn't create a controller: ${it.message}")
                }
                publish()
                info(sessionId, slot)
            }
        }
        // Null: the phone left while its controller was being plugged in.
        if (info == null) result.getOrNull()?.let { runCatching { it.close() } } else send(sessionId, info)
    }

    fun update(sessionId: Int, seq: Int, state: PadState) {
        synchronized(lock) {
            val slot = slots[sessionId] ?: return
            val last = slot.lastSeq
            if (last != null && !InputIds.newer(seq, last)) return
            slot.lastSeq = seq
            slot.lastStateMs = clock()
            if (state == slot.state) return
            slot.state = state
            apply(slot, state)
        }
    }

    private fun apply(slot: Slot, state: PadState) {
        val device = slot.device ?: return
        try {
            device.update(state)
        } catch (e: RuntimeException) {
            Log.w("Controller update failed: ${e.message}")
        }
    }

    internal fun checkTimeouts() {
        val now = clock()
        val rumbles = ArrayList<Packet.PadRumble>()
        val gone = synchronized(lock) {
            for ((id, slot) in slots) {
                if (!slot.state.isNeutral && now - slot.lastStateMs > SILENCE_MS) {
                    slot.state = PadState.Neutral
                    apply(slot, PadState.Neutral)
                }
                // Repeated so a lost packet can't cut it short; without them the phone stops by itself.
                if ((slot.strong or slot.weak) != 0 && now - slot.lastRumbleMs >= RUMBLE_REPEAT_MS) {
                    slot.lastRumbleMs = now
                    rumbles += Packet.PadRumble(id, slot.strong, slot.weak)
                }
            }
            slots.filter { now - it.value.lastAskedMs > ASK_TIMEOUT_MS }.keys.toList()
        }
        rumbles.forEach { send(it.sessionId, it) }
        gone.forEach(::release)
    }

    /** The phone left, closed its controller, or lost its permission. */
    fun release(sessionId: Int) {
        synchronized(lock) {
            val slot = slots.remove(sessionId) ?: return
            publish()
            apply(slot, PadState.Neutral)
            val device = slot.device ?: return
            plugger.execute {
                runCatching { device.close() }
                Log.i("Controller ${slot.number} unplugged")
            }
        }
    }

    fun driverReady(): Boolean = backend.availability().first == PadStatus.Ready

    /** After the driver was installed: phones that keep asking get a new try. */
    fun retryFailed() {
        _wantsDriver.value = false
        synchronized(lock) { slots.entries.removeAll { it.value.failed != null } }
    }

    private fun publish() {
        _players.value = slots.mapNotNull { (id, s) -> s.device?.let { id to playerOf(s, it) } }.toMap()
    }

    override fun close() {
        ticker?.shutdownNow()
        synchronized(lock) { slots.keys.toList() }.forEach(::release)
        plugger.shutdown()
        plugger.awaitTermination(2, TimeUnit.SECONDS)
        backend.close()
    }

    companion object {
        const val MAX_PADS = 4

        /** The phone repeats its state every 100 ms while anything is held. */
        const val SILENCE_MS = 300L

        /** The phone asks every second while the controller is open. */
        const val ASK_TIMEOUT_MS = 5_000L
        const val RUMBLE_REPEAT_MS = 250L
        private const val TICK_MS = 50L
    }
}
