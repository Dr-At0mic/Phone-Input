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
import app.phoneinput.android.AudioQuality
import app.phoneinput.ui.AppLanguage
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
import app.phoneinput.generated.resources.*
import app.phoneinput.protocol.ReconnectPolicy
import org.jetbrains.compose.resources.stringResource

@Composable
fun SettingsScreen(settings: AppSettings, onBack: () -> Unit, onGuide: () -> Unit) {
    val mic by settings.micSource.collectAsState()
    val ns by settings.noiseSuppression.collectAsState()
    val aec by settings.echoCancellation.state.collectAsState()
    val agc by settings.autoGain.state.collectAsState()
    val reconnect by settings.autoReconnect.state.collectAsState()
    val reconnectLimit by settings.reconnectLimitMinutes.state.collectAsState()
    var reconnectPickerOpen by remember { mutableStateOf(false) }
    val quality by settings.audioQuality.collectAsState()
    var qualityPickerOpen by remember { mutableStateOf(false) }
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
    var languagePickerOpen by remember { mutableStateOf(false) }
    val language = remember { app.phoneinput.android.AppLocale.current(context) }
    val backgroundRestricted = rememberBackgroundRestricted()

    CollapsingPage(stringResource(Res.string.common_settings), onBack = onBack) {
      Column(verticalArrangement = Arrangement.spacedBy(22.dp)) {

        Group(stringResource(Res.string.settings_audio), 0, PmColors.Accent) {
            NavRow(stringResource(Res.string.common_microphone), subtitle = mic.localizedLabel(), onClick = { micPickerOpen = true })
            RowDivider()
            NavRow(stringResource(Res.string.settings_audio_quality), subtitle = quality.label(), onClick = { qualityPickerOpen = true })
            RowDivider()
            NavRow(stringResource(Res.string.settings_noise_suppression), subtitle = stringResource(
                Res.string.settings_ns_value,
                stringResource(when (ns) {
                    NoiseSuppression.Off -> Res.string.common_ns_off
                    NoiseSuppression.Low -> Res.string.settings_ns_light
                    NoiseSuppression.High -> Res.string.settings_ns_strong
                }),
                stringResource(when (ns) {
                    NoiseSuppression.Off -> Res.string.settings_ns_off_desc
                    NoiseSuppression.Low -> Res.string.settings_ns_light_desc
                    NoiseSuppression.High -> Res.string.settings_ns_strong_desc
                }),
            ), onClick = { nsPickerOpen = true })
            RowDivider()
            SwitchRow(stringResource(Res.string.common_echo_cancellation), aec, settings.echoCancellation::set, subtitle = stringResource(Res.string.settings_echo_summary))
            RowDivider()
            SwitchRow(stringResource(Res.string.settings_automatic_gain), agc, settings.autoGain::set, subtitle = stringResource(Res.string.settings_gain_summary))
        }

        Group(stringResource(Res.string.settings_muting), 1, PmColors.Warn) {
            MuteSettingsRows(settings)
        }

        Group(stringResource(Res.string.settings_connection), 1) {
            SwitchRow(stringResource(Res.string.settings_reconnect), reconnect, settings.autoReconnect::set, subtitle = stringResource(Res.string.settings_reconnect_summary))
            if (reconnect) {
                RowDivider()
                NavRow(
                    stringResource(Res.string.settings_reconnect_limit),
                    subtitle = reconnectLimitLabel(reconnectLimit.toInt()),
                    onClick = { reconnectPickerOpen = true },
                )
            }
            RowDivider()
            SwitchRow(stringResource(Res.string.settings_restore), restore, settings.restoreState::set, subtitle = stringResource(Res.string.settings_restore_summary))
            RowDivider()
            NavRow(stringResource(Res.string.settings_saved_computers), subtitle = if (savedHosts.isEmpty()) stringResource(Res.string.settings_none_yet) else stringResource(Res.string.settings_saved_computers_summary, savedHosts.size))
        }

        Group(stringResource(Res.string.common_mouse), 2, PmColors.Iris) {
            SliderRow(stringResource(Res.string.settings_pointer_speed), pointer, settings.pointerSpeed.range, settings.pointerSpeed::set, "%.1f×".format(pointer))
            RowDivider()
            SliderRow(stringResource(Res.string.settings_scroll_speed), scroll, settings.scrollSpeed.range, settings.scrollSpeed::set, "%.1f×".format(scroll))
            RowDivider()
            SwitchRow(stringResource(Res.string.settings_natural_scrolling), natural, settings.naturalScroll::set, subtitle = stringResource(Res.string.settings_natural_summary))
            RowDivider()
            SwitchRow(stringResource(Res.string.settings_tap_to_click), tapClick, settings.tapToClick::set, subtitle = stringResource(Res.string.settings_tap_summary))
            RowDivider()
            SwitchRow(stringResource(Res.string.settings_click_haptics), clickHaptics, settings.clickHaptics::set, subtitle = stringResource(Res.string.settings_click_haptics_summary))
            RowDivider()
            SwitchRow(stringResource(Res.string.settings_wheel_sound), wheelSound, settings.wheelSound::set, subtitle = stringResource(Res.string.settings_wheel_summary))
            RowDivider()
            SliderRow(stringResource(Res.string.settings_air_sensitivity), air, settings.airSensitivity.range, settings.airSensitivity::set, "%.0f".format(air))
        }

        Group(stringResource(Res.string.common_keyboard), 3, PmColors.Iris) {
            SwitchRow(
                stringResource(Res.string.settings_live_typing),
                liveTyping,
                settings.liveTyping::set,
                subtitle = if (liveTyping) stringResource(Res.string.settings_live_typing_on) else stringResource(Res.string.settings_live_typing_off),
            )
            RowDivider()
            SwitchRow(stringResource(Res.string.settings_key_haptics), keyHaptics, settings.keyHaptics::set)
        }

        Group(stringResource(Res.string.settings_streaming), 4) {
            SwitchRow(stringResource(Res.string.settings_keep_screen_on), screenOn, settings.keepScreenOn::set, subtitle = stringResource(Res.string.settings_keep_screen_summary))
            RowDivider()
            SwitchRow(stringResource(Res.string.settings_ui_haptics), uiHaptics, settings.uiHaptics::set, subtitle = stringResource(Res.string.settings_ui_haptics_summary))
            RowDivider()
            NavRow(
                stringResource(Res.string.settings_background),
                subtitle = stringResource(if (backgroundRestricted) Res.string.settings_background_off else Res.string.settings_background_on),
                onClick = { app.phoneinput.android.BackgroundRun.request(context) },
            )
        }

        Group(stringResource(Res.string.common_language), 5) {
            NavRow(stringResource(Res.string.common_language), subtitle = language.label(), onClick = { languagePickerOpen = true })
        }

        Group(stringResource(Res.string.settings_help), 5) {
            NavRow(stringResource(Res.string.settings_user_guide), subtitle = stringResource(Res.string.settings_guide_summary), onClick = onGuide)
            RowDivider()
            NavRow(stringResource(Res.string.settings_get_computer_app), subtitle = stringResource(Res.string.settings_get_computer_summary), onClick = { shareDownloadLink(context) })
        }

        Group(stringResource(Res.string.settings_updates), 6) {
            if (AppUpdates.selfUpdate) {
                SwitchRow(stringResource(Res.string.common_auto_update), autoUpdate, settings.autoUpdate::set, subtitle = stringResource(Res.string.settings_auto_update_summary))
                RowDivider()
                NavRow(
                    stringResource(Res.string.settings_version, AppUpdates.currentVersion ?: stringResource(Res.string.settings_dev)),
                    subtitle = update.summary(),
                    onClick = { if (update !is UpdateState.Disabled) AppUpdates.check(context) },
                )
            } else {
                NavRow(stringResource(Res.string.settings_version, BuildConfig.VERSION_NAME), subtitle = stringResource(if (BuildConfig.STORE == "fdroid") Res.string.settings_fdroid_updates else Res.string.settings_google_play_updates))
            }
        }

        Text(
            stringResource(Res.string.settings_audio_note),
            color = PmColors.TextMuted,
            fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
      }
    }

    if (nsPickerOpen) {
        ChoiceDialog(
            title = stringResource(Res.string.settings_noise_suppression),
            options = NoiseSuppression.entries,
            current = ns,
            label = { option -> stringResource(when (option) {
                NoiseSuppression.Off -> Res.string.common_ns_off
                NoiseSuppression.Low -> Res.string.settings_ns_light
                NoiseSuppression.High -> Res.string.settings_ns_strong
            }) },
            description = { option -> stringResource(when (option) {
                NoiseSuppression.Off -> Res.string.settings_ns_off_desc
                NoiseSuppression.Low -> Res.string.settings_ns_light_desc
                NoiseSuppression.High -> Res.string.settings_ns_strong_desc
            }) },
            onPick = {
                settings.setNoiseSuppression(it)
                nsPickerOpen = false
            },
            onDismiss = { nsPickerOpen = false },
        )
    }

    if (reconnectPickerOpen) {
        ChoiceDialog(
            title = stringResource(Res.string.settings_reconnect_limit),
            options = ReconnectPolicy.LIMIT_CHOICES,
            current = reconnectLimit.toInt(),
            label = { reconnectLimitLabel(it) },
            description = { minutes ->
                stringResource(if (minutes == 0) Res.string.settings_reconnect_no_limit_desc else Res.string.settings_reconnect_limit_desc)
            },
            onPick = {
                settings.reconnectLimitMinutes.set(it.toFloat())
                reconnectPickerOpen = false
            },
            onDismiss = { reconnectPickerOpen = false },
        )
    }

    if (qualityPickerOpen) {
        ChoiceDialog(
            title = stringResource(Res.string.settings_audio_quality),
            options = AudioQuality.entries,
            current = quality,
            label = { it.label() },
            description = { option -> stringResource(when (option) {
                AudioQuality.Standard -> Res.string.settings_compression_on
                AudioQuality.High -> Res.string.settings_quality_high_desc
                AudioQuality.Uncompressed -> Res.string.settings_quality_uncompressed_desc
            }) },
            onPick = {
                settings.setAudioQuality(it)
                qualityPickerOpen = false
            },
            onDismiss = { qualityPickerOpen = false },
        )
    }

    if (micPickerOpen) {
        MicSourceDialog(current = mic, onPick = {
            settings.setMicSource(it)
            micPickerOpen = false
        }, onDismiss = { micPickerOpen = false })
    }

    if (languagePickerOpen) {
        ChoiceDialog(
            stringResource(Res.string.common_language), AppLanguage.entries, language,
            { it.label() },
            { option ->
                if (option == AppLanguage.System) {
                    val system = app.phoneinput.android.AppLocale.systemLocale
                    stringResource(Res.string.settings_language_follow_phone, system.getDisplayName(system))
                } else {
                    option.localizedName()
                }
            },
            onPick = { picked ->
                languagePickerOpen = false
                context.findActivity()?.let { app.phoneinput.android.AppLocale.set(it, picked) }
            },
            onDismiss = { languagePickerOpen = false },
        )
    }
}

/** The picker's label: the language's own name, or "System default". */
@Composable
internal fun AppLanguage.label(): String = if (this == AppLanguage.System) stringResource(Res.string.common_language_system) else nativeName

/** The language's name in the current UI language ("Spanish", "西班牙语"). */
@Composable
internal fun AppLanguage.localizedName(): String = stringResource(when (this) {
    AppLanguage.System -> Res.string.common_language_system
    AppLanguage.English -> Res.string.language_english
    AppLanguage.Spanish -> Res.string.language_spanish
    AppLanguage.PortugueseBrazil -> Res.string.language_portuguese_brazil
    AppLanguage.ChineseSimplified -> Res.string.language_chinese_simplified
    AppLanguage.ChineseTraditional -> Res.string.language_chinese_traditional
})

private tailrec fun android.content.Context.findActivity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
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
internal fun MicSource.localizedLabel(): String = stringResource(when (this) {
    MicSource.Default -> Res.string.settings_mic_default
    MicSource.Voice -> Res.string.settings_mic_voice
    MicSource.Camcorder -> Res.string.settings_mic_camcorder
    MicSource.Unprocessed -> Res.string.settings_mic_raw
})

@Composable
fun MicSourceDialog(current: MicSource, onPick: (MicSource) -> Unit, onDismiss: () -> Unit) {
    ChoiceDialog(
        stringResource(Res.string.common_microphone), MicSource.entries, current,
        { it.localizedLabel() },
        { option -> stringResource(when (option) {
            MicSource.Default -> Res.string.settings_mic_default_desc
            MicSource.Voice -> Res.string.settings_mic_voice_desc
            MicSource.Camcorder -> Res.string.settings_mic_camcorder_desc
            MicSource.Unprocessed -> Res.string.settings_mic_raw_desc
        }) },
        onPick, onDismiss,
    )
}

@Composable
fun <T> ChoiceDialog(
    title: String,
    options: List<T>,
    current: T,
    label: @Composable (T) -> String,
    description: @Composable (T) -> String,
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
                            .padding(horizontal = 4.dp, vertical = 8.dp),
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
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.settings_done), color = PmColors.Accent, fontWeight = FontWeight.Bold) }
        },
    )
}

@Composable
private fun AudioQuality.label(): String = stringResource(when (this) {
    AudioQuality.Standard -> Res.string.settings_quality_standard
    AudioQuality.High -> Res.string.settings_quality_high
    AudioQuality.Uncompressed -> Res.string.settings_quality_uncompressed
})

/** "Stop trying after" value: a number of minutes, or no limit for 0. */
@Composable
private fun reconnectLimitLabel(minutes: Int): String =
    if (minutes <= 0) stringResource(Res.string.settings_reconnect_no_limit) else unmuteDelayLabel(minutes * 60)
