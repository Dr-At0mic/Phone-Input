package app.phoneinput.protocol

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InputProtocolTest {
    @Test
    fun inputPacketRoundTrips() {
        val events = listOf(
            InputEvent.Button(1, MouseButton.LEFT, true),
            InputEvent.Button(2, MouseButton.LEFT, false),
            InputEvent.Key(65535, Keys.SHIFT, true),
            InputEvent.Tap(3, Keys.letter('c'), Mods.CTRL),
            InputEvent.Text(4, "Héllo, wörld ✓"),
            InputEvent.Action(5, InputAction.LockScreen),
        )
        val p = PacketCodec.decode(PacketCodec.encode(Packet.Input(42, -1200, 37, 0, -360, events)))
        assertIs<Packet.Input>(p)
        assertEquals(42, p.sessionId)
        assertEquals(-1200, p.dx)
        assertEquals(37, p.dy)
        assertEquals(0, p.scrollX)
        assertEquals(-360, p.scrollY)
        assertEquals(events, p.events)
    }

    @Test
    fun deltasAreClampedToSixteenBits() {
        val p = PacketCodec.decode(PacketCodec.encode(Packet.Input(1, 100_000, -100_000, 0, 0, emptyList())))
        assertIs<Packet.Input>(p)
        assertEquals(32767, p.dx)
        assertEquals(-32768, p.dy)
    }

    @Test
    fun longTextIsCutOnACharacterBoundary() {
        val text = "é".repeat(150) // 300 bytes
        val p = PacketCodec.decode(PacketCodec.encode(Packet.Input(1, 0, 0, 0, 0, listOf(InputEvent.Text(1, text)))))
        assertIs<Packet.Input>(p)
        val sent = (p.events.single() as InputEvent.Text).text
        assertEquals("é".repeat(100), sent)
        assertEquals(PacketCodec.eventSize(InputEvent.Text(1, text)), 4 + 200)
    }

    @Test
    fun accessPacketsRoundTrip() {
        val request = Packet.InputRequest(9, "3f1c2a8e-0000-4000-8000-123456789abc")
        assertEquals(request, PacketCodec.decode(PacketCodec.encode(request)))
        val state = Packet.InputState(9, InputAccess.Unavailable, "Allow access to /dev/uinput")
        assertEquals(state, PacketCodec.decode(PacketCodec.encode(state)))
    }

    @Test
    fun truncatedInputIsRejected() {
        val bytes = PacketCodec.encode(Packet.Input(1, 0, 0, 0, 0, listOf(InputEvent.Text(1, "hello"))))
        assertNull(PacketCodec.decode(bytes, bytes.size - 2))
    }

    @Test
    fun idsWrap() {
        assertTrue(InputIds.newer(1, 0))
        assertTrue(InputIds.newer(0, 0xFFFF))
        assertFalse(InputIds.newer(5, 5))
        assertFalse(InputIds.newer(4, 5))
    }

    @Test
    fun usLayoutCoversAscii() {
        assertEquals(Keys.letter('a') to false, Keys.forChar('a'))
        assertEquals(Keys.letter('z') to true, Keys.forChar('Z'))
        assertEquals(Keys.N0 to true, Keys.forChar(')'))
        assertEquals(Keys.N1 to true, Keys.forChar('!'))
        assertEquals(Keys.N1 + 8 to false, Keys.forChar('9'))
        assertEquals(Keys.SLASH to true, Keys.forChar('?'))
        for (c in ' '..'~') assertTrue(Keys.forChar(c) != null, "no key for '$c'")
        assertNull(Keys.forChar('é'))
    }
}
