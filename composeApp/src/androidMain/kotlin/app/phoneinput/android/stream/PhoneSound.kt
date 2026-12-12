package app.phoneinput.android.stream

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.os.Build
import android.os.Process
import android.util.Log
import androidx.annotation.RequiresApi
import app.phoneinput.protocol.Packet
import app.phoneinput.protocol.PhoneInputProtocol
import io.github.jaredmdobson.concentus.OpusApplication
import io.github.jaredmdobson.concentus.OpusEncoder
import kotlin.concurrent.thread

/**
 * The phone's own sound (videos, music, games) to the computer's speakers: Android's playback
 * capture (Android 10+, from the screen recording consent) → Opus → [Packet.PhoneAudio].
 * Apps that opt out of capture (some video and call apps) stay silent; the phone keeps playing
 * its sound too.
 */
@RequiresApi(29)
class PhoneSound(private val projection: MediaProjection, private val onEnded: () -> Unit = {}) : AutoCloseable {
    @Volatile private var running = true
    private var record: AudioRecord? = null

    @SuppressLint("MissingPermission") // RECORD_AUDIO is granted before any session starts
    fun start() {
        val config = AudioPlaybackCaptureConfiguration.Builder(projection)
            .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
            .addMatchingUsage(AudioAttributes.USAGE_GAME)
            .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
            .build()
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(PhoneInputProtocol.SAMPLE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
            .build()
        val min = AudioRecord.getMinBufferSize(PhoneInputProtocol.SAMPLE_RATE, AudioFormat.CHANNEL_IN_STEREO, AudioFormat.ENCODING_PCM_16BIT)
        val r = AudioRecord.Builder()
            .setAudioFormat(format)
            .setBufferSizeInBytes(maxOf(min, FRAME * 2 * 2 * 8))
            .setAudioPlaybackCaptureConfig(config)
            .build()
        record = r
        r.startRecording()
        Log.i(TAG, "Phone sound: capturing for the computer")
        StreamController.update { it.copy(phoneSoundOn = true) }
        thread(name = "pm-phone-sound", isDaemon = true) {
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            val encoder = OpusEncoder(PhoneInputProtocol.SAMPLE_RATE, CHANNELS, OpusApplication.OPUS_APPLICATION_RESTRICTED_LOWDELAY).apply {
                bitrate = PhoneInputProtocol.SPEAKER_BITRATE
            }
            val pcm = ShortArray(FRAME * CHANNELS)
            val out = ByteArray(1_500)
            try {
                while (running) {
                    var got = 0
                    while (got < pcm.size && running) {
                        val n = r.read(pcm, got, pcm.size - got)
                        if (n <= 0) break
                        got += n
                    }
                    if (got < pcm.size) break
                    val n = encoder.encode(pcm, 0, FRAME, out, 0, out.size)
                    val data = out.copyOf(n)
                    val s = nextSeq++
                    ScreenChannel.sendNow { id -> Packet.PhoneAudio(id, s, data) }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Phone sound stopped", e)
            } finally {
                // Closed by us: whoever closed it sets the state (a new capture may already be running).
                if (running) {
                    running = false
                    onEnded()
                }
            }
        }
    }

    override fun close() {
        running = false
        record?.let {
            runCatching { it.stop() }
            runCatching { it.release() }
        }
        record = null
        StreamController.update { it.copy(phoneSoundOn = false) }
    }

    private companion object {
        /** Goes on across restarts, so the computer doesn't take a new capture's first packets for late ones. */
        @Volatile var nextSeq = 0

        const val TAG = "PhoneInput"
        const val CHANNELS = PhoneInputProtocol.SPEAKER_CHANNELS
        const val FRAME = PhoneInputProtocol.FRAME_SAMPLES
    }
}

/** Whether this Android can send its own sound (playback capture needs Android 10). */
val phoneSoundSupported: Boolean get() = Build.VERSION.SDK_INT >= 29
