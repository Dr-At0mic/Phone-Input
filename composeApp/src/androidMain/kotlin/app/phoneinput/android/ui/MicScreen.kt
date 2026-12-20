package app.phoneinput.android.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.phoneinput.android.AppSettings
import app.phoneinput.android.MicSource
import app.phoneinput.android.stream.LinkState
import app.phoneinput.android.stream.StreamController
import app.phoneinput.android.stream.StreamUiState
import app.phoneinput.audio.Formats
import app.phoneinput.ui.components.Banner
import app.phoneinput.ui.components.PmSwitch
import app.phoneinput.ui.components.PulseRings
import app.phoneinput.ui.components.SectionLabel
import app.phoneinput.audio.LinkQuality
import app.phoneinput.ui.components.LinkKind
import app.phoneinput.ui.components.LinkQualityLine
import app.phoneinput.ui.components.StatTile
import app.phoneinput.ui.components.StatusChip
import app.phoneinput.ui.components.SwitchRow
import app.phoneinput.ui.components.pressScale
import app.phoneinput.ui.components.rise
import app.phoneinput.ui.icons.PmIcons
import app.phoneinput.ui.theme.PmColors
import app.phoneinput.ui.theme.PmMono
import app.phoneinput.ui.theme.PmMotion
import kotlinx.coroutines.delay
import app.phoneinput.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/** "Quiet: mutes in …" shows for this many seconds before "Mute automatically" mutes. */
private const val MUTE_WARNING_S = 10L

@Composable
fun MicScreen(
    stream: StreamUiState,
    settings: AppSettings,
) {
    val keepScreenOn by settings.keepScreenOn.state.collectAsState()
    val micSource by settings.micSource.collectAsState()
    val aec by settings.echoCancellation.state.collectAsState()
    val agc by settings.autoGain.state.collectAsState()
    val autoUnmute by settings.autoUnmute.state.collectAsState()
    val unmuteAfter by settings.autoUnmuteSeconds.state.collectAsState()
    val view = LocalView.current
    DisposableEffect(keepScreenOn) {
        view.keepScreenOn = keepScreenOn
        onDispose { view.keepScreenOn = false }
    }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000)
            now = System.currentTimeMillis()
        }
    }
    // Seconds until "Unmute automatically" turns the mic back on, or null.
    val unmuteIn = if (now > 0L && autoUnmute && stream.muted && stream.micOn && stream.mutedAtMs > 0L) { // reads now: ticks every second
        val left = stream.mutedAtMs + (unmuteAfter * 1000).toLong() - android.os.SystemClock.elapsedRealtime()
        ((left + 999) / 1000).coerceAtLeast(0)
    } else null
    // Seconds until "Mute automatically" mutes a quiet room; shown only for the last few seconds.
    val autoMute by settings.autoMute.state.collectAsState()
    val muteAfter by settings.autoMuteSeconds.state.collectAsState()
    val muteIn = if (now > 0L && autoMute && !stream.muted && stream.micOn && stream.quietSinceMs > 0L) {
        val left = stream.quietSinceMs + (muteAfter * 1000).toLong() - android.os.SystemClock.elapsedRealtime()
        ((left + 999) / 1000).coerceAtLeast(0).takeIf { it <= MUTE_WARNING_S }
    } else null

    val micOn = stream.micOn
    val muted = stream.muted || !micOn
    val (statusText, statusColor) = when {
        stream.link == LinkState.Connecting -> stringResource(Res.string.input_connecting) to PmColors.Warn
        stream.link == LinkState.Reconnecting -> stringResource(Res.string.input_reconnecting) to PmColors.Warn
        !micOn -> stringResource(Res.string.common_ns_off) to PmColors.TextMuted
        stream.link == LinkState.Standby -> stringResource(Res.string.common_standby) to PmColors.TextMuted
        muted -> stringResource(Res.string.key_muted) to PmColors.Warn
        else -> stringResource(Res.string.input_live) to PmColors.Accent
    }
    val live = stream.link == LinkState.Live

    val header: @Composable () -> Unit = {
        ScreenHeader(stringResource(Res.string.common_cap_mic)) {
            StatusChip(statusText, statusColor)
            Spacer(Modifier.width(10.dp))
            PmSwitch(checked = micOn, onCheckedChange = { settings.setMic(it) })
        }
    }
    val hero: @Composable (Modifier) -> Unit = { m ->
        Column(m, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MuteOrb(stream, settings, Modifier.rise(0))
            Text(
                if (muted) "−∞" else Formats.dbfs(stream.levelDb).removeSuffix(" dBFS"),
                color = PmColors.Text, fontSize = 30.sp, fontFamily = PmMono, modifier = Modifier.rise(1),
            )
            Text(
                when {
                    !micOn -> stringResource(Res.string.input_mic_off_tap)
                    stream.link == LinkState.Standby -> stringResource(Res.string.input_other_device)
                    stream.speaker && !stream.speakerOn -> stringResource(Res.string.input_starting_audio)
                    muted && unmuteIn != null -> stringResource(
                        if (stream.autoMuted) Res.string.key_muted_quiet_countdown else Res.string.key_muted_countdown,
                        Formats.duration(unmuteIn * 1000),
                    )
                    muted && stream.autoMuted -> stringResource(Res.string.input_muted_quiet_tap)
                    muted -> stringResource(Res.string.input_muted_silence)
                    muteIn != null -> stringResource(Res.string.key_quiet_countdown, Formats.duration(muteIn * 1000))
                    stream.speaker && !aec -> stringResource(Res.string.key_echo_warning)
                    else -> stringResource(Res.string.key_dbfs_tap)
                },
                color = if (muted) PmColors.Warn else PmColors.TextFaint, fontSize = 13.sp, textAlign = TextAlign.Center,
            )
        }
    }
    val details: @Composable (Modifier) -> Unit = { m ->
        Column(m.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            stream.speakerMessage?.let { Banner(it, PmColors.Warn) }
            Row(Modifier.rise(2), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile(stringResource(Res.string.input_latency), stream.rttMs?.takeIf { live }?.let { stringResource(Res.string.common_ms, it) } ?: "—", Modifier.weight(1f))
                StatTile(stringResource(Res.string.input_quality), stream.codec?.let { stringResource(Res.string.input_codec, it.label) } ?: "48 kHz", Modifier.weight(1f))
                StatTile(stringResource(Res.string.input_session), Formats.duration(now - stream.startedAtMs), Modifier.weight(1f))
            }
            // Newer computers report their buffer and loss for this phone's audio while it's the active mic.
            val hostBuffer = stream.hostBufferMs?.takeIf { live }
            val hostLoss = stream.hostLossPercent?.takeIf { live }
            if (hostBuffer != null && hostLoss != null) {
                Row(Modifier.rise(2), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile(stringResource(Res.string.desktop_buffer), stringResource(Res.string.common_ms, hostBuffer), Modifier.weight(1f))
                    StatTile(stringResource(Res.string.desktop_loss), stringResource(Res.string.common_percent, "%.1f".format(hostLoss)), Modifier.weight(1f))
                    StatTile(
                        stringResource(Res.string.link_delay),
                        LinkQuality.delayMs(stream.rttMs, hostBuffer)?.let { stringResource(Res.string.link_delay_value, it) } ?: "—",
                        Modifier.weight(1f),
                    )
                }
                LinkQualityLine(
                    LinkQuality.of(hostLoss, stream.rttMs, hostBuffer),
                    when (stream.host?.transport) {
                        app.phoneinput.android.Transport.Usb -> LinkKind.Usb
                        app.phoneinput.android.Transport.Bluetooth -> LinkKind.Bluetooth
                        else -> LinkKind.WiFi
                    },
                    Modifier.padding(start = 4.dp, top = 2.dp).rise(2),
                )
            }
            if (live) BatteryTip(Modifier.rise(2))
            SectionLabel(stringResource(Res.string.input_which_mic), Modifier.padding(start = 4.dp, top = 14.dp).rise(3))
            MicChips(micSource, { settings.setMicSource(it) }, Modifier.rise(3))
            SectionLabel(stringResource(Res.string.input_cleanup), Modifier.padding(start = 4.dp, top = 14.dp).rise(4))
            Column(
                Modifier.rise(4).clip(RoundedCornerShape(22.dp)).background(PmColors.Surface).border(1.dp, PmColors.Border, RoundedCornerShape(22.dp)),
            ) {
                SwitchRow(stringResource(Res.string.common_echo_cancellation), aec, { settings.echoCancellation.set(it) }, subtitle = stringResource(Res.string.key_speaker_subtitle))
                app.phoneinput.ui.components.RowDivider()
                SwitchRow(stringResource(Res.string.key_auto_gain), agc, { settings.autoGain.set(it) }, subtitle = stringResource(Res.string.key_voice_subtitle))
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth > maxHeight && maxHeight < 600.dp) {
            Column(Modifier.fillMaxSize().padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 12.dp)) {
                header()
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    hero(Modifier.weight(0.8f).fillMaxHeight().verticalScroll(rememberScrollState()))
                    details(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()))
                }
            }
        } else {
            Column(Modifier.fillMaxSize().padding(start = 20.dp, end = 20.dp, top = 8.dp)) {
                header()
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    hero(Modifier.fillMaxWidth().padding(top = 8.dp))
                    details(Modifier)
                }
            }
        }
    }
}

/** 128 dp mute button inside glows that swell with the input level, plus pulse rings while live. */
@Composable
private fun MuteOrb(stream: StreamUiState, settings: AppSettings, modifier: Modifier = Modifier) {
    val micOn = stream.micOn
    val muted = stream.muted || !micOn
    val level = if (muted) 0f else (stream.levels.lastOrNull() ?: 0f)
    val l by animateFloatAsState(level, PmMotion.meter(), label = "lvl")
    val accent = when { !micOn -> PmColors.TextMuted; muted -> PmColors.Warn; else -> PmColors.Accent }
    val container by animateColorAsState(when { !micOn -> PmColors.Surface3; muted -> PmColors.Warn; else -> PmColors.Accent }, PmMotion.color(), label = "orb")
    val content = when { !micOn -> PmColors.Text; muted -> PmColors.OnWarn; else -> PmColors.OnAccent }
    val src = remember { MutableInteractionSource() }
    val micDescription = stringResource(when {
        !micOn -> Res.string.key_turn_mic_on
        muted -> Res.string.key_unmute_mic
        else -> Res.string.key_mute_mic
    })
    Box(modifier.size(260.dp), contentAlignment = Alignment.Center) {
        if (!muted && stream.link == LinkState.Live) PulseRings(accent, Modifier.size(200.dp), rings = 2, periodMs = 2200, maxScale = 1.3f)
        Box(Modifier.size(220.dp).graphicsLayer { val s = 0.82f + l * 0.22f; scaleX = s; scaleY = s }.clip(CircleShape).background(accent.copy(alpha = 0.08f)))
        Box(Modifier.size(172.dp).graphicsLayer { val s = 0.8f + l * 0.32f; scaleX = s; scaleY = s }.clip(CircleShape).background(accent.copy(alpha = 0.15f)))
        Column(
            Modifier
                .size(128.dp)
                .pressScale(src, 0.94f)
                .clip(CircleShape)
                .background(container)
                .clickable(src, ripple(), role = Role.Button) { if (!micOn) settings.setMic(true) else StreamController.setMuted(!stream.muted) }
                .semantics { contentDescription = micDescription },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
        ) {
            Icon(if (muted) PmIcons.MicOff else PmIcons.Mic, contentDescription = null, tint = content, modifier = Modifier.size(38.dp))
            Text(when { !micOn -> stringResource(Res.string.common_turn_on); muted -> stringResource(Res.string.common_unmute); else -> stringResource(Res.string.common_mute) }, color = content, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MicChips(current: MicSource, onPick: (MicSource) -> Unit, modifier: Modifier = Modifier) {
    val haptic = app.phoneinput.ui.components.rememberPmHaptic()
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MicSource.entries.forEach { m ->
            val on = m == current
            val bg by animateColorAsState(if (on) PmColors.Text else PmColors.Surface, PmMotion.color(), label = "chip")
            val src = remember { MutableInteractionSource() }
            Box(
                Modifier
                    .height(42.dp)
                    .pressScale(src)
                    .clip(CircleShape)
                    .background(bg)
                    .border(1.dp, if (on) PmColors.Text else PmColors.BorderStrong, CircleShape)
                    .clickable(src, ripple(), role = Role.RadioButton) {
                        if (!on) haptic(androidx.compose.ui.hapticfeedback.HapticFeedbackType.SegmentTick)
                        onPick(m)
                    }
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(m.localizedLabel(), color = if (on) PmColors.Bg else PmColors.TextBody, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
