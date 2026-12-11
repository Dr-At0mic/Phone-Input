package app.phoneinput.desktop.audio

import app.phoneinput.desktop.Log
import app.phoneinput.protocol.PhoneInputProtocol
import io.github.jaredmdobson.concentus.OpusDecoder
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine
import kotlin.concurrent.thread

/**
 * The phone's own sound (videos, music, games on the phone) played on this computer's speakers.
 * Opus frames arrive about every [PhoneInputProtocol.FRAME_MS]; a short device buffer absorbs
 * Wi-Fi jitter. The line closes after a quiet spell.
 */
class PhoneSoundPlayer : AutoCloseable {
    private val lock = Object()
    private var line: SourceDataLine? = null
    private var decoder: OpusDecoder? = null
    private var lastSeq = -1
    @Volatile private var lastPacketMs = 0L
    @Volatile private var closed = false
    private val pcm = ShortArray(PhoneInputProtocol.FRAME_SAMPLES * 2 * CHANNELS)
    private val bytes = ByteArray(pcm.size * 2)

    init {
        thread(name = "pm-phone-sound-idle", isDaemon = true) {
            while (!closed) {
                Thread.sleep(1_000)
                if (System.currentTimeMillis() - lastPacketMs > IDLE_MS) synchronized(lock) { closeLine() }
            }
        }
    }

    /** Whether the phone's sound played in the last moment (for the main window). */
    val playing: Boolean get() = System.currentTimeMillis() - lastPacketMs < 1_000

    fun onPacket(seq: Int, data: ByteArray) {
        if (closed) return
        lastPacketMs = System.currentTimeMillis()
        synchronized(lock) {
            val l = line ?: openLine() ?: return
            val d = decoder ?: OpusDecoder(PhoneInputProtocol.SAMPLE_RATE, CHANNELS).also { decoder = it }
            // A lost frame: let Opus conceal it once instead of a click.
            if (lastSeq >= 0 && seq == lastSeq + 2) play(l, d, null)
            if (lastSeq >= 0 && seq <= lastSeq && lastSeq - seq < 1000) return // late duplicate
            lastSeq = seq
            play(l, d, data)
        }
    }

    private fun play(l: SourceDataLine, d: OpusDecoder, data: ByteArray?) {
        val n = try {
            if (data == null) {
                d.decode(null, 0, 0, pcm, 0, PhoneInputProtocol.FRAME_SAMPLES, false)
            } else {
                d.decode(data, 0, data.size, pcm, 0, PhoneInputProtocol.FRAME_SAMPLES, false)
            }
        } catch (_: Exception) {
            return
        }
        val count = n * CHANNELS
        for (i in 0 until count) {
            bytes[2 * i] = pcm[i].toInt().toByte()
            bytes[2 * i + 1] = (pcm[i].toInt() shr 8).toByte()
        }
        // Don't let delay grow: drop when the device buffer is nearly full.
        if (l.available() >= count * 2) l.write(bytes, 0, count * 2)
    }

    private fun openLine(): SourceDataLine? = try {
        val format = AudioFormat(PhoneInputProtocol.SAMPLE_RATE.toFloat(), 16, CHANNELS, true, false)
        AudioSystem.getSourceDataLine(format).also {
            it.open(format, PhoneInputProtocol.SAMPLE_RATE * CHANNELS * 2 * BUFFER_MS / 1000)
            it.start()
            line = it
            lastSeq = -1
            Log.i("Playing the phone's sound on ${AudioSystem.getMixerInfo().firstOrNull()?.name ?: "the default output"}")
        }
    } catch (e: Exception) {
        Log.w("Couldn't play the phone's sound: ${e.message}")
        null
    }

    private fun closeLine() {
        line?.let {
            runCatching { it.stop(); it.close() }
            Log.i("Phone sound stopped")
        }
        line = null
        decoder = null
    }

    override fun close() {
        closed = true
        synchronized(lock) { closeLine() }
    }

    private companion object {
        const val CHANNELS = PhoneInputProtocol.SPEAKER_CHANNELS
        const val BUFFER_MS = 120
        const val IDLE_MS = 3_000L
    }
}
