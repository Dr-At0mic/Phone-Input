package app.phoneinput.android

import android.content.Context
import android.content.SharedPreferences
import android.media.MediaRecorder
import app.phoneinput.R
import app.phoneinput.audio.NoiseSuppression
import app.phoneinput.audio.SpeechThreshold
import app.phoneinput.protocol.HostOs
import app.phoneinput.protocol.PhoneInputProtocol
import app.phoneinput.protocol.ReconnectPolicy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

enum class MicSource(val key: String, val label: String, val description: String, val androidSource: Int) {
    Default("mic", "Default mic", "The phone's main microphone", MediaRecorder.AudioSource.MIC),
    Voice("voice", "Voice", "Tuned for calls, with the phone's own processing", MediaRecorder.AudioSource.VOICE_COMMUNICATION),
    Camcorder("camcorder", "Camcorder mic", "Pointed the same way as the main camera", MediaRecorder.AudioSource.CAMCORDER),
    Unprocessed("raw", "Unprocessed", "Raw signal, no phone processing", MediaRecorder.AudioSource.UNPROCESSED);

    /** The name for messages, in the phone's language. */
    fun displayName(context: Context): String = context.getString(when (this) {
        Default -> R.string.mic_source_default
        Voice -> R.string.mic_source_voice
        Camcorder -> R.string.mic_source_camcorder
        Unprocessed -> R.string.mic_source_raw
    })

    companion object {
        fun of(key: String?): MicSource = entries.firstOrNull { it.key == key } ?: Default
    }
}

/** How the phone reaches a computer. */
enum class Transport(val label: String) {
    WiFi("Wi-Fi"),

    /** TCP to 127.0.0.1 through `adb reverse` over the cable. */
    Usb("USB"),

    /** RFCOMM to a paired computer; [Host.address] is its Bluetooth MAC address. */
    Bluetooth("Bluetooth"),
}

/** A computer the phone can stream to. [customName] is true once the user renamed it. */
data class Host(
    val name: String,
    val address: String,
    val port: Int,
    val os: HostOs,
    val customName: Boolean = false,
    val transport: Transport = Transport.WiFi,
) {
    val usb: Boolean get() = transport == Transport.Usb

    /** The name to show. [name] stays the saved key, so the USB host's "USB cable" is only translated on screen. */
    fun displayName(context: Context): String = if (usb) context.getString(R.string.usb_cable) else name

    val key: String get() = when (transport) {
        Transport.WiFi -> "$address:$port"
        Transport.Usb -> "usb"
        Transport.Bluetooth -> "bt:$address"
    }

    companion object {
        val Usb = Host("USB cable", "127.0.0.1", PhoneInputProtocol.USB_PORT, HostOs.Unknown, transport = Transport.Usb)

        fun bluetooth(name: String, address: String) = Host(name, address, 0, HostOs.Unknown, transport = Transport.Bluetooth)
    }
}

/** User preferences, persisted in SharedPreferences and observable as StateFlows. */
class AppSettings private constructor(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("phoneinput", Context.MODE_PRIVATE)

    inner class BoolPref(private val key: String, default: Boolean) {
        private val flow = MutableStateFlow(prefs.getBoolean(key, default))
        val state: StateFlow<Boolean> = flow.asStateFlow()
        val value: Boolean get() = flow.value

        fun set(v: Boolean) {
            flow.value = v
            prefs.edit().putBoolean(key, v).apply()
        }
    }

    inner class FloatPref(private val key: String, default: Float, val range: ClosedFloatingPointRange<Float>) {
        private val flow = MutableStateFlow(prefs.getFloat(key, default).coerceIn(range))
        val state: StateFlow<Float> = flow.asStateFlow()
        val value: Float get() = flow.value

        fun set(v: Float) {
            flow.value = v.coerceIn(range)
            prefs.edit().putFloat(key, flow.value).apply()
        }
    }

    private val _micSource = MutableStateFlow(MicSource.of(prefs.getString(KEY_MIC, null)))
    val micSource: StateFlow<MicSource> = _micSource.asStateFlow()

    private val _noiseSuppression = MutableStateFlow(NoiseSuppression.of(prefs.getString(KEY_NS, null)))
    val noiseSuppression: StateFlow<NoiseSuppression> = _noiseSuppression.asStateFlow()

    val echoCancellation = BoolPref("echoCancellation", false)
    val autoGain = BoolPref("autoGain", false)
    val autoReconnect = BoolPref("autoReconnect", true)

    /** Minutes to keep reconnecting before the session ends; 0 = no limit (see ReconnectPolicy). */
    val reconnectLimitMinutes = FloatPref("reconnectLimitMinutes", ReconnectPolicy.DEFAULT_LIMIT_MINUTES.toFloat(), 0f..1440f)

    /** How the mic is sent: Opus at two bitrates, or raw PCM. Replaces the old on/off "compression" setting. */
    private val _audioQuality = MutableStateFlow(
        prefs.getString(KEY_QUALITY, null)?.let(AudioQuality::of)
            ?: if (prefs.getBoolean("compression", true)) AudioQuality.Standard else AudioQuality.Uncompressed,
    )
    val audioQuality: StateFlow<AudioQuality> = _audioQuality.asStateFlow()

    fun setAudioQuality(quality: AudioQuality) {
        _audioQuality.value = quality
        prefs.edit().putString(KEY_QUALITY, quality.key).apply()
    }
    val keepScreenOn = BoolPref("keepScreenOn", false)

    /** Mic and speaker as they were when the last session ended ("Restore what was on"). */
    val micOn = BoolPref("micOn", true)
    val speakerOn = BoolPref("speakerOn", false)
    val restoreState = BoolPref("restoreState", true)

    /** The user closed the "run in the background" tip on the Mic screen. */
    val batteryTipDismissed = BoolPref("batteryTipDismissed", false)

    /** Touchpad: pointer gain (× per dp, before acceleration) and scroll gain. */
    val pointerSpeed = FloatPref("pointerSpeed", 1.4f, 0.4f..3f)
    val scrollSpeed = FloatPref("scrollSpeed", 1f, 0.3f..3f)

    /** Content follows the fingers, like scrolling on the phone itself. */
    val naturalScroll = BoolPref("naturalScroll", true)
    val tapToClick = BoolPref("tapToClick", true)
    val clickHaptics = BoolPref("clickHaptics", true)

    /** A soft click for each notch of the scroll wheel. */
    val wheelSound = BoolPref("wheelSound", true)
    val airSensitivity = FloatPref("airSensitivity", 6f, 1f..10f)

    /** Game controller: keys and mouse in place of a controller; the game's vibration; a tick per button. */
    val padKeyboardMode = BoolPref("padKeyboardMode", false)
    /** The user has read what virtual controllers mean for online games. */
    val padSafetyRead = BoolPref("padSafetyRead", false)
    val padRumble = BoolPref("padRumble", true)
    val padButtonFeel = BoolPref("padButtonFeel", true)

    /** Keyboard: true sends each key as typed; false sends the line on Enter. */
    val liveTyping = BoolPref("liveTyping", true)
    val keyHaptics = BoolPref("keyHaptics", true)

    /** Vibrate for mute, switches, mode changes, slider ends and connect / disconnect. */
    val uiHaptics = BoolPref("uiHaptics", true)

    /** While muted, remind the user when the mic hears them talking. Off until they turn it on. */
    val mutedTalkAlert = BoolPref("mutedTalkAlert", false)

    /** Level (dBFS, after noise suppression) that counts as talking; set by measuring the room. */
    val speechThresholdDb = FloatPref("speechThresholdDb", SpeechThreshold.DEFAULT_DB, SpeechThreshold.MIN_DB..SpeechThreshold.MAX_DB)

    /** Screen sharing: use Basic mode even when USB / Wireless debugging is on. */
    val preferBasicScreen = BoolPref("preferBasicScreen", false)

    /** The gestures card of the computer's screen was shown once. */
    val pcGuideSeen = BoolPref("pcGuideSeen", false)

    /** Computers (by name) allowed to show this phone's screen without asking each time. */
    fun screenTrusted(computer: String): Boolean = computer in (prefs.getStringSet(KEY_SCREEN_TRUSTED, null) ?: emptySet())

    fun setScreenTrusted(computer: String, trusted: Boolean) {
        val set = (prefs.getStringSet(KEY_SCREEN_TRUSTED, null) ?: emptySet()).toMutableSet()
        if (trusted) set += computer else set -= computer
        prefs.edit().putStringSet(KEY_SCREEN_TRUSTED, set).apply()
    }

    /** Unmute on its own [autoUnmuteSeconds] after the user mutes. Off until they turn it on. */
    val autoUnmute = BoolPref("autoUnmute", false)
    val autoUnmuteSeconds = FloatPref("autoUnmuteSeconds", 30f, 5f..3600f)

    /** Mute on its own once the room has been quiet (below [speechThresholdDb]) for [autoMuteSeconds]. Off until turned on. */
    val autoMute = BoolPref("autoMute", false)
    val autoMuteSeconds = FloatPref("autoMuteSeconds", 30f, 5f..3600f)

    /** Identifies this install to computers that remember "allowed to control" (not tied to the device). */
    val clientId: String = prefs.getString("clientId", null) ?: java.util.UUID.randomUUID().toString().also {
        prefs.edit().putString("clientId", it).apply()
    }

    /** The first-run welcome was seen. People updating from an older version already know the app. */
    val onboarded = BoolPref("onboarded", prefs.contains(KEY_HOSTS) || prefs.contains("lastHostAddress"))

    /** Check for new releases when the app opens and download them on Wi-Fi. */
    val autoUpdate = BoolPref("autoUpdate", true)

    private val _savedHosts = MutableStateFlow(readSavedHosts())

    /** Computers the user connected to before, most recently used first. Editable and removable. */
    val savedHosts: StateFlow<List<Host>> = _savedHosts.asStateFlow()

    fun setMicSource(source: MicSource) {
        _micSource.value = source
        prefs.edit().putString(KEY_MIC, source.key).apply()
    }

    fun setNoiseSuppression(level: NoiseSuppression) {
        _noiseSuppression.value = level
        prefs.edit().putString(KEY_NS, level.key).apply()
    }

    /** Saves (or moves to the top) a host after connecting. A name the user gave it is kept. */
    fun rememberHost(host: Host) {
        // USB is always offered and Bluetooth lists the phone's paired computers; nothing to save.
        if (host.transport != Transport.WiFi) return
        val existing = _savedHosts.value.firstOrNull { it.key == host.key }
        val saved = if (existing != null && existing.customName) host.copy(name = existing.name, customName = true) else host
        writeSavedHosts(listOf(saved) + _savedHosts.value.filter { it.key != host.key })
    }

    /** Replaces [old] with [updated] (rename and/or new address), keeping its position. */
    fun updateHost(old: Host, updated: Host) {
        val list = _savedHosts.value.filter { it.key == old.key || it.key != updated.key }
        writeSavedHosts(list.map { if (it.key == old.key) updated else it })
    }

    fun removeHost(host: Host) = writeSavedHosts(_savedHosts.value.filter { it.key != host.key })

    private fun writeSavedHosts(list: List<Host>) {
        val trimmed = list.take(MAX_SAVED)
        _savedHosts.value = trimmed
        val json = JSONArray()
        trimmed.forEach {
            json.put(
                JSONObject()
                    .put("name", it.name)
                    .put("custom", it.customName)
                    .put("address", it.address)
                    .put("port", it.port)
                    .put("os", it.os.code),
            )
        }
        prefs.edit().putString(KEY_HOSTS, json.toString()).apply()
    }

    private fun readSavedHosts(): List<Host> {
        val raw = prefs.getString(KEY_HOSTS, null)
        if (raw != null) {
            return runCatching {
                val json = JSONArray(raw)
                List(json.length()) { i ->
                    val o = json.getJSONObject(i)
                    Host(
                        name = o.getString("name"),
                        address = o.getString("address"),
                        port = o.optInt("port", PhoneInputProtocol.AUDIO_PORT),
                        os = HostOs.of(o.optInt("os", 0)),
                        customName = o.optBoolean("custom", false),
                    )
                }
            }.getOrDefault(emptyList())
        }
        // Migrate the single "last host" stored by v0.1.
        val address = prefs.getString("lastHostAddress", null) ?: return emptyList()
        return listOf(
            Host(
                name = prefs.getString("lastHostName", null) ?: address,
                address = address,
                port = prefs.getInt("lastHostPort", PhoneInputProtocol.AUDIO_PORT),
                os = HostOs.of(prefs.getInt("lastHostOs", 0)),
            ),
        )
    }

    companion object {
        private const val KEY_SCREEN_TRUSTED = "screenTrusted"
        private const val KEY_MIC = "micSource"
        private const val KEY_NS = "noiseSuppressionLevel"
        private const val KEY_QUALITY = "audioQuality"
        private const val KEY_HOSTS = "savedHosts"
        private const val MAX_SAVED = 12

        @Volatile
        private var instance: AppSettings? = null

        fun get(context: Context): AppSettings =
            instance ?: synchronized(this) {
                instance ?: AppSettings(context.applicationContext).also { instance = it }
            }
    }
}

/**
 * How the mic is sent. Opus [Standard] is plenty for speech; [High] raises the bitrate for music or
 * recording; [Uncompressed] sends 48 kHz 16-bit PCM (about 770 kbit/s, too much for Bluetooth).
 */
enum class AudioQuality(val key: String, val opusBitrate: Int?) {
    Standard("standard", app.phoneinput.protocol.PhoneInputProtocol.OPUS_BITRATE),
    High("high", 192_000),
    Uncompressed("pcm", null);

    companion object {
        fun of(key: String?): AudioQuality = entries.firstOrNull { it.key == key } ?: Standard
    }
}
