package app.phoneinput.desktop.net

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.ServerSocket
import java.security.cert.X509Certificate
import java.util.Base64
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The browser mic end to end: real TLS with the generated certificate, a WebSocket client, a real StreamServer. */
class BrowserMicServerTest {
    private val dir = File(System.getProperty("java.io.tmpdir"), "pm-browser-test-${Random.nextInt(1_000_000)}").apply { mkdirs() }
    private val server = StreamServer(listenPort = 0, usbPort = null).also { it.start() }
    private val port = ServerSocket(0).use { it.localPort }
    private val browser = BrowserMicServer(server, "secret-key", File(dir, "cert.p12"), port)

    @AfterTest
    fun tearDown() {
        browser.close()
        server.close()
        dir.deleteRecursively()
    }

    private val trustAll = SSLContext.getInstance("TLS").apply {
        init(null, arrayOf<TrustManager>(object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {}
            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {}
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }), null)
    }

    private fun connect(): SSLSocket = (trustAll.socketFactory.createSocket("127.0.0.1", port) as SSLSocket).apply { soTimeout = 5_000 }

    private fun readHead(input: InputStream): String {
        val out = ByteArrayOutputStream()
        while (!out.toString(Charsets.ISO_8859_1).endsWith("\r\n\r\n")) out.write(input.read().also { check(it >= 0) })
        return out.toString(Charsets.ISO_8859_1)
    }

    private fun clientFrame(out: OutputStream, opcode: Int, payload: ByteArray) {
        val mask = Random.nextBytes(4)
        out.write(0x80 or opcode)
        when {
            payload.size < 126 -> out.write(0x80 or payload.size)
            else -> { out.write(0x80 or 126); out.write(payload.size ushr 8); out.write(payload.size and 0xFF) }
        }
        out.write(mask)
        out.write(ByteArray(payload.size) { (payload[it].toInt() xor mask[it and 3].toInt()).toByte() })
        out.flush()
    }

    private fun serverText(input: DataInputStream): String {
        val b0 = input.readUnsignedByte()
        assertEquals(0x81, b0, "a final text frame")
        val len = when (val l = input.readUnsignedByte()) { 126 -> input.readUnsignedShort(); else -> l }
        return ByteArray(len).also(input::readFully).toString(Charsets.UTF_8)
    }

    @Test
    fun servesThePageOverTlsWithTheGeneratedCertificate() {
        assertTrue(browser.start())
        connect().use { s ->
            s.outputStream.write("GET / HTTP/1.1\r\nHost: x\r\n\r\n".toByteArray())
            val head = readHead(s.inputStream)
            assertTrue(head.startsWith("HTTP/1.1 200"), head)
            assertTrue(s.inputStream.readBytes().toString(Charsets.UTF_8).contains("PhoneInput"))
            val cert = s.session.peerCertificates.single() as X509Certificate
            assertTrue(cert.subjectX500Principal.name.contains("PhoneInput"))
        }
    }

    @Test
    fun refusesAWebSocketWithoutTheKey() {
        assertTrue(browser.start())
        connect().use { s ->
            s.outputStream.write("GET /ws?k=wrong HTTP/1.1\r\nHost: x\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==\r\nSec-WebSocket-Version: 13\r\n\r\n".toByteArray())
            assertTrue(readHead(s.inputStream).startsWith("HTTP/1.1 403"))
        }
    }

    @Test
    fun aBrowserBecomesALiveDeviceAndItsAudioArrives() {
        assertTrue(browser.start())
        connect().use { s ->
            val out = s.outputStream
            val input = DataInputStream(s.inputStream)
            val key = Base64.getEncoder().encodeToString(Random.nextBytes(16))
            out.write("GET /ws?k=secret-key HTTP/1.1\r\nHost: x\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Key: $key\r\nSec-WebSocket-Version: 13\r\n\r\n".toByteArray())
            val head = readHead(input)
            assertTrue(head.startsWith("HTTP/1.1 101"), head)

            clientFrame(out, 0x1, """{"t":"hello","name":"Pixel 9 (Chrome)"}""".toByteArray())
            assertEquals("""{"t":"ack","ok":true}""", serverText(input))
            // The first phone becomes the active mic.
            assertEquals("""{"t":"state","active":true}""", serverText(input))

            val frame = ByteArray(960) { if (it % 2 == 0) 0x10 else 0x20 } // 0x2010 = 8208 per sample
            repeat(20) { clientFrame(out, 0x2, frame) }
            clientFrame(out, 0x1, """{"t":"ping","ts":1234}""".toByteArray())
            var pong: String
            do pong = serverText(input) while (!pong.contains("pong"))
            assertTrue(pong.startsWith("""{"t":"pong","ts":1234"""), pong)

            val device = assertNotNull(server.snapshot.value.devices.singleOrNull { it.connected })
            assertEquals("Pixel 9 (Chrome)", device.name)
            assertEquals(Transport.Browser, device.transport)
            assertTrue(server.bufferedMs() > 0, "audio reached the jitter buffer")
        }
        // Closing the socket ends the session.
        val deadline = System.currentTimeMillis() + 3_000
        while (server.snapshot.value.devices.any { it.connected } && System.currentTimeMillis() < deadline) Thread.sleep(50)
        assertTrue(server.snapshot.value.devices.none { it.connected })
    }
}
