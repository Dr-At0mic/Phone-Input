package app.phoneinput.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.phoneinput.android.AppSettings
import app.phoneinput.android.Transport
import app.phoneinput.android.stream.LinkState
import app.phoneinput.android.stream.StreamController
import app.phoneinput.android.stream.StreamUiState
import app.phoneinput.protocol.InputAccess
import app.phoneinput.protocol.MouseButton
import app.phoneinput.ui.components.BarIconButton
import app.phoneinput.ui.components.OutlineButton
import app.phoneinput.ui.components.PmSwitch
import app.phoneinput.ui.components.SectionLabel
import app.phoneinput.ui.icons.PmIcons
import app.phoneinput.ui.theme.PmColors
import app.phoneinput.ui.theme.PmMono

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

@Composable
fun OverviewScreen(stream: StreamUiState, settings: AppSettings, wide: Boolean, onOpen: (Dest) -> Unit, onSettings: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (wide && maxWidth >= 840.dp) {
            // Tablet landscape: everything on the left, a big touchpad on the right.
            Row(Modifier.fillMaxSize().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(
                    Modifier.width(360.dp).fillMaxHeight().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OverviewHeader(stream, null)
                    FeatureList(stream, settings, onOpen)
                    ShortcutsBlock(stream)
                }
                ControlGate(stream, Modifier.weight(1f).fillMaxHeight()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        TouchpadSurface(settings, Modifier.weight(1f).fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MouseButtonKey("Left", MouseButton.LEFT, Modifier.weight(1f), settings = settings)
                            MouseButtonKey("Middle", MouseButton.MIDDLE, Modifier.weight(0.6f), settings = settings)
                            MouseButtonKey("Right", MouseButton.RIGHT, Modifier.weight(1f), settings = settings)
                        }
                    }
                }
            }
        } else {
            val tiles = maxHeight >= 600.dp && maxWidth < 600.dp || maxWidth >= 600.dp && maxHeight >= 520.dp
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                OverviewHeader(stream, if (wide) null else onSettings)
                if (tiles) FeatureTiles(stream, settings, onOpen) else FeatureList(stream, settings, onOpen)
                ShortcutsBlock(stream)
            }
        }
    }
}

@Composable
private fun OverviewHeader(stream: StreamUiState, onSettings: (() -> Unit)?) {
    val context = LocalContext.current
    val host = stream.host
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(host?.name ?: "Computer", color = PmColors.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val (t, c) = linkStatus(stream)
                Spacer(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(c))
                val transport = host?.transport ?: Transport.WiFi
                val sub = buildString {
                    // The dot already says "connected"; only other states are spelled out.
                    if (stream.link != LinkState.Live && stream.link != LinkState.Standby) append("$t · ")
                    append(transport.label)
                    if (stream.link == LinkState.Live) stream.rttMs?.let { append(" · $it ms") }
                }
                Text(sub, color = PmColors.TextMuted, fontSize = 13.sp, fontFamily = PmMono, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        OutlineButton("Disconnect", onClick = { StreamController.stop(context) }, icon = PmIcons.Power, height = 40.dp, horizontalPadding = 14.dp)
        if (onSettings != null) BarIconButton(PmIcons.Sliders, "Settings", onSettings)
    }
}

private class Feature(
    val dest: Dest,
    val title: String,
    val icon: ImageVector,
    val status: String,
    val on: Boolean,
    /** Mic and speaker have a switch; mouse and keyboard open their screen. */
    val toggle: ((Boolean) -> Unit)?,
)

private fun features(stream: StreamUiState, settings: AppSettings): List<Feature> {
    val control = controlSummary(stream)
    val allowed = stream.inputAccess == InputAccess.Allowed
    return listOf(
        Feature(
            Dest.Mic, "Microphone", if (stream.micOn && !stream.muted) PmIcons.Mic else PmIcons.MicOff,
            when {
                !stream.micOn -> "Off"
                stream.muted -> "Muted"
                stream.link == LinkState.Standby -> "Standby"
                else -> "Live"
            },
            stream.micOn, settings::setMic,
        ),
        Feature(
            Dest.Mic, "Speaker", PmIcons.Speaker,
            when {
                !stream.speaker -> "Off"
                stream.speakerOn -> "Playing computer audio"
                else -> "Starting…"
            },
            stream.speaker, settings::setSpeaker,
        ),
        Feature(Dest.Mouse, "Mouse", PmIcons.Mouse, control, allowed, null),
        Feature(Dest.Keyboard, "Keyboard", PmIcons.Keyboard, control, allowed, null),
    )
}

@Composable
private fun FeatureTiles(stream: StreamUiState, settings: AppSettings, onOpen: (Dest) -> Unit) {
    val list = features(stream, settings)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        list.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { f ->
                    Column(
                        Modifier
                            .weight(1f)
                            .height(132.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (f.on) PmColors.AccentBg else PmColors.Surface)
                            .clickable(role = Role.Button, onClick = { onOpen(f.dest) })
                            .padding(14.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(f.icon, contentDescription = null, tint = if (f.on) PmColors.Accent else PmColors.Text, modifier = Modifier.size(26.dp))
                            Spacer(Modifier.weight(1f))
                            if (f.toggle != null) PmSwitch(f.on, f.toggle) else Icon(PmIcons.Chevron, null, tint = PmColors.TextMuted, modifier = Modifier.size(20.dp))
                        }
                        Column {
                            Text(f.title, color = PmColors.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Text(f.status, color = statusColor(f), fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

private fun statusColor(f: Feature): Color = when (f.status) {
    "Live", "Allowed", "Playing computer audio" -> PmColors.Accent
    "Muted", "Waiting for approval", "Starting…" -> PmColors.Warn
    "Not allowed", "Needs an update on the computer", "Not available" -> PmColors.Danger
    else -> PmColors.TextMuted
}

@Composable
private fun FeatureList(stream: StreamUiState, settings: AppSettings, onOpen: (Dest) -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(16.dp)).background(PmColors.Surface)) {
        features(stream, settings).forEachIndexed { i, f ->
            if (i > 0) Spacer(Modifier.fillMaxWidth().padding(start = 56.dp).height(1.dp).background(PmColors.Border))
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 60.dp)
                    .clickable(role = Role.Button, onClick = { onOpen(f.dest) })
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Icon(f.icon, contentDescription = null, tint = if (f.on) PmColors.Accent else PmColors.Text, modifier = Modifier.size(24.dp))
                Column(Modifier.weight(1f)) {
                    Text(f.title, color = PmColors.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    Text(f.status, color = statusColor(f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (f.toggle != null) PmSwitch(f.on, f.toggle) else Icon(PmIcons.Chevron, null, tint = PmColors.TextMuted, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShortcutsBlock(stream: StreamUiState) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("Shortcuts", Modifier.weight(1f).padding(start = 4.dp))
            if (stream.inputAccess != InputAccess.Allowed) {
                Text("Asks the computer first", color = PmColors.TextMuted, fontSize = 12.sp)
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Shortcuts.forEach { KeyChip(it.label, it.run, height = 40.dp) }
        }
    }
}
