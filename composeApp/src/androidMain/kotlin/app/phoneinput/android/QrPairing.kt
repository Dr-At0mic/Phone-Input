package app.phoneinput.android

import android.os.SystemClock
import android.util.Log
import app.phoneinput.protocol.Packet
import app.phoneinput.protocol.PacketCodec
import app.phoneinput.protocol.PairingInfo
import app.phoneinput.protocol.PhoneInputProtocol
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import kotlin.random.Random

/**
 * QR pairing: the desktop shows a `phoneinput://connect?…` code; scanning it connects at once.
 * Scanning itself is per build: [rememberQrScanner] (Google's code scanner, or zxing on F-Droid).
 */
object QrPairing {
    private const val TAG = "PhoneInput"

    /**
     * Picks the address from the code that this phone can actually reach: probes each with a
     * Discover packet and takes the first Announce. Falls back to the first address.
     */
    suspend fun resolve(info: PairingInfo): Host = withContext(Dispatchers.IO) {
        val fallback = Host(info.name, info.addresses.first(), info.port, info.os)
        try {
            DatagramSocket().use { sock ->
                sock.soTimeout = 250
                val nonce = Random.nextInt()
                val probe = PacketCodec.encode(Packet.Discover(nonce))
                val buf = ByteArray(PhoneInputProtocol.MAX_PACKET_BYTES)
                val deadline = SystemClock.elapsedRealtime() + 1_500
                var lastProbe = 0L
                while (SystemClock.elapsedRealtime() < deadline) {
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastProbe >= 500) {
                        lastProbe = now
                        info.addresses.forEach { a ->
                            runCatching {
                                sock.send(DatagramPacket(probe, probe.size, InetAddress.getByName(a), PhoneInputProtocol.DISCOVERY_PORT))
                            }
                        }
                    }
                    val dp = DatagramPacket(buf, buf.size)
                    try {
                        sock.receive(dp)
                    } catch (_: SocketTimeoutException) {
                        continue
                    }
                    val reply = PacketCodec.decode(buf, dp.length)
                    val from = dp.address?.hostAddress
                    if (reply is Packet.Announce && reply.nonce == nonce && from != null) {
                        Log.i(TAG, "QR: ${info.name} answered at $from")
                        return@withContext Host(info.name, from, reply.audioPort, reply.os)
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "QR probe failed", e)
        }
        Log.i(TAG, "QR: no answer, trying ${fallback.address}")
        fallback
    }
}
