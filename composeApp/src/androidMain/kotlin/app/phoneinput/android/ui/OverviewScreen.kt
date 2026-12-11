package app.phoneinput.android.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.phoneinput.android.AppSettings
import app.phoneinput.android.stream.InputChannel
import app.phoneinput.android.stream.LinkState
import app.phoneinput.android.stream.StreamController
import app.phoneinput.android.stream.StreamUiState
import app.phoneinput.protocol.InputAccess
import app.phoneinput.protocol.InputAction
import app.phoneinput.protocol.Keys
import app.phoneinput.protocol.Mods
import app.phoneinput.protocol.MouseButton
import app.phoneinput.ui.components.BarIconButton
import app.phoneinput.ui.components.IconTile
import app.phoneinput.ui.components.LevelMeter
import app.phoneinput.ui.components.OutlineButton
import app.phoneinput.ui.components.PmSwitch
import app.phoneinput.ui.components.PmTile
import app.phoneinput.ui.components.SectionLabel
import app.phoneinput.ui.components.rise
import app.phoneinput.ui.icons.PmIcons
import app.phoneinput.ui.theme.PmColors
import app.phoneinput.ui.theme.PmDisplay
import app.phoneinput.ui.theme.PmMotion
import kotlinx.coroutines.delay

/** Turns the microphone on or off for this session and remembers it for the next one. */
fun AppSettings.setMic(on: Boolean) {
    StreamController.setMicOn(on)
    micOn.set(on)
}

fun AppSettings.setSpeaker(on: Boolean) {
    StreamController.setSpeaker(on)
    speakerOn.set(on)
}

private fun controlSummary(stream: StreamUiState): String = when (stream.inputAccess) {
    InputAccess.Allowed -> "Allowed"
    InputAccess.Pending -> "Waiting for approval"
    InputAccess.Denied -> "Not allowed"
    InputAccess.Unavailable -> "Not available"
    InputAccess.Unsupported -> "Needs an update on the computer"
    null -> "Tap to start"
}

/** The six one-tap actions on Overview (keys go through the same path as the keyboard). */
private class QuickAction(val label: String, val icon: ImageVector, val run: () -> Unit)

private val QuickActions = listOf(
    QuickAction("Copy", PmIcons.Copy) { InputChannel.tap(Keys.letter('c'), Mods.CTRL) },
    QuickAction("Paste", PmIcons.Paste) { InputChannel.tap(Keys.letter('v'), Mods.CTRL) },
    QuickAction("Switch app", PmIcons.SwitchApp) { InputChannel.action(InputAction.SwitchApp) },
    QuickAction("Desktop", PmIcons.Monitor) { InputChannel.action(InputAction.ShowDesktop) },
    QuickAction("Screenshot", PmIcons.Screenshot) { InputChannel.tap(Keys.PRINT_SCREEN) },
    QuickAction("Lock PC", PmIcons.Lock) { InputChannel.action(InputAction.LockScreen) },
)

@Composable
fun OverviewScreen(stream: StreamUiState, settings: AppSettings, wide: Boolean, onOpen: (Dest) -> Unit, onSettings: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (wide && maxWidth >= 840.dp) {
            // Tablet landscape: hub on the left, a big touchpad on the right.
            Row(Modifier.fillMaxSize().padding(20.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Column(
                    Modifier.width(380.dp).fillMaxHeight().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.rise(0), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LinkEyebrow(stream)
                        Text(stream.host?.name ?: "Computer", color = PmColors.Text, fontSize = 32.sp, fontWeight = FontWeight.Bold, fontFamily = PmDisplay, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    MicHero(stream, settings, onOpen, Modifier.rise(1))
                    SpeakerRow(stream, settings, Modifier.rise(2))
                    QuickActionsBlock(stream, Modifier.rise(3))
                    DisconnectButton(Modifier.rise(4))
                }
                ControlGate(stream, Modifier.weight(1f).fillMaxHeight().rise(1)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        TouchpadSurface(settings, Modifier.weight(1f).fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MouseButtonKey("Left", MouseButton.LEFT, Modifier.weight(1f), settings = settings)
                            MouseButtonKey("Middle", MouseButton.MIDDLE, Modifier.weight(0.8f), settings = settings)
                            MouseButtonKey("Right", MouseButton.RIGHT, Modifier.weight(1f), settings = settings)
                        }
                    }
                }
            }
        } else {
            CollapsingPage(
                title = stream.host?.name ?: "Computer",
                eyebrow = { LinkEyebrow(stream) },
                actions = { if (!wide) BarIconButton(PmIcons.Sliders, "Settings", onSettings) },
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MicHero(stream, settings, onOpen, Modifier.rise(0))
                    SpeakerRow(stream, settings, Modifier.rise(1))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ControlTile(Dest.Mouse, "Mouse", "Touchpad · Air · Slides", PmIcons.Mouse, stream, onOpen, Modifier.weight(1f).rise(2))
                        ControlTile(Dest.Keyboard, "Keyboard", "Type + PC keys", PmIcons.Keyboard, stream, onOpen, Modifier.weight(1f).rise(3))
                    }
                    Spacer(Modifier.height(14.dp))
                    QuickActionsBlock(stream, Modifier.rise(4))
                    Spacer(Modifier.height(14.dp))
                    DisconnectButton(Modifier.rise(5))
                }
            }
        }
    }
}

@Composable
private fun MicHero(stream: StreamUiState, settings: AppSettings, onOpen: (Dest) -> Unit, modifier: Modifier = Modifier) {
    val micOn = stream.micOn
    val live = micOn && !stream.muted && stream.link == LinkState.Live
    val muted = micOn && stream.muted
    val (sub, subColor) = when {
        !micOn -> "Off" to PmColors.TextMuted
        muted -> "Muted — apps hear silence" to PmColors.Warn
        stream.link == LinkState.Standby -> "Standby · the computer uses another device" to PmColors.TextMuted
        stream.link != LinkState.Live -> "Connecting…" to PmColors.Warn
        else -> "Live · ${settingsMicLabel(settings)}" to PmColors.Accent
    }
    PmTile(
        onClick = null,
        modifier = modifier.fillMaxWidth(),
        background = if (live) PmColors.LiveBg else PmColors.Surface,
        border = when { live -> PmColors.AccentLine; muted -> PmColors.WarnLine; else -> PmColors.Border },
        radius = 28.dp,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconTile(if (micOn && !muted) PmIcons.Mic else PmIcons.MicOff, size = 42.dp, tint = PmColors.Accent, background = PmColors.AccentBg)
            Column(Modifier.weight(1f)) {
                Text("Microphone", color = PmColors.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(sub, color = subColor, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            PmSwitch(micOn, { settings.setMic(it) })
        }
        Spacer(Modifier.height(14.dp))
        LevelMeter(stream.levels, barCount = 34, active = micOn && !stream.muted, modifier = Modifier.fillMaxWidth().height(52.dp))
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val muteBg by animateColorAsState(if (muted) PmColors.Warn else PmColors.Surface2, PmMotion.color(), label = "muteBg")
            app.phoneinput.ui.components.AccentButton(
                if (!micOn) "Turn on" else if (muted) "Unmute" else "Mute",
                onClick = { if (!micOn) settings.setMic(true) else StreamController.setMuted(!stream.muted) },
                modifier = Modifier.weight(1f),
                icon = if (muted || !micOn) PmIcons.Mic else PmIcons.MicOff,
                container = muteBg,
                content = if (muted) PmColors.OnWarn else PmColors.Text,
                height = 48.dp,
            )
            OutlineButton("", onClick = { onOpen(Dest.Mic) }, icon = PmIcons.Chevron, height = 48.dp, horizontalPadding = 0.dp, modifier = Modifier.width(48.dp))
        }
    }
}

@Composable
private fun settingsMicLabel(settings: AppSettings): String {
    val src by settings.micSource.collectAsState()
    return src.label
}

@Composable
private fun SpeakerRow(stream: StreamUiState, settings: AppSettings, modifier: Modifier = Modifier) {
    PmTile(onClick = null, modifier = modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 18.dp, vertical = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconTile(PmIcons.Speaker, size = 42.dp, tint = PmColors.Accent, background = PmColors.AccentBg)
            Column(Modifier.weight(1f)) {
                Text("Speaker", color = PmColors.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(
                    when {
                        !stream.speaker -> "Off — the computer plays its own sound"
                        stream.speakerOn -> "Playing computer audio here"
                        else -> "Starting…"
                    },
                    color = if (stream.speaker && !stream.speakerOn) PmColors.Warn else PmColors.TextMuted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            PmSwitch(stream.speaker, { settings.setSpeaker(it) })
        }
        stream.speakerMessage?.let { Text(it, color = PmColors.Warn, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) }
        ScreenStoppedNote(stream)
    }
}

@Composable
private fun ControlTile(dest: Dest, title: String, hint: String, icon: ImageVector, stream: StreamUiState, onOpen: (Dest) -> Unit, modifier: Modifier) {
    val status = controlSummary(stream)
    val color = when (stream.inputAccess) {
        InputAccess.Allowed -> PmColors.Iris
        InputAccess.Pending -> PmColors.Warn
        InputAccess.Denied, InputAccess.Unsupported, InputAccess.Unavailable -> PmColors.Danger
        null -> PmColors.TextMuted
    }
    PmTile(onClick = { onOpen(dest) }, modifier = modifier.heightIn(min = 140.dp)) {
        IconTile(icon, size = 42.dp, tint = PmColors.Iris, background = PmColors.IrisBg)
        Spacer(Modifier.weight(1f).heightIn(min = 18.dp))
        Text(title, color = PmColors.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Text(if (stream.inputAccess == null) hint else status, color = if (stream.inputAccess == null) PmColors.TextMuted else color, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun QuickActionsBlock(stream: StreamUiState, modifier: Modifier = Modifier) {
    var fired by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(fired) { if (fired != null) { delay(700); fired = null } }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("Quick actions", Modifier.weight(1f).padding(start = 4.dp))
            if (stream.inputAccess != InputAccess.Allowed) Text("Asks the computer first", color = PmColors.TextFaint, fontSize = 12.sp)
        }
        QuickActions.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { a ->
                    val on = fired == a.label
                    PmTile(
                        onClick = { a.run(); fired = a.label },
                        modifier = Modifier.weight(1f).height(78.dp),
                        background = if (on) PmColors.IrisBg else PmColors.Surface,
                        border = if (on) PmColors.Iris else PmColors.Border,
                        radius = 20.dp,
                        padding = PaddingValues(6.dp),
                    ) {
                        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
                            Icon(a.icon, contentDescription = null, tint = if (on) PmColors.IrisSoft else PmColors.Iris, modifier = Modifier.size(20.dp))
                            Text(a.label, color = PmColors.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DisconnectButton(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    OutlineButton(
        "Disconnect", onClick = { StreamController.stop(context) }, icon = PmIcons.Power,
        modifier = modifier.fillMaxWidth(), height = 52.dp,
        contentColor = PmColors.Danger, borderColor = PmColors.DangerLine,
    )
}

