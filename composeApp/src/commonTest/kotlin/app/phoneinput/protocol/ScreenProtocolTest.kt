package app.phoneinput.protocol

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ScreenProtocolTest {
    @Test
    fun screenPacketsRoundTrip() {
        val packets = listOf(
            Packet.ScreenAsk(7, 42, true),
            Packet.ScreenAsk(-1, 0, false),
            Packet.ScreenAnswer(7, 42, allow = true, control = false, model = "Pixel 8"),
            Packet.ScreenAnswer(7, 43, allow = false, control = true, model = ""),
            Packet.ScreenAnswer(7, 44, allow = true, control = true, model = "Pixel 8", basic = true),
            Packet.ScreenState(7, on = true, control = true, paused = false, message = ""),
            Packet.ScreenState(7, on = false, control = false, paused = true, message = "USB debugging is off"),
            Packet.ScreenCommand(7, stop = true, control = false, paused = false),
            Packet.ScreenCommand(7, stop = false, control = true, paused = true),
            Packet.ScreenOffer(7),
        )
        packets.forEach { assertEquals(it, PacketCodec.decode(PacketCodec.encode(it))) }
        val audio = PacketCodec.decode(PacketCodec.encode(Packet.PhoneAudio(7, 99, byteArrayOf(1, 2, 3)))) as Packet.PhoneAudio
        assertEquals(7, audio.sessionId)
        assertEquals(99, audio.seq)
        assertEquals(listOf<Byte>(1, 2, 3), audio.data.toList())
    }

    private fun decodeAll(bytes: ByteArray, server: Boolean): List<Any?> =
        ScreenFrameReader().feed(bytes).map { (t, p) -> if (server) ServerMsg.decode(t, p) else ControlMsg.decode(t, p) }

    @Test
    fun controlMessagesRoundTrip() {
        val msgs = listOf(
            ControlMsg.Touch(ScreenWire.TOUCH_DOWN, 540, 1200, 1080, 2400),
            ControlMsg.Scroll(10, 20, 1080, 2400, -1.5f, 2f),
            ControlMsg.Key(true, 29, 0x1000),
            ControlMsg.Text("héllo ✓"),
            ControlMsg.Button(PhoneButton.Recents),
            ControlMsg.KeyFrame,
            ControlMsg.Pause(true),
        )
        assertEquals(msgs, decodeAll(msgs.fold(ByteArray(0)) { acc, m -> acc + m.encode() }, server = false))
    }

    @Test
    fun serverMessagesSurviveArbitraryChunking() {
        val frameData = ByteArray(70_000) { (it * 31).toByte() }
        val msgs = listOf(
            ServerMsg.Hello(ScreenWire.VERSION, "Pixel 8", 35),
            ServerMsg.VideoSize(864, 1920, 1080, 2400),
            ServerMsg.Frame(ScreenWire.FLAG_CONFIG, 0, byteArrayOf(0, 0, 0, 1, 0x67)),
            ServerMsg.Frame(ScreenWire.FLAG_KEY_FRAME, 16_666, frameData),
            ServerMsg.Error("Can't capture the screen"),
            ServerMsg.ControlReady(false),
            ServerMsg.ControlReady(true),
        )
        val stream = msgs.fold(ByteArray(0)) { acc, m -> acc + m.encode() }
        val reader = ScreenFrameReader()
        val got = ArrayList<ServerMsg?>()
        var pos = 0
        var step = 1
        while (pos < stream.size) {
            val n = minOf(step, stream.size - pos)
            reader.feed(stream, pos, n).forEach { (t, p) -> got += ServerMsg.decode(t, p) }
            pos += n
            step = step * 3 + 1
        }
        assertEquals(msgs.size, got.size)
        assertEquals(msgs[0], got[0])
        assertEquals(msgs[1], got[1])
        val key = assertIs<ServerMsg.Frame>(got[3])
        assertTrue(key.keyFrame)
        assertEquals(16_666, key.ptsUs)
        assertContentEquals(frameData, key.data)
        assertTrue(assertIs<ServerMsg.Frame>(got[2]).config)
        assertEquals(msgs.drop(4), got.drop(4))
    }

    @Test
    fun oversizedMessageIsRejected() {
        val bad = byteArrayOf(ScreenWire.T_FRAME.toByte(), 0x7F, 0, 0, 0)
        assertFailsWith<IllegalArgumentException> { ScreenFrameReader().feed(bad) }
    }

    @Test
    fun pcScreenMessagesRoundTrip() {
        val server = listOf(
            ServerMsg.Displays(listOf(ServerMsg.Display(1920, 1080, "Display 1"), ServerMsg.Display(2560, 1440, "Dell U27")), 1),
            ServerMsg.State(control = true, paused = false),
            ServerMsg.State(control = false, paused = true),
        )
        for (m in server) {
            val f = m.encode()
            val (type, payload) = ScreenFrameReader().feed(f, 0, f.size).single()
            assertEquals(m, ServerMsg.decode(type, payload))
        }
        val control = listOf(
            ControlMsg.SelectDisplay(1),
            ControlMsg.Tap(0x28, 3),
            ControlMsg.Click(10, 20, 1280, 720, 2),
            ControlMsg.ViewHello(1, "Pixel 8", control = true),
            ControlMsg.SourceHello(1, "Pixel 8", "Pixel 8 Pro"),
            ControlMsg.Touch(ScreenWire.TOUCH_HOVER, 5, 6, 100, 200),
        )
        for (m in control) {
            val f = m.encode()
            val (type, payload) = ScreenFrameReader().feed(f, 0, f.size).single()
            assertEquals(m, ControlMsg.decode(type, payload))
        }
    }
}
