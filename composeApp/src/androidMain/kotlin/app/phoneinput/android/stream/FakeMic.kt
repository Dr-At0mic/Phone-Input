package app.phoneinput.android.stream

import android.content.Context
import android.util.Log
import app.phoneinput.BuildConfig
import java.io.File

/**
 * Debug builds only: replaces what the microphone hears with a test recording, so features that
 * react to sound (the "you're muted" reminder, room measurement) can be checked on an emulator.
 *
 * Push raw 48 kHz mono 16-bit little-endian PCM to the app's external files folder:
 * `adb push test.raw /sdcard/Android/data/<package>/files/fake_mic.raw`. It plays once from the
 * start each time the file changes, then the mic is silent until the file changes again; deleting
 * the file brings back the real microphone. The pace still comes from the real AudioRecord.
 */
object FakeMic {
    private var file: File? = null
    private var stamp = 0L
    private var lastCheckMs = 0L
    private var pcm: ShortArray? = null
    private var pos = 0

    /** Overwrites [frame] (first [n] samples) with the test recording, if there is one. */
    fun overwrite(context: Context, frame: ShortArray, n: Int, nowMs: Long) {
        if (!BuildConfig.DEBUG) return
        if (nowMs - lastCheckMs >= 500) {
            lastCheckMs = nowMs
            val f = file ?: File(context.getExternalFilesDir(null), "fake_mic.raw").also { file = it }
            val s = if (f.exists()) f.lastModified() xor f.length() else 0L
            if (s != stamp) {
                stamp = s
                pcm = if (s == 0L) null else runCatching { load(f) }.getOrNull()
                pos = 0
                Log.i("PhoneInput", if (pcm == null) "Fake mic off" else "Fake mic: ${f.name}, ${pcm!!.size / 48} ms")
            }
        }
        val data = pcm ?: return
        for (i in 0 until n) frame[i] = if (pos < data.size) data[pos++] else 0
    }

    private fun load(f: File): ShortArray {
        val b = f.readBytes()
        return ShortArray(b.size / 2) { ((b[2 * it + 1].toInt() shl 8) or (b[2 * it].toInt() and 0xFF)).toShort() }
    }
}
