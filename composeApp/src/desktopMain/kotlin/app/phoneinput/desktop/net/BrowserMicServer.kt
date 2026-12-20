package app.phoneinput.desktop.net

import app.phoneinput.desktop.Log
import app.phoneinput.protocol.Codec
import app.phoneinput.protocol.Packet
import app.phoneinput.protocol.PacketCodec
import app.phoneinput.protocol.PhoneInputProtocol
import app.phoneinput.protocol.StreamFraming
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.SSLServerSocket
import kotlin.concurrent.thread
import kotlin.random.Random

/**
 * "Nothing to install": any phone browser can be the mic. Serves the mic page over HTTPS on [port] and takes
 * the audio back over a WebSocket (16-bit 48 kHz mono, 480-sample binary messages).
 *
 * Each browser becomes an ordinary stream peer of [server] (the same path USB phones use), so it shows in the
 * device list and gets the jitter buffer, stats, noise removal and gain like any phone. Only pages opened from
 * the QR code can send audio: the WebSocket needs [token], which is in the QR link's #fragment.
 */
class BrowserMicServer(
    private val server: StreamServer,
    private val token: String,
    private val certStore: File,
    private val port: Int = PhoneInputProtocol.BROWSER_PORT,
) : Closeable {
    @Volatile private var socket: ServerSocket? = null
    @Volatile private var closed = false

    /** Starts listening; false (reason logged) when the port is taken or TLS can't be set up. */
    fun start(): Boolean = try {
        val ssl = SelfSignedCert.sslContext(certStore)
        val s = ssl.serverSocketFactory.createServerSocket(port) as SSLServerSocket
        socket = s
        thread(name = "pm-browser-accept", isDaemon = true) { acceptLoop(s) }
        Log.i("Browser mic page on https://*:$port")
        true
    } catch (e: Exception) {
        Log.w("Browser mic unavailable: ${e.message}")
        false
    }

    private fun acceptLoop(s: ServerSocket) {
        while (!closed) {
            val client = try {
                s.accept()
            } catch (e: IOException) {
                if (!closed) Log.w("Browser mic accept failed: ${e.message}")
                return
            }
            thread(name = "pm-browser-client", isDaemon = true) { serveClient(client) }
        }
    }

    private fun serveClient(client: Socket) {
        try {
            client.soTimeout = 15_000
            val input = client.getInputStream()
            val out = client.getOutputStream()
            val request = HttpRequest.read(input) ?: return client.close()
            when {
                request.path == "/ws" && request.header("upgrade").equals("websocket", ignoreCase = true) -> {
                    if (request.query("k") != token) {
                        respond(out, 403, "text/plain", "Scan the QR code in PhoneInput on the computer again.".toByteArray())
                        return client.close()
                    }
                    val key = request.header("sec-websocket-key") ?: return client.close()
                    val accept = Base64.getEncoder().encodeToString(
                        MessageDigest.getInstance("SHA-1").digest((key + WS_GUID).toByteArray(Charsets.US_ASCII)),
                    )
                    out.write(
                        ("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n" +
                            "Sec-WebSocket-Accept: $accept\r\n\r\n").toByteArray(Charsets.US_ASCII),
                    )
                    out.flush()
                    client.soTimeout = 0
                    BrowserConnection(client, input, out, server).run()
                }
                request.path == "/" || request.path == "/index.html" -> {
                    respond(out, 200, "text/html; charset=utf-8", page())
                    client.close()
                }
                else -> {
                    respond(out, 404, "text/plain", "Not found".toByteArray())
                    client.close()
                }
            }
        } catch (e: IOException) {
            // A browser that dropped the connection or refused the certificate mid-handshake.
            Log.i("Browser client ended: ${e.message}")
            runCatching { client.close() }
        }
    }

    private fun page(): ByteArray =
        BrowserMicServer::class.java.getResourceAsStream("/web/mic.html")?.use { it.readBytes() }
            ?: "PhoneInput: the mic page is missing from this build.".toByteArray()

    private fun respond(out: OutputStream, code: Int, type: String, body: ByteArray) {
        val reason = when (code) { 200 -> "OK"; 403 -> "Forbidden"; else -> "Not Found" }
        out.write(
            ("HTTP/1.1 $code $reason\r\nContent-Type: $type\r\nContent-Length: ${body.size}\r\n" +
                "Cache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nReferrer-Policy: no-referrer\r\n" +
                "Permissions-Policy: microphone=(self)\r\nConnection: close\r\n\r\n").toByteArray(Charsets.US_ASCII),
        )
        out.write(body)
        out.flush()
    }

    override fun close() {
        closed = true
        runCatching { socket?.close() }
    }

    companion object {
        private const val WS_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"

        fun newToken(): String = Base64.getUrlEncoder().withoutPadding().encodeToString(Random.nextBytes(18))
    }
}

/** The request line and headers of one HTTP request (no body: the page only needs GETs). */
internal class HttpRequest(val path: String, private val rawQuery: String, private val headers: Map<String, String>) {
    fun header(name: String): String? = headers[name.lowercase()]

    fun query(name: String): String? = rawQuery.split('&').firstNotNullOfOrNull { part ->
        val (k, v) = part.split('=', limit = 2).let { it[0] to it.getOrElse(1) { "" } }
        if (k == name) java.net.URLDecoder.decode(v, Charsets.UTF_8) else null
    }

    companion object {
        fun read(input: InputStream): HttpRequest? {
            val lines = mutableListOf<String>()
            val line = StringBuilder()
            var total = 0
            while (true) {
                val b = input.read()
                if (b < 0) return null
                if (++total > 16 * 1024) return null
                if (b == '\n'.code) {
                    val l = line.toString().trimEnd('\r')
                    line.clear()
                    if (l.isEmpty()) break
                    lines += l
                } else {
                    line.append(b.toChar())
                }
            }
            val parts = lines.firstOrNull()?.split(' ') ?: return null
            if (parts.size < 2 || parts[0] != "GET") return null
            val target = parts[1]
            val headers = lines.drop(1).mapNotNull { h ->
                val i = h.indexOf(':')
                if (i <= 0) null else h.substring(0, i).trim().lowercase() to h.substring(i + 1).trim()
            }.toMap()
            return HttpRequest(target.substringBefore('?'), target.substringAfter('?', ""), headers)
        }
    }
}

/**
 * One browser on the WebSocket, turned into PhoneInput packets: a pipe carries framed packets into the stream
 * server's reader, and the server's replies come back through [toBrowser] as small JSON messages.
 */
private class BrowserConnection(
    private val socket: Socket,
    private val input: InputStream,
    private val output: OutputStream,
    private val server: StreamServer,
) {
    private val sessionId = Random.nextInt(1, Int.MAX_VALUE)
    private val seq = AtomicInteger()
    private val toServer = PipedOutputStream()
    private val fromBrowser = PipedInputStream(toServer, 64 * 1024)
    private val ws = WebSocketWriter(output)

    /** Packets from the server (framed) → JSON for the page. */
    private val toBrowser = object : OutputStream() {
        private val pending = ByteArrayOutputStream()

        override fun write(b: Int) = pending.write(b)
        override fun write(b: ByteArray, off: Int, len: Int) = pending.write(b, off, len)

        override fun flush() {
            val bytes = pending.toByteArray()
            var i = 0
            while (bytes.size - i >= 2) {
                val n = ((bytes[i].toInt() and 0xFF) shl 8) or (bytes[i + 1].toInt() and 0xFF)
                if (bytes.size - i - 2 < n) break
                PacketCodec.decode(bytes.copyOfRange(i + 2, i + 2 + n), n)?.let(::reply)
                i += 2 + n
            }
            pending.reset()
            pending.write(bytes, i, bytes.size - i)
        }
    }

    private val peer = StreamPeer(Transport.Browser, fromBrowser, toBrowser, Closeable {
        runCatching { toServer.close() }
        runCatching { socket.close() }
    })

    fun run() {
        server.serve(peer)
        try {
            val reader = WebSocketReader(input)
            while (true) {
                val msg = reader.next() ?: break
                when (msg) {
                    is WsMessage.Text -> onText(msg.text)
                    is WsMessage.Binary -> onAudio(msg.data)
                    is WsMessage.Ping -> ws.pong(msg.data)
                }
            }
        } catch (_: EOFException) {
        } catch (_: SocketException) {
        } catch (e: IOException) {
            Log.i("Browser mic connection ended: ${e.message}")
        } finally {
            peer.close() // ends the server's reader with EOF, which removes the session
        }
    }

    private fun onText(text: String) {
        val type = Json.string(text, "t")
        when (type) {
            "hello" -> {
                val name = Json.string(text, "name")?.take(PhoneInputProtocol.MAX_NAME_CHARS)?.ifBlank { null } ?: "Browser"
                toServer(Packet.Hello(sessionId, PhoneInputProtocol.SAMPLE_RATE, PhoneInputProtocol.CHANNELS, name, Codec.Pcm.bit))
            }
            "ping" -> {
                val ts = Json.long(text, "ts") ?: return
                toServer(Packet.Ping(sessionId, ts, Json.long(text, "rtt")?.toInt()))
            }
            "bye" -> toServer(Packet.Bye(sessionId))
        }
    }

    private fun onAudio(data: ByteArray) {
        if (data.size != PhoneInputProtocol.FRAME_SAMPLES * 2) return
        val samples = ShortArray(PhoneInputProtocol.FRAME_SAMPLES) { i ->
            ((data[2 * i].toInt() and 0xFF) or (data[2 * i + 1].toInt() shl 8)).toShort()
        }
        toServer(Packet.Audio(sessionId, seq.getAndIncrement(), samples))
    }

    private fun toServer(packet: Packet) {
        synchronized(toServer) {
            toServer.write(StreamFraming.frame(PacketCodec.encode(packet)))
            // Wakes the server's reader now: without a flush, PipedInputStream only checks once a second,
            // and the audio would arrive in 1 s bursts.
            toServer.flush()
        }
    }

    private fun reply(packet: Packet) {
        val json = when (packet) {
            is Packet.HelloAck -> """{"t":"ack","ok":${packet.accepted}}"""
            is Packet.State -> """{"t":"state","active":${packet.active}}"""
            is Packet.Pong -> """{"t":"pong","ts":${packet.timestampMs},"buf":${packet.bufferMs ?: -1},"loss":${packet.lossPermille ?: -1}}"""
            is Packet.Bye -> """{"t":"bye"}"""
            else -> return
        }
        runCatching { ws.text(json) }
    }
}

/** Just enough JSON reading for the page's flat messages ({"t":"hello","name":"…"}). */
internal object Json {
    fun string(json: String, key: String): String? {
        val m = Regex("\"" + Regex.escape(key) + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").find(json) ?: return null
        return m.groupValues[1].replace(Regex("\\\\(u[0-9a-fA-F]{4}|.)")) { r ->
            val e = r.groupValues[1]
            when {
                e.startsWith("u") && e.length == 5 -> e.substring(1).toInt(16).toChar().toString()
                e == "n" -> "\n"
                e == "t" -> "\t"
                else -> e
            }
        }
    }

    fun long(json: String, key: String): Long? =
        Regex("\"" + Regex.escape(key) + "\"\\s*:\\s*(-?\\d+)").find(json)?.groupValues?.get(1)?.toLongOrNull()
}
