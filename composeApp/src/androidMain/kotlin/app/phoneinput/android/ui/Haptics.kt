package app.phoneinput.android.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import app.phoneinput.android.stream.LinkState
import app.phoneinput.android.stream.StreamUiState
import app.phoneinput.ui.components.LocalPmHaptics
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.abs
import kotlin.math.pow
import kotlin.random.Random

/** The vibrations PhoneInput uses. */
enum class Feel {
    /** One scroll step, like a mouse-wheel notch. Very light. */
    Scroll,

    /** One notch of the scroll wheel: short and crisp. */
    Notch,

    /** A click or a key. */
    Tick,

    /** Mute: firm. */
    Firm,

    /** Unmute, drag lock off: light. */
    Light,

    /** Drag starts or drag lock turns on: two quick ticks. */
    Double,

    /** Connected. */
    Confirm,

    /** Connection lost. */
    Reject,

    /** A slider reached its end. */
    Edge,

    /** Switch on / a new choice. */
    ToggleOn,

    /** Switch off. */
    ToggleOff,

    /** "You're muted" reminder: two firm pulses, easy to tell from a tap. */
    Nudge,
}

/**
 * Plays [Feel]s on the vibration motor directly. View haptics (performHapticFeedback) are skipped
 * by some phones for light effects, or when the system "touch feedback" is off, so scroll ticks
 * were not felt; a short one-shot works everywhere. Amplitudes apply where the motor supports them.
 */
object Buzzer {
    private var vibrator: Vibrator? = null
    private var amplitude = false

    fun init(context: Context) {
        if (vibrator != null) return
        val v = if (Build.VERSION.SDK_INT >= 31) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        if (v?.hasVibrator() == true) {
            vibrator = v
            amplitude = v.hasAmplitudeControl()
        }
    }

    private fun once(ms: Long, amp: Int) {
        val v = vibrator ?: return
        v.vibrate(VibrationEffect.createOneShot(ms, if (amplitude) amp else VibrationEffect.DEFAULT_AMPLITUDE))
    }

    private fun wave(timings: LongArray, amps: IntArray) {
        val v = vibrator ?: return
        val a = if (amplitude) amps else IntArray(amps.size) { if (amps[it] == 0) 0 else VibrationEffect.DEFAULT_AMPLITUDE }
        v.vibrate(VibrationEffect.createWaveform(timings, a, -1))
    }

    private var rumbleLevel = 0
    private var rumbleAtMs = 0L

    /** A game's vibration, 0..255 per motor. It ends by itself unless repeated; 0 stops it. */
    @Synchronized
    fun rumble(strong: Int, weak: Int) {
        val v = vibrator ?: return
        // The small motor feels lighter than the big one.
        val level = maxOf(strong, weak * 6 / 10).coerceIn(0, 255)
        val now = SystemClock.uptimeMillis()
        // Motors without strength control would buzz fully for the faintest effect.
        val on = level > if (amplitude) 0 else 60
        if (!on) {
            if (rumbleLevel != 0) v.cancel()
            rumbleLevel = 0
            return
        }
        if (level == rumbleLevel && now - rumbleAtMs < RUMBLE_MS / 2) return
        rumbleLevel = level
        rumbleAtMs = now
        val effect = VibrationEffect.createOneShot(RUMBLE_MS, if (amplitude) level else VibrationEffect.DEFAULT_AMPLITUDE)
        // Part of the game, so it doesn't depend on the phone's touch feedback setting.
        if (Build.VERSION.SDK_INT >= 33) {
            v.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_MEDIA))
        } else {
            @Suppress("DEPRECATION")
            v.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).build())
        }
    }

    /** A controller button; skipped while the game vibrates, as it would cut that off. */
    @Synchronized
    fun padTick() {
        if (rumbleLevel == 0 || SystemClock.uptimeMillis() - rumbleAtMs > RUMBLE_MS) once(9, 90)
    }

    private const val RUMBLE_MS = 700L

    private var lastNotchMs = 0L
    private var clickPrimitive: Boolean? = null

    /**
     * A notch: the motor's own sharp "click" primitive where it has one (Android 11+, most
     * recent phones), else a 9 ms pulse. Notches closer than 18 ms apart (a fast spin) are
     * skipped, as the motor can't stop in time and they would blur into a buzz.
     */
    private fun notch() {
        val v = vibrator ?: return
        val now = SystemClock.uptimeMillis()
        if (now - lastNotchMs < 18) return
        lastNotchMs = now
        if (Build.VERSION.SDK_INT >= 30) {
            val ok = clickPrimitive ?: v.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_CLICK).also { clickPrimitive = it }
            if (ok) {
                v.vibrate(VibrationEffect.startComposition().addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.85f).compose())
                return
            }
        }
        once(9, 170)
    }

    fun play(feel: Feel) {
        when (feel) {
            Feel.Notch -> notch()
            Feel.Scroll -> once(10, 70)
            Feel.Tick -> once(14, 130)
            Feel.Light -> once(12, 90)
            Feel.Firm -> once(32, 230)
            Feel.Double -> wave(longArrayOf(0, 14, 70, 14), intArrayOf(0, 150, 0, 150))
            Feel.Confirm -> wave(longArrayOf(0, 18, 70, 30), intArrayOf(0, 110, 0, 210))
            Feel.Reject -> wave(longArrayOf(0, 40, 70, 40, 70, 40), intArrayOf(0, 200, 0, 200, 0, 200))
            Feel.Edge -> once(18, 180)
            Feel.ToggleOn -> once(16, 150)
            Feel.ToggleOff -> once(12, 100)
            Feel.Nudge -> wave(longArrayOf(0, 60, 110, 60), intArrayOf(0, 230, 0, 230))
        }
    }
}

/** [view] is kept so call sites read naturally; vibration goes through [Buzzer]. */
@Suppress("UnusedReceiverParameter")
fun View.feel(feel: Feel, enabled: Boolean = true) {
    if (enabled) Buzzer.play(feel)
}

/** Shared Compose controls (switches, segmented tabs) ask for [HapticFeedbackType]s; map them to [Feel]s. */
val pmHapticSink: (HapticFeedbackType) -> Unit = { type ->
    Buzzer.play(
        when (type) {
            HapticFeedbackType.ToggleOn -> Feel.ToggleOn
            HapticFeedbackType.ToggleOff -> Feel.ToggleOff
            else -> Feel.Tick
        },
    )
}

/**
 * The scroll wheel's sounds, synthesised once and played from static AudioTracks so they start at
 * once. A notch is a crisp CNC ratchet tick: a sine that sweeps down from ~1.5–1.85 kHz to 280 Hz
 * in 16 ms, decaying to silence in 18 ms, high-passed so it stays light. Three variants of
 * different strength are picked at random, so a spin doesn't sound looped. Pressing the wheel
 * (middle click) is a duller thump: a triangle sweeping 220 → 75 Hz over 32 ms.
 */
object WheelSound {
    private const val RATE = 48_000
    private val intensities = floatArrayOf(0.35f, 0.6f, 0.85f)
    private val ticks = arrayOfNulls<AudioTrack>(intensities.size)
    private var thump: AudioTrack? = null
    private var lastMs = 0L
    private var lastPick = -1

    /** Exponential sweep from [f0] to [f1] over [sweepS], with an exponential fade to -60 dB over [fadeS]. */
    private fun synth(ms: Int, f0: Float, f1: Float, sweepS: Float, fadeS: Float, vol: Float, triangle: Boolean, highPass: Float): ShortArray {
        val n = RATE * ms / 1000
        val out = ShortArray(n)
        var phase = 0.0
        var prevIn = 0f
        var prevOut = 0f
        val rc = 1f / (2f * PI.toFloat() * highPass)
        val dt = 1f / RATE
        val k = rc / (rc + dt)
        for (i in 0 until n) {
            val t = i * dt
            val f = if (t < sweepS) f0 * (f1 / f0).toDouble().pow((t / sweepS).toDouble()).toFloat() else f1
            phase += 2.0 * PI * f / RATE
            val p = (phase / (2.0 * PI)) % 1.0
            val s = if (triangle) (4.0 * abs(p - 0.5) - 1.0).toFloat() else sin(phase).toFloat()
            val g = vol * 0.001f.toDouble().pow((t / fadeS).toDouble().coerceAtMost(1.0)).toFloat()
            val x = s * g
            // One-pole high-pass, as in the Web Audio original.
            val y = if (highPass > 0f) k * (prevOut + x - prevIn) else x
            prevIn = x
            prevOut = y
            out[i] = (y * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun track(pcm: ShortArray): AudioTrack? = runCatching {
        AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build(),
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(pcm.size * 2)
            .build()
            .also { it.write(pcm, 0, pcm.size) }
    }.getOrNull()

    private fun buildTick(i: Int): AudioTrack? {
        val x = intensities[i]
        val vol = (0.04f + x * 0.08f) * 3.2f
        return track(synth(20, 1400f + x * 500f, 280f, 0.016f, 0.018f, vol, triangle = false, highPass = 600f))
    }

    private fun play(t: AudioTrack) = runCatching {
        if (t.playState == AudioTrack.PLAYSTATE_PLAYING) t.stop()
        t.reloadStaticData()
        t.play()
    }

    /** One notch. */
    fun click() {
        val now = SystemClock.uptimeMillis()
        if (now - lastMs < 22) return
        lastMs = now
        var pick = Random.nextInt(intensities.size)
        if (pick == lastPick) pick = (pick + 1) % intensities.size
        lastPick = pick
        val t = ticks[pick] ?: buildTick(pick)?.also { ticks[pick] = it } ?: return
        play(t)
    }

    /** The wheel pressed in (middle click). */
    fun press() {
        val t = thump ?: track(synth(45, 220f, 75f, 0.032f, 0.040f, 0.18f * 2.4f, triangle = true, highPass = 0f))?.also { thump = it } ?: return
        play(t)
    }
}
/** Wraps a slider's onValueChange so it bumps once when the thumb reaches either end. */
@Composable
fun withEdgeFeel(value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit): (Float) -> Unit {
    val on = LocalPmHaptics.current != null
    fun atEnd(v: Float) = v <= range.start || v >= range.endInclusive
    return { v ->
        if (on && atEnd(v) && !atEnd(value)) Buzzer.play(Feel.Edge)
        onChange(v)
    }
}

/** Finger travel (dp) per scroll tick: about one mouse-wheel notch. */
const val SCROLL_TICK_DP = 18f

/**
 * Vibrates when the session state changes: mute / unmute (from any screen or the notification),
 * connected, and connection lost.
 */
@Composable
fun StreamFeel(stream: StreamUiState, enabled: Boolean) {
    var lastMuted by remember { mutableStateOf<Boolean?>(null) }
    var lastLink by remember { mutableStateOf<LinkState?>(null) }
    LaunchedEffect(stream.muted) {
        val before = lastMuted
        lastMuted = stream.muted
        if (enabled && before != null && before != stream.muted && stream.link == LinkState.Live) {
            Buzzer.play(if (stream.muted) Feel.Firm else Feel.Light)
        }
    }
    LaunchedEffect(stream.link) {
        val before = lastLink
        lastLink = stream.link
        if (!enabled || before == null || before == stream.link) return@LaunchedEffect
        when {
            stream.link == LinkState.Live && before != LinkState.Standby -> Buzzer.play(Feel.Confirm)
            before == LinkState.Live && stream.link == LinkState.Reconnecting -> Buzzer.play(Feel.Reject)
        }
    }
}
