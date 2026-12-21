package app.phoneinput.desktop.pad

import app.phoneinput.desktop.input.InputInjector
import app.phoneinput.desktop.input.InputRouter
import app.phoneinput.desktop.net.StreamServer
import app.phoneinput.protocol.InputAction
import app.phoneinput.protocol.Packet
import app.phoneinput.protocol.PacketCodec
import app.phoneinput.protocol.PadButton
import app.phoneinput.protocol.PadState
import app.phoneinput.protocol.PadStatus
import app.phoneinput.protocol.PhoneInputProtocol
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

class PadRouterTest {
    private class FakePad(override val player: Int, val rumble: (Int, Int) -> Unit) : PadDevice {
        val states = CopyOnWriteArrayList<PadState>()
        @Volatile var closed = false

        override fun update(state: PadState) {
            states += state
        }

        override fun close() {
            closed = true
        }
    }

    private class FakeBackend(var status: PadStatus = PadStatus.Ready) : PadBackend {
        val pads = CopyOnWriteArrayList<FakePad>()
        @Volatile var gate: CountDownLatch? = null
        @Volatile var error: String? = null

        override fun availability() = status to ""

        override fun plug(onRumble: (Int, Int) -> Unit): PadDevice {
            gate?.await()
            error?.let { throw IllegalStateException(it) }
            return FakePad(0, onRumble).also { pads += it }
        }
    }

    private var now = 1_000L
    private val backend = FakeBackend()
    private val sent = CopyOnWriteArrayList<Packet>()
    private val router = PadRouter(backend, { now }, autoTick = false).also { r -> r.send = { _, p -> sent += p } }
    private val a = PadState(PadButton.A)

    @AfterTest
    fun tearDown() = router.close()

    private fun waitFor(what: String, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + 2_000
        while (!condition()) {
            if (System.currentTimeMillis() > end) fail(what)
            Thread.sleep(2)
        }
    }

    private fun plug(id: Int): FakePad {
        val before = backend.pads.size
        assertEquals(PadStatus.Starting, router.request(id).status)
        waitFor("plugged in") { id in router.players.value }
        return backend.pads[before]
    }

    @Test
    fun plugsInAndPassesNewStatesOnce() {
        val pad = plug(1)
        assertEquals(Packet.PadInfo(1, PadStatus.Ready, 1, ""), router.request(1))
        router.update(1, 65535, a)
        router.update(1, 65535, PadState.Neutral) // repeated number
        router.update(1, 0, a) // same state again
        router.update(1, 1, PadState.Neutral) // the counter wrapped
        router.update(1, 65000, a) // late datagram
        assertEquals(listOf(PadState.Neutral, a, PadState.Neutral), pad.states.toList())
    }

    @Test
    fun whatWasPressedWhilePluggingInCounts() {
        backend.gate = CountDownLatch(1)
        router.request(1)
        router.update(1, 1, a)
        backend.gate!!.countDown()
        waitFor("plugged in") { backend.pads.firstOrNull()?.states?.lastOrNull() == a }
    }

    @Test
    fun leavingWhilePluggingInLeavesNothingBehind() {
        backend.gate = CountDownLatch(1)
        router.request(1)
        router.release(1)
        backend.gate!!.countDown()
        // Either never created, or closed again.
        Thread.sleep(50)
        assertTrue(backend.pads.all { it.closed } && router.players.value.isEmpty())
    }

    @Test
    fun silenceWhileHoldingLetsGo() {
        val pad = plug(1)
        router.update(1, 1, a)
        now += PadRouter.SILENCE_MS
        router.checkTimeouts()
        assertEquals(a, pad.states.last())
        now += 1
        router.checkTimeouts()
        assertEquals(PadState.Neutral, pad.states.last())
        router.update(1, 2, a)
        assertEquals(a, pad.states.last(), "comes back with the next packet")
    }

    @Test
    fun aPhoneThatStopsAskingIsUnplugged() {
        val pad = plug(1)
        now += PadRouter.ASK_TIMEOUT_MS + 1
        router.checkTimeouts()
        waitFor("closed") { pad.closed }
        assertTrue(router.players.value.isEmpty())
    }

    @Test
    fun fourPlayersAndSlotsAreReused() {
        val pads = (1..4).map(::plug)
        assertEquals(mapOf(1 to 1, 2 to 2, 3 to 3, 4 to 4), router.players.value)
        assertEquals(PadStatus.Full, router.request(5).status)
        router.release(2)
        waitFor("closed") { pads[1].closed }
        plug(5)
        assertEquals(2, router.players.value[5])
    }

    @Test
    fun missingDriverAndFailuresAreReported() {
        backend.status = PadStatus.DriverMissing
        assertEquals(PadStatus.DriverMissing, router.request(1).status)
        assertTrue(router.wantsDriver.value)
        backend.status = PadStatus.Ready
        backend.error = "boom"
        router.request(1)
        waitFor("reported") { sent.any { it == Packet.PadInfo(1, PadStatus.Failed, 0, "boom") } }
        assertEquals("boom", router.request(1).message)
        backend.error = null
        router.retryFailed()
        plug(1)
        assertTrue(!router.wantsDriver.value)
    }

    @Test
    fun rumbleIsSentAndRepeatedWhileItLasts() {
        val pad = plug(1)
        sent.clear()
        pad.rumble(200, 0)
        now += PadRouter.RUMBLE_REPEAT_MS
        router.checkTimeouts()
        pad.rumble(0, 0)
        now += PadRouter.RUMBLE_REPEAT_MS
        router.checkTimeouts()
        assertEquals(listOf<Packet>(Packet.PadRumble(1, 200, 0), Packet.PadRumble(1, 200, 0), Packet.PadRumble(1, 0, 0)), sent.toList())
    }

    private object NoInput : InputInjector {
        override fun unavailableReason(): String? = null
        override fun move(dx: Int, dy: Int) {}
        override fun scroll(h: Int, v: Int) {}
        override fun button(button: Int, down: Boolean) {}
        override fun key(code: Int, down: Boolean) = true
        override fun text(text: String) {}
        override fun action(action: InputAction) {}
    }

    /** The real server over UDP: permission first, then the controller, and it goes when revoked. */
    @Test
    fun needsTheUsersPermission() {
        val loopback = InetAddress.getLoopbackAddress()
        StreamServer(listenPort = 0, usbPort = 0).use { server ->
            server.input = InputRouter(NoInput)
            server.pads = router
            server.start()
            DatagramSocket(0, loopback).use { socket ->
                socket.soTimeout = 2_000
                val target = InetSocketAddress(loopback, server.boundPort)
                fun send(p: Packet) = PacketCodec.encode(p).let { socket.send(DatagramPacket(it, it.size, target)) }
                fun <T : Packet> next(type: Class<T>): T {
                    while (true) {
                        val dp = DatagramPacket(ByteArray(PhoneInputProtocol.MAX_PACKET_BYTES), PhoneInputProtocol.MAX_PACKET_BYTES)
                        socket.receive(dp)
                        val p = PacketCodec.decode(dp.data, dp.length)
                        if (type.isInstance(p)) return type.cast(p)
                    }
                }
                send(Packet.Hello(9, 48_000, 1, "Pad phone"))
                next(Packet.HelloAck::class.java)
                send(Packet.PadRequest(9, true))
                assertEquals(PadStatus.NotAllowed, next(Packet.PadInfo::class.java).status)
                send(Packet.PadUpdate(9, 1, a))
                assertTrue(backend.pads.isEmpty(), "nothing is created without permission")

                send(Packet.InputRequest(9, "install"))
                next(Packet.InputState::class.java)
                server.setControl(9, true)
                send(Packet.PadRequest(9, true))
                assertEquals(PadStatus.Starting, next(Packet.PadInfo::class.java).status)
                assertEquals(PadStatus.Ready, next(Packet.PadInfo::class.java).status)
                send(Packet.PadUpdate(9, 2, a))
                waitFor("pressed") { backend.pads[0].states.lastOrNull() == a }
                send(Packet.PadPing(9, 77))
                assertEquals(77, next(Packet.PadPing::class.java).timestampNs)

                server.setControl(9, false)
                waitFor("unplugged") { backend.pads[0].closed }
                assertEquals(PadState.Neutral, backend.pads[0].states.last())
            }
        }
    }
}
