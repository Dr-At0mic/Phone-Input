package app.phoneinput.android.ui

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.phoneinput.android.AppSettings
import app.phoneinput.android.stream.LinkState
import app.phoneinput.android.Transport
import app.phoneinput.android.screen.ControlService
import app.phoneinput.android.screen.ScreenModes
import app.phoneinput.android.stream.ScreenChannel
import app.phoneinput.android.stream.StreamController
import app.phoneinput.android.stream.StreamUiState
import app.phoneinput.android.stream.phoneSoundSupported
import app.phoneinput.ui.components.AccentButton
import app.phoneinput.ui.components.IconTile
import app.phoneinput.ui.components.OutlineButton
import app.phoneinput.ui.components.SectionLabel
import app.phoneinput.ui.components.SwitchRow
import app.phoneinput.ui.icons.PmIcons
import app.phoneinput.ui.theme.PmColors
import app.phoneinput.ui.theme.PmRadius
import app.phoneinput.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Screen: the computer's screen on this phone, this phone's screen on the computer, the phone's
 * sound on the computer, and the one-time setup for full control.
 */
@Composable
fun ScreenHub(stream: StreamUiState, settings: AppSettings, onOpenPcScreen: () -> Unit) {
    val context = LocalContext.current
    // Developer settings change outside the app: re-read them whenever the app comes back.
    var refresh by remember { mutableIntStateOf(0) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) { lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { refresh++ } }
    val usb = remember(refresh) { ScreenModes.usbDebugging(context) }
    val wireless = remember(refresh) { ScreenModes.wirelessDebugging(context) }
    // Some phones (and emulators) report debugging on with the developer options flag off.
    val dev = remember(refresh) { ScreenModes.developerOptions(context) } || usb || wireless
    val controlAvailable = remember { ControlService.available(context) }
    val controlOn = remember(refresh) { ControlService.enabled(context) }
    val preferBasic by settings.preferBasicScreen.state.collectAsState()
    val host = stream.host
    val bluetooth = host?.transport == Transport.Bluetooth
    val live = stream.link == LinkState.Live
    var trusted by remember(refresh, stream.screenAsk, host) { mutableStateOf(host != null && settings.screenTrusted(host.name)) }
    val basic = preferBasic || !(usb || wireless)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(stringResource(Res.string.common_dest_screen), color = PmColors.Text, fontSize = 32.sp, fontWeight = FontWeight.SemiBold)
        if (bluetooth) {
            Text(stringResource(Res.string.screen_bluetooth_warning), color = PmColors.Warn, fontSize = 14.sp)
        }

        BigCard(
            icon = PmIcons.Monitor,
            title = stringResource(Res.string.screen_see_computer_screen),
            body = stringResource(Res.string.screen_use_computer_from_here),
        ) {
            AccentButton(stringResource(Res.string.screen_open), onClick = onOpenPcScreen, enabled = live && !bluetooth, height = 44.dp, container = PmColors.Iris, content = PmColors.OnIris)
        }

        BigCard(
            icon = PmIcons.Phone,
            title = stringResource(Res.string.screen_show_phone_on_computer),
            body = when {
                stream.screenShared -> stringResource(Res.string.screen_shown_now)
                !basic -> stringResource(Res.string.screen_full_control_usb_wifi, stringResource(if (usb && wireless) Res.string.screen_usb_or_wifi else if (wireless) Res.string.common_transport_wifi else Res.string.screen_usb_cable))
                controlAvailable && controlOn -> stringResource(Res.string.screen_basic_computer_tap)
                controlAvailable -> stringResource(Res.string.screen_basic_view_phoneinput)
                else -> stringResource(Res.string.screen_basic_view_debugging)
            },
        ) {
            AccentButton(
                if (stream.screenShared) stringResource(Res.string.screen_shown) else stringResource(Res.string.screen_show_on_computer),
                onClick = { ScreenChannel.offer() },
                enabled = live && !bluetooth && !stream.screenShared,
                height = 44.dp,
                container = PmColors.Iris,
                content = PmColors.OnIris,
            )
        }

        if (phoneSoundSupported) {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(PmRadius.Tile)).background(PmColors.Surface).border(1.dp, PmColors.Border, RoundedCornerShape(PmRadius.Tile))) {
                SwitchRow(
                    title = stringResource(Res.string.screen_phone_sound_computer),
                    subtitle = when {
                        stream.phoneSoundOn -> stringResource(Res.string.screen_playing_computer_speakers)
                        stream.phoneSound -> stringResource(Res.string.common_starting)
                        stream.phoneSoundMessage != null -> stream.phoneSoundMessage
                        else -> stringResource(Res.string.screen_media_some_apps_disallow)
                    },
                    checked = stream.phoneSound,
                    onCheckedChange = StreamController::setPhoneSound,
                )
            }
        }

        SectionLabel(stringResource(Res.string.screen_full_control_setup), Modifier.padding(top = 6.dp))
        Text(
            stringResource(Res.string.screen_setup_once_explanation),
            color = PmColors.TextMuted,
            fontSize = 13.sp,
        )
        CheckRow(
            done = dev,
            title = stringResource(Res.string.screen_developer_options),
            body = stringResource(Res.string.screen_build_number_steps),
            action = if (!dev) stringResource(Res.string.screen_open) to { context.startActivity(Intent(Settings.ACTION_DEVICE_INFO_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } else null,
        )
        if (Build.VERSION.SDK_INT >= 30) {
            CheckRow(
                done = wireless,
                title = stringResource(Res.string.screen_wireless_debugging),
                body = if (wireless) {
                    stringResource(Res.string.screen_wireless_on_pair_qr)
                } else {
                    stringResource(Res.string.screen_wireless_enable_instructions)
                },
                action = if (dev) stringResource(Res.string.screen_open) to { openDeveloperOptions(context, "toggle_adb_wireless") } else null,
            )
        }
        CheckRow(
            done = usb,
            title = stringResource(Res.string.screen_usb_debugging),
            body = stringResource(Res.string.screen_usb_enable_instructions),
            action = if (dev && !usb) stringResource(Res.string.screen_open) to { openDeveloperOptions(context, "enable_adb") } else null,
        )
        if (controlAvailable) {
            SectionLabel(stringResource(Res.string.screen_basic_mode), Modifier.padding(top = 6.dp))
            CheckRow(
                done = controlOn,
                title = stringResource(Res.string.screen_phoneinput_control),
                body = stringResource(Res.string.screen_accessibility_control_instructions),
                action = if (!controlOn) stringResource(Res.string.screen_open) to { openAccessibilitySettings(context) } else null,
            )
            // Android 13+ greys the switch out for apps that didn't come from a store, until this is done.
            if (!controlOn && Build.VERSION.SDK_INT >= 33) {
                CheckRow(
                    done = false,
                    title = stringResource(Res.string.screen_switch_greyed_out),
                    body = stringResource(Res.string.screen_restricted_settings_instructions),
                    action = stringResource(Res.string.screen_app_info) to {
                        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", context.packageName, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    },
                )
            }
        }
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(PmRadius.Tile)).background(PmColors.Surface).border(1.dp, PmColors.Border, RoundedCornerShape(PmRadius.Tile))) {
            SwitchRow(
                title = stringResource(Res.string.screen_always_basic_mode),
                subtitle = stringResource(Res.string.screen_even_debugging_on),
                checked = preferBasic,
                onCheckedChange = settings.preferBasicScreen::set,
            )
        }
        if (trusted && host != null) {
            CheckRow(
                done = true,
                title = stringResource(Res.string.screen_allowed_without_asking),
                body = stringResource(Res.string.screen_host_can_show_without_asking, if (host.transport == app.phoneinput.android.Transport.Usb) stringResource(Res.string.screen_usb_computer) else host.name),
                action = stringResource(Res.string.screen_ask_again) to {
                    settings.setScreenTrusted(host.name, false)
                    trusted = false
                },
            )
        }
    }
}

/** Developer options, scrolled to one of its switches where the phone's Settings app supports it. */
private fun openDeveloperOptions(context: android.content.Context, key: String) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(":settings:fragment_args_key", key)
                .putExtra(":settings:show_fragment_args", android.os.Bundle().apply { putString(":settings:fragment_args_key", key) }),
        )
    }
}

@Composable
private fun BigCard(icon: ImageVector, title: String, body: String, action: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(PmRadius.Hero)).background(PmColors.Surface)
            .border(1.dp, PmColors.Border, RoundedCornerShape(PmRadius.Hero)).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            IconTile(icon, size = 48.dp, tint = PmColors.Iris, background = PmColors.IrisBg)
            Text(title, color = PmColors.Text, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        }
        Text(body, color = PmColors.TextMuted, fontSize = 14.sp)
        action()
    }
}

@Composable
private fun CheckRow(done: Boolean, title: String, body: String, action: Pair<String, () -> Unit>?) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(PmRadius.Tile)).background(PmColors.Surface)
            .border(1.dp, PmColors.Border, RoundedCornerShape(PmRadius.Tile)).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(26.dp).clip(CircleShape).background(if (done) PmColors.Accent else Color.Transparent)
                .border(1.5.dp, if (done) PmColors.Accent else PmColors.BorderStrong, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (done) Icon(PmIcons.Check, contentDescription = stringResource(Res.string.screen_done), tint = PmColors.OnAccent, modifier = Modifier.size(16.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = PmColors.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(body, color = PmColors.TextMuted, fontSize = 12.sp)
        }
        action?.let { (label, onClick) -> OutlineButton(label, onClick = onClick, height = 38.dp) }
    }
}
