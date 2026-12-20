package app.phoneinput.desktop.net

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** A complete message from the browser (RFC 6455; fragments are joined). */
internal sealed class WsMessage {
    class Text(val text: String) : WsMessage()
    class Binary(val data: ByteArray) : WsMessage()
    class Ping(val data: ByteArray) : WsMessage()
}

/** Reads client frames (always masked). Returns null on a close frame. */
internal class WebSocketReader(input: InputStream) {
    private val input = DataInputStream(input)

    fun next(): WsMessage? {
        var opcode = -1
        val message = ByteArrayOutputStream()
        while (true) {
            val b0 = input.readUnsignedByte()
            val b1 = input.readUnsignedByte()
            val fin = b0 and 0x80 != 0
            val op = b0 and 0x0F
            if (b1 and 0x80 == 0) throw IOException("Unmasked client frame")
            val length = when (val l = b1 and 0x7F) {
                126 -> input.readUnsignedShort().toLong()
                127 -> input.readLong()
                else -> l.toLong()
            }
            if (length < 0 || length > MAX_MESSAGE) throw IOException("Frame too large ($length bytes)")
            val mask = ByteArray(4).also(input::readFully)
            val payload = ByteArray(length.toInt()).also(input::readFully)
            for (i in payload.indices) payload[i] = (payload[i].toInt() xor mask[i and 3].toInt()).toByte()
            when (op) {
                0x8 -> return null
                0x9 -> return WsMessage.Ping(payload)
                0xA -> continue // pong
                0x0 -> if (opcode < 0) throw IOException("Continuation without a start")
                0x1, 0x2 -> opcode = op
                else -> throw IOException("Unknown opcode $op")
            }
            message.write(payload)
            if (message.size() > MAX_MESSAGE) throw IOException("Message too large")
            if (fin) {
                val bytes = message.toByteArray()
                return if (opcode == 0x1) WsMessage.Text(bytes.toString(Charsets.UTF_8)) else WsMessage.Binary(bytes)
            }
        }
    }

    private companion object {
        const val MAX_MESSAGE = 64 * 1024L
    }
}

/** Writes server frames (never masked); safe to call from several threads. */
internal class WebSocketWriter(private val output: OutputStream) {
    fun text(text: String) = frame(0x1, text.toByteArray(Charsets.UTF_8))
    fun pong(data: ByteArray) = frame(0xA, data)

    @Synchronized
    private fun frame(opcode: Int, payload: ByteArray) {
        val header = ByteArrayOutputStream()
        header.write(0x80 or opcode)
        when {
            payload.size < 126 -> header.write(payload.size)
            payload.size < 65536 -> { header.write(126); header.write(payload.size ushr 8); header.write(payload.size and 0xFF) }
            else -> throw EOFException("Frame too large")
        }
        output.write(header.toByteArray())
        output.write(payload)
        output.flush()
    }
}
