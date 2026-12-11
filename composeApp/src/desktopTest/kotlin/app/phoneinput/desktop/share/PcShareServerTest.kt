package app.phoneinput.desktop.share

import app.phoneinput.desktop.screen.H264Decoder
import app.phoneinput.protocol.ControlMsg
import app.phoneinput.protocol.ScreenFrameReader
import app.phoneinput.protocol.ServerMsg
import app.phoneinput.secure.SecureChannel
import java.awt.GraphicsEnvironment
import java.net.ServerSocket
import java.net.Socket
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * A fake phone asks to see this computer's screen. Captures the real screen (kept in memory only);
 * sends no input, so the mouse and keyboard aren't touched.
 */
class PcShareServerTest {
    private fun freePort() = ServerSocket(0).use { it.localPort }

    private class Phone(port: Int, control: Boolean = false) {
        val socket = Socket("127.0.0.1", port)
        val ch = SecureChannel.handshake(socket.getInputStream(), socket.getOutputStream(), initiator = true)
        val reader = ScreenFrameReader()
        val queue = ArrayDeque<ServerMsg>()
        private val buf = ByteArray(256 * 1024)

        init {
            ch.output.write(ControlMsg.ViewHello(1, "Test phone", control).encode())
            ch.output.flush()
        }

        fun next(): ServerMsg {
            while (queue.isEmpty()) {
                val n = ch.input.read(buf)
                check(n >= 0) { "closed" }
                reader.feed(buf, 0, n).forEach { (t, p) -> ServerMsg.decode(t, p)?.let(queue::addLast) }
            }
            return queue.removeFirst()
        }
    }

    private fun waitRequest(server: PcShareServer): ShareRequest {
        val until = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < until) {
            server.requests.value.firstOrNull()?.let { return it }
            Thread.sleep(20)
        }
        error("no request")
    }

    @Test
    fun declinedPhoneGetsAnError() {
        val port = freePort()
        PcShareServer(port, typeText = {}, tapKey = { _, _ -> }).use { server ->
            server.bind()
            server.start()
            val phone = Phone(port)
            val req = waitRequest(server)
            assertEquals("Test phone", req.phoneName)
            assertEquals(phone.ch.code, req.code)
            server.answer(req.id, allow = false, control = false, display = 0)
            assertIs<ServerMsg.Error>(phone.next())
        }
    }

    @Test
    fun allowedPhoneSeesTheScreen() {
        if (GraphicsEnvironment.isHeadless()) return
        val port = freePort()
        PcShareServer(port, typeText = {}, tapKey = { _, _ -> }).use { server ->
            server.bind()
            server.start()
            val phone = Phone(port)
            val req = waitRequest(server)
            server.answer(req.id, allow = true, control = false, display = 0)
            assertIs<ServerMsg.Hello>(phone.next())
            val state = assertIs<ServerMsg.State>(phone.next())
            assertEquals(false, state.control)
            val displays = assertIs<ServerMsg.Displays>(phone.next())
            assertTrue(displays.displays.isNotEmpty())
            val size = assertIs<ServerMsg.VideoSize>(phone.next())
            var picture: Pair<Int, Int>? = null
            val dec = H264Decoder { w, h, _ -> picture = w to h }
            val until = System.currentTimeMillis() + 15_000
            while (picture == null && System.currentTimeMillis() < until) {
                val m = phone.next()
                if (m is ServerMsg.Frame) dec.decode(m.data, m.config, m.ptsUs)
            }
            dec.close()
            assertEquals(size.width to size.height, assertNotNull(picture, "no picture"))
            assertEquals(1, server.sessions.value.size)
            println("PC SHARE OK ${size.width}x${size.height} via ${server.sessions.value.first().encoder}")
            phone.socket.close()
        }
    }
}
