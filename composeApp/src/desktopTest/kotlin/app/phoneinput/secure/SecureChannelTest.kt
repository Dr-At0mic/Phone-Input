package app.phoneinput.secure

import java.io.IOException
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class SecureChannelTest {
    private fun hex(s: String) = s.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    @Test
    fun hkdfMatchesRfc5869() {
        val okm = SecureChannel.hkdf(
            ikm = hex("0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b"),
            salt = hex("000102030405060708090a0b0c"),
            info = hex("f0f1f2f3f4f5f6f7f8f9"),
            length = 42,
        )
        assertContentEquals(hex("3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf34007208d5b887185865"), okm)
    }

    private fun pair(): Pair<SecureChannel, SecureChannel> {
        ServerSocket(0).use { server ->
            var responder: SecureChannel? = null
            val t = thread {
                val s = server.accept()
                responder = SecureChannel.handshake(s.getInputStream(), s.getOutputStream(), initiator = false)
            }
            val c = Socket("127.0.0.1", server.localPort)
            val initiator = SecureChannel.handshake(c.getInputStream(), c.getOutputStream(), initiator = true)
            t.join()
            return initiator to responder!!
        }
    }

    @Test
    fun bothSidesShowTheSameCodeAndDataFlowsBothWays() {
        val (a, b) = pair()
        assertEquals(a.code, b.code)
        assertEquals(6, a.code.length)
        val big = ByteArray(300_000) { (it * 31).toByte() }
        val writer = thread {
            a.output.write(big)
            a.output.flush()
        }
        val got = ByteArray(big.size)
        var n = 0
        while (n < got.size) n += b.input.read(got, n, got.size - n).also { assertTrue(it > 0) }
        writer.join()
        assertContentEquals(big, got)
        b.output.write("pong".toByteArray())
        b.output.flush()
        val pong = ByteArray(4)
        n = 0
        while (n < 4) n += a.input.read(pong, n, 4 - n)
        assertEquals("pong", pong.decodeToString())
    }

    @Test
    fun sessionsGetDifferentCodes() {
        val codes = (1..4).map { pair().first.code }.toSet()
        assertTrue(codes.size >= 3, "codes should vary: $codes")
    }

    @Test
    fun aChangedByteIsRejected() {
        ServerSocket(0).use { server ->
            // A relay that flips one byte of the first record after the handshake.
            val relayPort = ServerSocket(0)
            thread {
                val inner = Socket("127.0.0.1", server.localPort)
                val outer = relayPort.accept()
                thread { outer.getInputStream().copyTo(inner.getOutputStream()) }
                val src = inner.getInputStream()
                val dst = outer.getOutputStream()
                var count = 0
                while (true) {
                    val x = src.read()
                    if (x < 0) break
                    count++
                    // Handshake: 4+1+2+91 bytes. Flip a byte well inside the first record.
                    dst.write(if (count == 98 + 10) x xor 1 else x)
                    dst.flush()
                }
            }
            var responder: SecureChannel? = null
            val t = thread {
                val s = server.accept()
                responder = SecureChannel.handshake(s.getInputStream(), s.getOutputStream(), initiator = false)
                responder!!.output.write(ByteArray(100) { 7 })
                responder!!.output.flush()
            }
            val c = Socket("127.0.0.1", relayPort.localPort)
            val initiator = SecureChannel.handshake(c.getInputStream(), c.getOutputStream(), initiator = true)
            t.join()
            assertFailsWith<IOException> { initiator.input.read(ByteArray(100)) }
            relayPort.close()
        }
    }
}
