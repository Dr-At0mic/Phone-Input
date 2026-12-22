package app.phoneinput.android.stream

import app.phoneinput.R
import app.phoneinput.protocol.InputAccess

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AudioEffect
import android.media.audiofx.AutomaticGainControl
import android.os.Process
import android.os.SystemClock
import android.util.Log
import app.phoneinput.android.AppSettings
import app.phoneinput.android.Host
import app.phoneinput.android.MicSource
import app.phoneinput.android.Transport
import app.phoneinput.audio.AudioLevels
import app.phoneinput.audio.LevelHistory
import app.phoneinput.audio.SilenceTimer
import app.phoneinput.audio.SpeechDetector
import app.phoneinput.audio.SpectralNoiseSuppressor
import app.phoneinput.protocol.Codec
import app.phoneinput.protocol.Packet
import app.phoneinput.protocol.ReconnectPolicy
import app.phoneinput.protocol.PadStatus
import app.phoneinput.protocol.PhoneInputProtocol
import io.github.jaredmdobson.concentus.OpusApplication
import io.github.jaredmdobson.concentus.OpusEncoder
import java.io.IOException
import kotlin.concurrent.thread
import kotlin.random.Random

/**
 * Captures the microphone and streams 10 ms PCM frames to [host] over Wi-Fi (UDP), USB
 * (framed TCP through `adb reverse`, see [TcpLink]) or Bluetooth (framed RFCOMM, see [BluetoothLink]).
 *
 * The capture thread owns the AudioRecord and the link: it says Hello until the desktop
 * accepts, then sends Audio every frame and a Ping every second. A second thread reads
 * HelloAck / Pong / Bye. If Pongs stop for [PhoneInputProtocol.SESSION_TIMEOUT_MS] the link is
 * "reconnecting" and Hello is resent until [ReconnectPolicy.giveUpAfterMs] runs out (5 s without auto-reconnect).
 */
class StreamEngine(
    private val context: Context,
    private val host: Host,
    private val settings: AppSettings,
    private val deviceName: String,
    private val onFinished: (error: String?) -> Unit,
    /** The mic heard the user talking while muted (a new stretch of talking). Capture thread. */
    private val onMutedTalk: () -> Unit = {},
    /** The computer asked to show this phone's screen and the user must answer. Receive thread. */
    private val onScreenAsk: () -> Unit = {},
) {
    /** The computer asks (repeatedly, until answered) to show this phone's screen. */
    private fun onScreenAskPacket(p: Packet.ScreenAsk) {
        val st = StreamController.state.value
        if (st.screenAsk?.requestId == p.requestId || lastScreenRequest == p.requestId) return
        lastScreenRequest = p.requestId
        val offered = SystemClock.elapsedRealtime() - ScreenChannel.offeredAtMs < 30_000
        if (offered || settings.screenTrusted(host.name)) {
            val basic = app.phoneinput.android.screen.ScreenModes.useBasic(context)
            Log.i(TAG, "Screen sharing: allowed without asking (${if (offered) "offered here" else "${host.name} is trusted"}${if (basic) ", Basic mode" else ""})")
            ScreenChannel.autoAllow(p.requestId, p.control, basic)
            return
        }
        Log.i(TAG, "Screen sharing: ${host.name} asks to show this phone's screen")
        StreamController.update { it.copy(screenAsk = ScreenAsk(p.requestId, p.control), screenMessage = null) }
        onScreenAsk()
    }

    @Volatile private var lastScreenRequest = 0

    /** The computer says whether this phone's screen is shown (about once a second while it is). */
    private fun onScreenStatePacket(p: Packet.ScreenState) {
        val st = StreamController.state.value
        val message = p.message.ifEmpty { null }
        // A state sent before the computer saw our own Pause / Control change would undo it for a moment.
        val recentLocal = SystemClock.elapsedRealtime() - ScreenChannel.lastCommandMs < 1_500
        if (p.on && recentLocal && (p.paused != st.screenPaused || p.control != st.screenControl)) return
        if (st.screenShared == p.on && st.screenControl == p.control && st.screenPaused == p.paused && (message == null || st.screenMessage == message)) return
        Log.i(TAG, "Screen sharing: on=${p.on} control=${p.control} paused=${p.paused}${if (message != null) " ($message)" else ""}")
        StreamController.update {
            it.copy(
                screenShared = p.on,
                screenControl = p.control,
                screenPaused = p.on && p.paused,
                screenMessage = message ?: if (p.on) null else it.screenMessage,
            )
        }
    }

    /** Settings that need the AudioRecord reopened. Noise suppression is ours and applies live. */
    private data class AudioConfig(val source: MicSource, val aec: Boolean, val agc: Boolean)

    @Volatile private var running = false
    @Volatile private var acked = false
    @Volatile private var everAcked = false
    @Volatile private var rejected = false
    @Volatile private var hostEnded = false
    @Volatile private var lastPongMs = 0L
    @Volatile private var rttMs: Int? = null
    /** The computer's buffer and loss for this phone's audio, from its Pongs (newer computers, active mic only). */
    @Volatile private var hostBufferMs: Int? = null
    @Volatile private var hostLossPercent: Float? = null

    /** A link being opened off the capture thread, and the result for the capture thread to pick up. */
    @Volatile private var opening = false
    @Volatile private var opened: Link? = null
    @Volatile private var linkError: String? = null

    /** What the computer chose in its HelloAck; Opus only if both sides allow it. */
    @Volatile private var codec = Codec.Pcm
    @Volatile private var resetEncoder = false

    /** Plays the computer's audio while the user has "Play computer audio here" on. */
    @Volatile private var speakerPlayer: SpeakerPlayer? = null

    /** Whether the computer uses this phone as its microphone (vs standby). */
    @Volatile private var activeOnHost = true

    private val sessionId = Random.nextInt()
    private val suppressor = SpectralNoiseSuppressor(PhoneInputProtocol.FRAME_SAMPLES)
    private var captureThread: Thread? = null

    fun start() {
        running = true
        captureThread = thread(name = "pm-capture") {
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            runCapture()
        }
    }

    /** Stops streaming and waits briefly for the capture thread to say Bye. */
    fun stop() {
        running = false
        captureThread?.join(1_000)
    }

    @SuppressLint("MissingPermission") // The UI only starts streaming after RECORD_AUDIO is granted.
    private fun runCapture() {
        var error: String? = null
        var record: AudioRecord? = null
        var effects: List<AudioEffect> = emptyList()
        var link: Link? = null
        var lastLinkAttempt = 0L
        var endedByUser = true

        try {
            Log.i(TAG, "Streaming to ${host.name} at ${host.key} over ${host.transport.label} as \"$deviceName\" (session $sessionId)")

            val frame = ShortArray(PhoneInputProtocol.FRAME_SAMPLES)
            val quality = settings.audioQuality.value
            val codecs = if (quality.opusBitrate != null) Codec.Pcm.bit or Codec.Opus.bit else Codec.Pcm.bit
            var encoder: OpusEncoder? = null
            val encoded = ByteArray(MAX_OPUS_BYTES)
            val history = LevelHistory(48)
            var config: AudioConfig? = null
            var seq = 0
            var lastHello = 0L
            var lastPing = 0L
            var speakerSent: Boolean? = null
            var lastPublish = 0L
            var lostSince = 0L

            var lastInputAsk = 0L
            val speech = SpeechDetector()
            val silence = SilenceTimer()
            var paceAt = 0L
            while (running) {
                val top = StreamController.state.value
                val micOn = top.micOn
                // Muted, the mic is only kept open to hear talking for the reminder; otherwise it's released to save battery.
                val listen = micOn && (!top.muted || settings.mutedTalkAlert.value)
                val wanted = AudioConfig(
                    settings.micSource.value,
                    settings.echoCancellation.value,
                    settings.autoGain.value,
                )
                if (!listen) {
                    // No microphone (speaker / mouse / keyboard only, or muted): release it, keep the 10 ms pace.
                    if (record != null) {
                        Log.i(TAG, if (micOn) "Microphone released while muted" else "Microphone off")
                        effects.forEach { runCatching { it.release() } }
                        effects = emptyList()
                        record.let { runCatching { it.stop() }; it.release() }
                        record = null
                        config = null
                    }
                    val t = SystemClock.elapsedRealtime()
                    if (paceAt < t - 100) paceAt = t // first frame, or fell behind: start the clock again
                    paceAt += PhoneInputProtocol.FRAME_MS
                    if (paceAt > t) Thread.sleep(paceAt - t)
                } else if (record == null || wanted != config) {
                    effects.forEach { runCatching { it.release() } }
                    record?.let { runCatching { it.stop() }; it.release() }
                    Log.i(TAG, "Opening microphone: $wanted")
                    record = openRecord(wanted.source)
                    effects = attachEffects(record.audioSessionId, wanted)
                    config = wanted
                    suppressor.reset()
                }

                val n = if (record != null) record.read(frame, 0, frame.size, AudioRecord.READ_BLOCKING) else frame.size
                if (n < 0) throw IOException(context.getString(R.string.mic_read, n.toString()))
                if (n == 0) continue
                val now = SystemClock.elapsedRealtime()
                if (record != null) FakeMic.overwrite(context, frame, n, now)
                if (record != null && n == frame.size) suppressor.process(frame, settings.noiseSuppression.value)

                // The level is measured even while muted (the computer still gets silence) for the reminder.
                val heardDb = if (record != null) AudioLevels.rmsDbfs(frame, n) else AudioLevels.FLOOR_DB
                StreamController.micCapturing = record != null
                if (record != null) StreamController.levelTap?.invoke(heardDb)
                val st = StreamController.state.value
                val muted = st.muted || !micOn
                val db = if (muted) AudioLevels.FLOOR_DB else heardDb
                history.push(AudioLevels.toMeter(db))
                if (muted) frame.fill(0, 0, n)
                if (st.muted && record != null && settings.mutedTalkAlert.value) {
                    if (speech.push(heardDb, settings.speechThresholdDb.value) && now - st.mutedTalkAtMs >= 250) {
                        val fresh = st.mutedTalkAtMs == 0L || now - st.mutedTalkAtMs > MUTED_TALK_SHOW_MS
                        StreamController.update {
                            if (!it.muted) it else it.copy(mutedTalkAtMs = now, mutedTalkSinceMs = if (fresh) now else it.mutedTalkSinceMs)
                        }
                        if (fresh) {
                            Log.i(TAG, "Talking while muted (above ${settings.speechThresholdDb.value.toInt()} dBFS)")
                            onMutedTalk()
                        }
                    }
                } else {
                    speech.reset()
                }
                if (st.muted && st.mutedAtMs > 0L && settings.autoUnmute.value &&
                    now - st.mutedAtMs >= (settings.autoUnmuteSeconds.value * 1000).toLong()
                ) {
                    Log.i(TAG, "Unmuted automatically after ${settings.autoUnmuteSeconds.value.toInt()} s")
                    StreamController.setMuted(false)
                }
                var quietSince = 0L
                if (!st.muted && record != null && settings.autoMute.value) {
                    quietSince = silence.push(heardDb, settings.speechThresholdDb.value, now)
                    if (now - quietSince >= (settings.autoMuteSeconds.value * 1000).toLong()) {
                        Log.i(TAG, "Muted automatically after ${settings.autoMuteSeconds.value.toInt()} s of quiet (below ${settings.speechThresholdDb.value.toInt()} dBFS)")
                        StreamController.setMuted(true, auto = true)
                        silence.reset()
                        quietSince = 0L
                    }
                } else {
                    silence.reset()
                }

                // (Re)open the link: once for UDP; for USB/Bluetooth whenever the stream drops.
                if (link is FramedLink && link.broken) {
                    Log.i(TAG, "${host.transport.label} link closed")
                    runCatching { link.close() }
                    link = null
                    acked = false
                }
                opened?.let {
                    link = it
                    opened = null
                }
                if (link == null && !opening && now - lastLinkAttempt >= 1_000) {
                    lastLinkAttempt = now
                    openLinkAsync()
                }

                val l = link
                if (acked && now - lastPongMs > PhoneInputProtocol.SESSION_TIMEOUT_MS) acked = false
                if (l != null && !acked && now - lastHello >= 500) {
                    if (now - lastHello > 2_000) Log.d(TAG, "Sending Hello via $l")
                    l.send(Packet.Hello(sessionId, PhoneInputProtocol.SAMPLE_RATE, PhoneInputProtocol.CHANNELS, deviceName, codecs))
                    lastHello = now
                }
                if (l != null && acked) InputChannel.attach(l, sessionId) else InputChannel.detach()
                if (l != null && acked) ScreenChannel.attach(l, sessionId) else ScreenChannel.detach()
                if (l != null && acked) GamepadChannel.attach(l, sessionId) else GamepadChannel.detach()
                // Mouse and keyboard: ask while a control screen is open and the computer hasn't answered for good.
                if (l != null && acked) {
                    val st = StreamController.state.value
                    val settled = st.inputAccess == InputAccess.Allowed || st.inputAccess == InputAccess.Denied
                    if (InputChannel.askNow || (InputChannel.isWanted && !settled && now - lastInputAsk >= 1_000)) {
                        InputChannel.asked()
                        lastInputAsk = now
                        l.send(Packet.InputRequest(sessionId, settings.clientId))
                        if (st.inputAskedAtMs == 0L) StreamController.update { it.copy(inputAskedAtMs = now) }
                    }
                }
                if (l != null && acked && micOn) {
                    if (codec == Codec.Opus) {
                        val enc = encoder ?: newEncoder(quality.opusBitrate ?: PhoneInputProtocol.OPUS_BITRATE).also { encoder = it }
                        if (resetEncoder) {
                            enc.resetState()
                            resetEncoder = false
                        }
                        if (n < frame.size) frame.fill(0, n) // Opus needs whole frames
                        val bytes = enc.encode(frame, 0, frame.size, encoded, 0, encoded.size)
                        l.send(Packet.OpusAudio(sessionId, seq++, encoded.copyOf(bytes)))
                    } else {
                        l.send(Packet.Audio(sessionId, seq++, if (n == frame.size) frame else frame.copyOf(n)))
                    }
                }
                // Computer audio: the request repeats with every Ping so it survives lost packets and reconnects.
                val wantSpeaker = StreamController.state.value.speaker
                if (wantSpeaker && speakerPlayer == null) speakerPlayer = SpeakerPlayer()
                if (!wantSpeaker) speakerPlayer?.let {
                    speakerPlayer = null
                    it.release()
                }
                if (l != null && acked && wantSpeaker != speakerSent) {
                    l.send(Packet.SpeakerRequest(sessionId, wantSpeaker))
                    speakerSent = wantSpeaker
                }
                if (l != null && now - lastPing >= 1_000) {
                    l.send(Packet.Ping(sessionId, now, rttMs))
                    if (acked) l.send(Packet.SpeakerRequest(sessionId, wantSpeaker))
                    lastPing = now
                }

                if (rejected) {
                    error = if (host.usb) context.getString(R.string.busy_usb) else context.getString(R.string.busy, host.displayName(context))
                    endedByUser = false
                    break
                }
                if (hostEnded) {
                    error = if (host.usb) context.getString(R.string.session_ended_usb) else context.getString(R.string.session_ended, host.displayName(context))
                    endedByUser = false
                    break
                }

                val link = when {
                    acked && !activeOnHost -> LinkState.Standby
                    acked -> LinkState.Live
                    everAcked -> LinkState.Reconnecting
                    else -> LinkState.Connecting
                }
                if (link == LinkState.Live || link == LinkState.Standby) {
                    lostSince = 0L
                } else {
                    if (lostSince == 0L) lostSince = now
                    // Auto-reconnect only applies to a session that worked; a computer that never
                    // answered is reported quickly instead of showing "Connecting…" forever.
                    val giveUpAfter = when {
                        !everAcked && host.transport == Transport.Bluetooth -> BLUETOOTH_CONNECT_TIMEOUT_MS
                        !everAcked -> FIRST_CONNECT_TIMEOUT_MS
                        else -> ReconnectPolicy.giveUpAfterMs(
                            settings.autoReconnect.value,
                            settings.reconnectLimitMinutes.value.toInt(),
                        )
                    }
                    if (now - lostSince > giveUpAfter) {
                        error = when {
                            everAcked -> context.getString(R.string.lost, host.displayName(context))
                            host.transport == Transport.Bluetooth -> linkError?.let {
                                context.getString(R.string.bt_connect_detail, host.name, it)
                            } ?: context.getString(R.string.bt_connect, host.name)
                            host.usb -> context.getString(R.string.usb_connect)
                            else -> context.getString(R.string.wifi_connect, host.name, host.address, host.port.toString())
                        }
                        endedByUser = false
                        break
                    }
                }

                if (now - lastPublish >= 50) {
                    lastPublish = now
                    val levels = history.snapshot()
                    StreamController.update {
                        it.copy(
                            link = link, levelDb = db, levels = levels, rttMs = rttMs, codec = codec.takeIf { acked },
                            hostBufferMs = hostBufferMs, hostLossPercent = hostLossPercent,
                            quietSinceMs = if (it.muted) 0L else quietSince,
                        )
                    }
                }
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "Microphone permission missing", e)
            error = context.getString(R.string.mic_permission)
            endedByUser = false
        } catch (e: Exception) {
            Log.e(TAG, "Streaming failed", e)
            error = e.message ?: context.getString(R.string.stream_stopped)
            endedByUser = false
        } finally {
            StreamController.micCapturing = false
            InputChannel.detach()
            ScreenChannel.detach()
            GamepadChannel.detach()
            StreamController.update { it.copy(screenAsk = null, screenShared = false, screenPaused = false) }
            speakerPlayer?.release()
            speakerPlayer = null
            opened?.let { runCatching { it.close() } }
            link?.let {
                if (acked) it.send(Packet.Bye(sessionId))
                runCatching { it.close() }
            }
            effects.forEach { runCatching { it.release() } }
            record?.let {
                runCatching { it.stop() }
                it.release()
            }
            running = false
            Log.i(TAG, "Streaming stopped" + (error?.let { ": $it" } ?: " by user"))
            if (!endedByUser) onFinished(error)
        }
    }

    /** Connecting can block for seconds (Bluetooth), so it runs off the capture thread. */
    private fun openLinkAsync() {
        opening = true
        thread(name = "pm-link-open", isDaemon = true) {
            try {
                val l = when (host.transport) {
                    Transport.WiFi -> UdpLink(host.address, host.port)
                    Transport.Usb -> TcpLink(host.address, host.port)
                    Transport.Bluetooth -> BluetoothLink.open(context, host.address)
                }
                if (!running) {
                    l.close()
                    return@thread
                }
                Log.i(TAG, "Link open: $l")
                linkError = null
                thread(name = "pm-receive", isDaemon = true) { runReceive(l) }
                opened = l
            } catch (e: Exception) {
                Log.d(TAG, "Link not available yet: ${e.message}")
                linkError = e.message
            } finally {
                opening = false
            }
        }
    }

    private fun runReceive(link: Link) {
        while (true) {
            val p = try {
                link.receive()
            } catch (_: IOException) {
                break // closed: stop() or a dropped USB link
            }
            when (p) {
                is Packet.HelloAck -> if (p.sessionId == sessionId) {
                    Log.i(TAG, "HelloAck accepted=${p.accepted} codec=${p.codec} via $link")
                    if (p.accepted) {
                        if (!acked) {
                            resetEncoder = true // the computer may have started a fresh decoder
                            // It may also have restarted and forgotten that this phone may control it.
                            if (StreamController.state.value.inputAccess == InputAccess.Allowed) InputChannel.ask()
                        }
                        codec = p.codec
                        lastPongMs = SystemClock.elapsedRealtime()
                        acked = true
                        everAcked = true
                    } else if (!everAcked) {
                        rejected = true
                    }
                }
                is Packet.Pong -> if (p.sessionId == sessionId) {
                    val now = SystemClock.elapsedRealtime()
                    lastPongMs = now
                    rttMs = (now - p.timestampMs).toInt()
                    hostBufferMs = p.bufferMs
                    hostLossPercent = p.lossPermille?.let { it / 10f }
                }
                is Packet.State -> if (p.sessionId == sessionId && p.active != activeOnHost) {
                    Log.i(TAG, if (p.active) "Computer is now using this device" else "On standby: computer is using another device")
                    activeOnHost = p.active
                }
                is Packet.SpeakerAudio -> if (p.sessionId == sessionId) speakerPlayer?.onPacket(p.seq, p.data)
                is Packet.SpeakerState -> if (p.sessionId == sessionId) {
                    val failed = !p.on && p.message.isNotEmpty()
                    if (failed) Log.w(TAG, "Computer audio unavailable: ${p.message}")
                    StreamController.update {
                        when {
                            failed -> it.copy(speaker = false, speakerOn = false, speakerMessage = context.getString(R.string.audio_error, p.message))
                            it.speaker -> it.copy(speakerOn = p.on)
                            else -> it.copy(speakerOn = false)
                        }
                    }
                }
                is Packet.InputState -> if (p.sessionId == sessionId) {
                    val st = StreamController.state.value
                    if (st.inputAccess != p.access || st.inputMessage != p.message) {
                        Log.i(TAG, "Mouse and keyboard: ${p.access}${if (p.message.isNotEmpty()) " (${p.message})" else ""}")
                        StreamController.update { it.copy(inputAccess = p.access, inputMessage = p.message) }
                    }
                }
                is Packet.PadInfo -> if (p.sessionId == sessionId) {
                    if (p.status == PadStatus.NotAllowed) InputChannel.ask() // the request above got lost
                    GamepadChannel.onPacket(p)
                }
                is Packet.PadRumble -> if (p.sessionId == sessionId) GamepadChannel.onPacket(p)
                is Packet.PadPing -> if (p.sessionId == sessionId) GamepadChannel.onPacket(p)
                is Packet.ScreenAsk -> if (p.sessionId == sessionId) onScreenAskPacket(p)
                is Packet.ScreenState -> if (p.sessionId == sessionId) onScreenStatePacket(p)
                is Packet.Bye -> if (p.sessionId == sessionId) {
                    Log.i(TAG, "Computer ended the session")
                    hostEnded = true
                }
                else -> Unit
            }
        }
    }

    /** Low-delay Opus (CELT only, 2.5 ms look-ahead): the codec adds almost nothing to latency. */
    private fun newEncoder(bitrate: Int) = OpusEncoder(PhoneInputProtocol.SAMPLE_RATE, PhoneInputProtocol.CHANNELS, OpusApplication.OPUS_APPLICATION_RESTRICTED_LOWDELAY).apply {
        this.bitrate = bitrate
        complexity = 6
    }

    @SuppressLint("MissingPermission")
    private fun openRecord(source: MicSource): AudioRecord {
        val minBytes = AudioRecord.getMinBufferSize(
            PhoneInputProtocol.SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        // 200 ms of headroom so a busy moment can't overflow the mic; reads still return every 10 ms.
        val bufferBytes = maxOf(minBytes, PhoneInputProtocol.FRAME_SAMPLES * 2 * 20)
        val record = AudioRecord(
            source.androidSource,
            PhoneInputProtocol.SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferBytes,
        )
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            throw IOException(context.getString(R.string.mic_open_failed, source.displayName(context)))
        }
        record.startRecording()
        return record
    }

    private fun attachEffects(audioSession: Int, config: AudioConfig): List<AudioEffect> = buildList {
        if (config.aec && AcousticEchoCanceler.isAvailable()) AcousticEchoCanceler.create(audioSession)?.let { it.enabled = true; add(it) }
        if (config.agc && AutomaticGainControl.isAvailable()) AutomaticGainControl.create(audioSession)?.let { it.enabled = true; add(it) }
    }

    private companion object {
        const val TAG = "PhoneInput"
        const val FIRST_CONNECT_TIMEOUT_MS = 8_000L
        const val MAX_OPUS_BYTES = 1_000

        /** Each Bluetooth attempt (SDP lookup, then the Linux channels) can take several seconds. */
        const val BLUETOOTH_CONNECT_TIMEOUT_MS = 25_000L
    }
}
