package app.phoneinput.android.stream

import app.phoneinput.protocol.InputAccess

import android.content.Context
import android.os.SystemClock
import androidx.core.content.ContextCompat
import app.phoneinput.android.Host
import app.phoneinput.audio.AudioLevels
import app.phoneinput.protocol.Codec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Standby: connected, but the computer is using another device as its microphone. */
enum class LinkState { Idle, Connecting, Live, Standby, Reconnecting }

data class StreamUiState(
    val link: LinkState = LinkState.Idle,
    val host: Host? = null,
    val muted: Boolean = false,
    val rttMs: Int? = null,
    /** How the computer's buffer is doing with this phone's audio; null from older computers or on standby. */
    val hostBufferMs: Int? = null,
    val hostLossPercent: Float? = null,
    /** Audio encoding agreed with the computer; null until it answers. */
    val codec: Codec? = null,
    /** The user wants the computer's audio played on this phone. */
    val speaker: Boolean = false,
    /** The computer confirmed it's sending its audio. */
    val speakerOn: Boolean = false,
    /** Why computer audio stopped (shown on the Live screen). */
    val speakerMessage: String? = null,
    val levels: List<Float> = emptyList(),
    val levelDb: Float = AudioLevels.FLOOR_DB,
    val startedAtMs: Long = 0L,
    /** Why the last session ended, shown on the Connect screen. */
    val lastError: String? = null,
    /** The microphone is captured and sent (off: connected for speaker / mouse / keyboard only). */
    val micOn: Boolean = true,
    /** Mouse and keyboard: the computer's answer, null until asked. */
    val inputAccess: InputAccess? = null,
    val inputMessage: String = "",
    /** When control was first asked for in this session (elapsedRealtime), 0 if never. */
    val inputAskedAtMs: Long = 0L,
    /** When the user last muted (elapsedRealtime), for "Unmute automatically"; 0 while unmuted. */
    val mutedAtMs: Long = 0L,
    /** The mic heard talking while muted (elapsedRealtime of the latest moment), 0 if not. */
    val mutedTalkAtMs: Long = 0L,
    /** When the current stretch of talking while muted began. */
    val mutedTalkSinceMs: Long = 0L,
    /** The reminder was closed; it comes back only for a new stretch of talking after this. */
    val mutedTalkDismissedAtMs: Long = 0L,
    /** The current mute came from "Mute automatically", not the user. */
    val autoMuted: Boolean = false,
    /** While unmuted with "Mute automatically" on: when the room went quiet (elapsedRealtime), 0 otherwise. */
    val quietSinceMs: Long = 0L,
    /** The computer asks to show this phone's screen; null when nothing is waiting for an answer. */
    val screenAsk: ScreenAsk? = null,
    /** This phone's screen is shown on the computer. */
    val screenShared: Boolean = false,
    /** The computer's mouse and keyboard work on this phone (off: it only shows the screen). */
    val screenControl: Boolean = true,
    val screenPaused: Boolean = false,
    /** Why sharing stopped, if the computer said. */
    val screenMessage: String? = null,
    /** Basic mode: the encrypted connection's code (the computer's phone window shows it too). */
    val screenCode: String? = null,
    /** This phone sends its screen itself (Basic mode). */
    val basicSharing: Boolean = false,
    /** Screen recording consent is needed for this; the app asks Android, then clears it. */
    val projectionAsk: ProjectionPurpose? = null,
    /** The user wants the phone's sound on the computer; [phoneSoundOn] once it's captured. */
    val phoneSound: Boolean = false,
    val phoneSoundOn: Boolean = false,
    /** Why the phone's sound isn't playing on the computer, if it failed. */
    val phoneSoundMessage: String? = null,
    /** Basic mode: "PhoneInput control" is on in Accessibility settings, so the computer's input works. */
    val basicControlReady: Boolean = true,
)

enum class ProjectionPurpose { Screen, Sound }

data class ScreenAsk(val requestId: Int, val control: Boolean)

/** How long the "you're muted" reminder stays up after the talking stops. */
const val MUTED_TALK_SHOW_MS = 5_000L

/** True while the "you're muted" reminder should be on screen at [nowMs] (elapsedRealtime). */
fun StreamUiState.showMutedTalk(nowMs: Long): Boolean =
    muted && micOn && mutedTalkAtMs > 0L && mutedTalkSinceMs > mutedTalkDismissedAtMs && nowMs - mutedTalkAtMs < MUTED_TALK_SHOW_MS

/** Process-wide stream state shared by the UI and [StreamService]. */
object StreamController {
    private val _state = MutableStateFlow(StreamUiState())
    val state: StateFlow<StreamUiState> = _state.asStateFlow()

    val isStreaming: Boolean get() = _state.value.link != LinkState.Idle

    fun start(context: Context, host: Host, micOn: Boolean = true, speaker: Boolean = false) {
        _state.value = StreamUiState(link = LinkState.Connecting, host = host, startedAtMs = System.currentTimeMillis(), micOn = micOn, speaker = speaker)
        ContextCompat.startForegroundService(context, StreamService.startIntent(context, host))
    }

    fun stop(context: Context) {
        context.startService(StreamService.stopIntent(context))
    }

    /** [auto]: muted by "Mute automatically" rather than by the user. */
    fun setMuted(muted: Boolean, auto: Boolean = false) = _state.update {
        if (it.muted == muted) it
        else it.copy(
            muted = muted, mutedAtMs = if (muted) SystemClock.elapsedRealtime() else 0L,
            mutedTalkAtMs = 0L, mutedTalkSinceMs = 0L, mutedTalkDismissedAtMs = 0L,
            autoMuted = muted && auto, quietSinceMs = 0L,
        )
    }

    /** Closes the "you're muted" reminder without unmuting. */
    fun dismissMutedTalk() = _state.update { it.copy(mutedTalkDismissedAtMs = SystemClock.elapsedRealtime()) }

    /** The activity is on screen; while it isn't, reminders also go out as a notification. */
    @Volatile var uiVisible = false

    /** Set by the stream engine while it holds the microphone. */
    @Volatile var micCapturing = false
        internal set

    /** Called on the capture thread with every frame's level (dBFS, muted or not) while [micCapturing]. */
    @Volatile var levelTap: ((Float) -> Unit)? = null

    fun setMicOn(on: Boolean) = _state.update { it.copy(micOn = on, muted = if (on) it.muted else false) }

    fun setSpeaker(on: Boolean) = _state.update { it.copy(speaker = on, speakerOn = on && it.speakerOn, speakerMessage = null) }

    fun setPhoneSound(on: Boolean) = _state.update { it.copy(phoneSound = on, phoneSoundMessage = null) }

    internal fun phoneSoundFailed(message: String) = _state.update { it.copy(phoneSound = false, phoneSoundOn = false, phoneSoundMessage = message) }

    fun clearScreenMessage() = _state.update { it.copy(screenMessage = null) }

    fun clearError() = _state.update { it.copy(lastError = null) }

    /** Shows a message on the Connect screen (e.g. a QR problem). */
    fun reportError(message: String) = _state.update { it.copy(lastError = message) }

    internal fun update(transform: (StreamUiState) -> StreamUiState) = _state.update(transform)

    internal fun finished(error: String?) {
        _state.value = StreamUiState(lastError = error)
    }
}
