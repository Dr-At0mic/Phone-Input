package app.phoneinput.android.stream

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.os.Process
import android.os.SystemClock
import app.phoneinput.android.AppSettings
import app.phoneinput.audio.AudioLevels
import app.phoneinput.audio.SpectralNoiseSuppressor
import app.phoneinput.protocol.PhoneInputProtocol
import kotlin.concurrent.thread

/**
 * Hears the room for "Measure my room": one level (dBFS) per 10 ms frame, measured the same way
 * the stream does it (the chosen mic, after noise suppression), so the threshold fits.
 *
 * While a session holds the microphone the levels come from it (muted or not); otherwise this
 * opens the microphone itself. [onLevel] runs on a background thread.
 */
class RoomMeter(private val context: Context, private val onLevel: (Float) -> Unit) {
    @Volatile private var running = false
    private var worker: Thread? = null

    fun start() {
        running = true
        worker = thread(name = "pm-room-meter", isDaemon = true) {
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            run()
        }
    }

    fun stop() {
        running = false
        StreamController.levelTap = null
        worker?.join(500)
        worker = null
    }

    @SuppressLint("MissingPermission") // The settings screen asks for RECORD_AUDIO first.
    private fun run() {
        val settings = AppSettings.get(context)
        val frame = ShortArray(PhoneInputProtocol.FRAME_SAMPLES)
        val suppressor = SpectralNoiseSuppressor(PhoneInputProtocol.FRAME_SAMPLES)
        var record: AudioRecord? = null
        try {
            while (running) {
                if (StreamController.micCapturing) {
                    // The session's engine has the mic: let it report levels.
                    record?.let { runCatching { it.stop() }; it.release() }
                    record = null
                    StreamController.levelTap = { if (running) onLevel(it) }
                    Thread.sleep(50)
                    continue
                }
                StreamController.levelTap = null
                val r = record ?: open(settings) ?: return
                record = r
                val n = r.read(frame, 0, frame.size, AudioRecord.READ_BLOCKING)
                if (n <= 0) continue
                FakeMic.overwrite(context, frame, n, SystemClock.elapsedRealtime())
                if (n == frame.size) suppressor.process(frame, settings.noiseSuppression.value)
                onLevel(AudioLevels.rmsDbfs(frame, n))
            }
        } finally {
            StreamController.levelTap = null
            record?.let { runCatching { it.stop() }; it.release() }
        }
    }

    @SuppressLint("MissingPermission")
    private fun open(settings: AppSettings): AudioRecord? {
        val minBytes = AudioRecord.getMinBufferSize(PhoneInputProtocol.SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val r = runCatching {
            AudioRecord(
                settings.micSource.value.androidSource,
                PhoneInputProtocol.SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBytes, PhoneInputProtocol.FRAME_SAMPLES * 2 * 20),
            )
        }.getOrNull() ?: return null
        if (r.state != AudioRecord.STATE_INITIALIZED) {
            r.release()
            return null
        }
        r.startRecording()
        return r
    }
}
