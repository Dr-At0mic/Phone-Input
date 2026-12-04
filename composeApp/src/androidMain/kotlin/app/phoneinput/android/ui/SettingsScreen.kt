package app.phoneinput.android.ui

import app.phoneinput.ui.components.rise
import app.phoneinput.ui.theme.PmRadius
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.phoneinput.android.AppSettings
import app.phoneinput.android.MicSource
import app.phoneinput.BuildConfig
import app.phoneinput.android.update.AppUpdates
import app.phoneinput.ui.components.summary
import app.phoneinput.update.UpdateState
import androidx.compose.ui.platform.LocalContext
import app.phoneinput.audio.NoiseSuppression
import app.phoneinput.ui.components.BarIconButton
import app.phoneinput.ui.components.NavRow
import app.phoneinput.ui.components.RowDivider
import app.phoneinput.ui.components.SectionLabel
import app.phoneinput.ui.components.SwitchRow
import app.phoneinput.ui.icons.PmIcons
import app.phoneinput.ui.theme.PmColors

@Composable
fun SettingsScreen(settings: AppSettings, onBack: () -> Unit, onGuide: () -> Unit) {
    val mic by settings.micSource.collectAsState()
    val ns by settings.noiseSuppression.collectAsState()
    val aec by settings.echoCancellation.state.collectAsState()
    val agc by settings.autoGain.state.collectAsState()
    val reconnect by settings.autoReconnect.state.collectAsState()
    val compression by settings.compression.state.collectAsState()
    val screenOn by settings.keepScreenOn.state.collectAsState()
    val restore by settings.restoreState.state.collectAsState()
    val pointer by settings.pointerSpeed.state.collectAsState()
    val scroll by settings.scrollSpeed.state.collectAsState()
    val natural by settings.naturalScroll.state.collectAsState()
    val tapClick by settings.tapToClick.state.collectAsState()
    val clickHaptics by settings.clickHaptics.state.collectAsState()
    val air by settings.airSensitivity.state.collectAsState()
    val liveTyping by settings.liveTyping.state.collectAsState()
    val keyHaptics by settings.keyHaptics.state.collectAsState()
    val uiHaptics by settings.uiHaptics.state.collectAsState()
    val wheelSound by settings.wheelSound.state.collectAsState()
    val savedHosts by settings.savedHosts.collectAsState()
    val autoUpdate by settings.autoUpdate.state.collectAsState()
    val update by AppUpdates.state.collectAsState()
    val context = LocalContext.current
    var nsPickerOpen by remember { mutableStateOf(false) }
    var micPickerOpen by remember { mutableStateOf(false) }

    CollapsingPage("Settings", onBack = onBack) {
      Column(verticalArrangement = Arrangement.spacedBy(22.dp)) {

        Group("Audio", 0, PmColors.Accent) {
            NavRow("Microphone", subtitle = mic.label, onClick = { micPickerOpen = true })
            RowDivider()
            SwitchRow(
                "Compression",
                compression,
                settings.compression::set,
                subtitle = if (compression) "Opus, 48 kHz mono · 8× less data, steadier over USB and Bluetooth" else "Uncompressed 48 kHz 16-bit PCM",
            )
            RowDivider()
            NavRow("Noise suppression", subtitle = "${ns.label}: ${ns.description}", onClick = { nsPickerOpen = true })
            RowDivider()
            SwitchRow("Echo cancellation", aec, settings.echoCancellation::set, subtitle = "Use when the computer plays sound out loud")
            RowDivider()
            SwitchRow("Automatic gain", agc, settings.autoGain::set, subtitle = "Keeps your voice at a steady level")
        }

        Group("When muted", 1, PmColors.Warn) {
            MuteSettingsRows(settings)
        }

        Group("Connection", 1) {
            SwitchRow("Reconnect automatically", reconnect, settings.autoReconnect::set, subtitle = "Keep trying if the Wi-Fi drops")
            RowDivider()
            SwitchRow("Restore what was on", restore, settings.restoreState::set, subtitle = "Turn the mic and speaker back on as they were last time")
            RowDivider()
            NavRow("Saved computers", subtitle = if (savedHosts.isEmpty()) "None yet" else "${savedHosts.size} saved · edit or remove them from the home screen")
        }

        Group("Mouse", 2, PmColors.Iris) {
            SliderRow("Pointer speed", pointer, settings.pointerSpeed.range, settings.pointerSpeed::set, "%.1f×".format(pointer))
            RowDivider()
            SliderRow("Scroll speed", scroll, settings.scrollSpeed.range, settings.scrollSpeed::set, "%.1f×".format(scroll))
            RowDivider()
            SwitchRow("Natural scrolling", natural, settings.naturalScroll::set, subtitle = "Content follows your fingers, like on the phone")
            RowDivider()
            SwitchRow("Tap to click", tapClick, settings.tapToClick::set, subtitle = "Tap: left click · two-finger tap: right click")
            RowDivider()
            SwitchRow("Vibrate on click and scroll", clickHaptics, settings.clickHaptics::set, subtitle = "Clicks, scroll steps and drags")
            RowDivider()
            SwitchRow("Scroll wheel sound", wheelSound, settings.wheelSound::set, subtitle = "A soft click per notch. Your mic may pick it up")
            RowDivider()
            SliderRow("Air mouse sensitivity", air, settings.airSensitivity.range, settings.airSensitivity::set, "%.0f".format(air))
        }

        Group("Keyboard", 3, PmColors.Iris) {
            SwitchRow(
                "Live typing",
                liveTyping,
                settings.liveTyping::set,
                subtitle = if (liveTyping) "Each key goes to the computer as you type" else "The line is sent when you press Enter",
            )
            RowDivider()
            SwitchRow("Vibrate on PC keys", keyHaptics, settings.keyHaptics::set)
        }

        Group("While streaming", 4) {
            SwitchRow("Keep screen on", screenOn, settings.keepScreenOn::set, subtitle = "Streaming continues with the screen off")
            RowDivider()
            SwitchRow("Vibrate on actions", uiHaptics, settings.uiHaptics::set, subtitle = "Mute, switches, modes, slider ends, connected and connection lost")
        }

        Group("Help", 5) {
            NavRow("User guide", subtitle = "Connecting, mic, speaker, mouse and keyboard", onClick = onGuide)
            RowDivider()
            NavRow("Get the computer app", subtitle = "Send the Windows / Linux download link", onClick = { shareDownloadLink(context) })
        }

        Group("Updates", 6) {
            if (AppUpdates.selfUpdate) {
                SwitchRow("Update automatically", autoUpdate, settings.autoUpdate::set, subtitle = "Check when the app opens and download on Wi-Fi")
                RowDivider()
                NavRow(
                    "PhoneInput ${AppUpdates.currentVersion ?: "dev"}",
                    subtitle = update.summary(),
                    onClick = { if (update !is UpdateState.Disabled) AppUpdates.check(context) },
                )
            } else {
                NavRow("PhoneInput ${BuildConfig.VERSION_NAME}", subtitle = "Updates come from Google Play")
            }
        }

        Text(
            "Noise suppression runs inside PhoneInput, so it works on every phone. Echo cancellation and automatic gain use your phone's own effects, which some phones ignore.",
            color = PmColors.TextMuted,
            fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
      }
    }

    if (nsPickerOpen) {
        ChoiceDialog(
            title = "Noise suppression",
            options = NoiseSuppression.entries,
            current = ns,
            label = { it.label },
            description = { it.description },
            onPick = {
                settings.setNoiseSuppression(it)
                nsPickerOpen = false
            },
            onDismiss = { nsPickerOpen = false },
        )
    }

    if (micPickerOpen) {
        MicSourceDialog(current = mic, onPick = {
            settings.setMicSource(it)
            micPickerOpen = false
        }, onDismiss = { micPickerOpen = false })
    }
}

@Composable
private fun SliderRow(title: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit, valueText: String) {
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = PmColors.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Text(valueText, color = PmColors.TextMuted, fontSize = 14.sp, fontFamily = app.phoneinput.ui.theme.PmMono)
        }
        Slider(value = value, onValueChange = withEdgeFeel(value, range, onChange), valueRange = range, colors = pmSliderColors(), modifier = Modifier.semantics { contentDescription = title })
    }
}

@Composable
private fun Group(title: String, index: Int, tint: androidx.compose.ui.graphics.Color? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.rise(index), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (tint != null) {
                androidx.compose.foundation.layout.Box(Modifier.padding(end = 8.dp).size(6.dp).clip(androidx.compose.foundation.shape.CircleShape).background(tint))
            }
            SectionLabel(title)
        }
        Column(
            Modifier.clip(RoundedCornerShape(PmRadius.Tile)).background(PmColors.Surface).border(1.dp, PmColors.Border, RoundedCornerShape(PmRadius.Tile)),
            content = content,
        )
    }
}

@Composable
fun MicSourceDialog(current: MicSource, onPick: (MicSource) -> Unit, onDismiss: () -> Unit) {
    ChoiceDialog("Microphone", MicSource.entries, current, { it.label }, { it.description }, onPick, onDismiss)
}

@Composable
fun <T> ChoiceDialog(
    title: String,
    options: List<T>,
    current: T,
    label: (T) -> String,
    description: (T) -> String,
    onPick: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PmColors.Surface2,
        shape = RoundedCornerShape(PmRadius.Hero),
        title = { Text(title, color = PmColors.Text, fontFamily = app.phoneinput.ui.theme.PmDisplay, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.selectableGroup()) {
                options.forEach { option ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .selectable(selected = option == current, role = Role.RadioButton, onClick = { onPick(option) })
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = option == current,
                            onClick = null,
                            colors = RadioButtonDefaults.colors(selectedColor = PmColors.Accent, unselectedColor = PmColors.TextMuted),
                        )
                        Column(Modifier.padding(start = 12.dp)) {
                            Text(label(option), color = PmColors.Text, fontSize = 16.sp)
                            Text(description(option), color = PmColors.TextMuted, fontSize = 13.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done", color = PmColors.Accent, fontWeight = FontWeight.Bold) }
        },
    )
}
