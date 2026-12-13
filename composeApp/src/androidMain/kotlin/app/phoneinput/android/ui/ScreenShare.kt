package app.phoneinput.android.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.phoneinput.android.AppSettings
import app.phoneinput.android.screen.ControlService
import app.phoneinput.android.stream.ScreenChannel
import app.phoneinput.android.stream.StreamController
import app.phoneinput.android.stream.StreamUiState
import app.phoneinput.ui.components.AccentButton
import app.phoneinput.ui.components.IconTile
import app.phoneinput.ui.components.OutlineButton
import app.phoneinput.ui.components.PulseDot
import app.phoneinput.ui.components.SwitchRow
import app.phoneinput.ui.icons.PmIcons
import app.phoneinput.ui.theme.PmColors
import app.phoneinput.ui.theme.PmRadius
import app.phoneinput.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Screen sharing on the phone: the question when the computer asks to show this screen, and a strip
 * while it's shown ([ScreenShareStrip]), with Pause, Control and Stop. The question covers every
 * connected screen.
 */
@Composable
fun ScreenShareOverlay(stream: StreamUiState, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize()) {
        val ask = stream.screenAsk
        if (ask != null) {
            Box(Modifier.fillMaxSize().background(PmColors.Bg.copy(alpha = 0.72f)).clickable(enabled = false) {})
        }
        AnimatedVisibility(
            visible = ask != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) { AskSheet(stream) }
    }
}

@Composable
private fun AskSheet(stream: StreamUiState) {
    val context = LocalContext.current
    val computer = computerName(stream, stringResource(Res.string.screen_this_computer))
    var control by remember { mutableStateOf(true) }
    var remember by remember { mutableStateOf(false) }
    val basic = remember { app.phoneinput.android.screen.ScreenModes.useBasic(context) }
    val controlReady = remember { !basic || app.phoneinput.android.screen.ControlService.enabled(context) }
    Column(
        Modifier.fillMaxWidth().widthIn(max = 520.dp)
            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .background(PmColors.Surface)
            .border(1.dp, PmColors.Border, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .navigationBarsPadding()
            .padding(horizontal = 22.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            IconTile(PmIcons.Screen, size = 48.dp, tint = PmColors.Iris, background = PmColors.IrisBg)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(Res.string.screen_show_screen_prompt, computer), color = PmColors.Text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Text(stringResource(Res.string.screen_screen_notifications_visible), color = PmColors.TextMuted, fontSize = 13.sp)
            }
        }
        SwitchRow(
            title = stringResource(Res.string.screen_let_use_phone),
            subtitle = stringResource(Res.string.screen_mouse_keyboard_tap_type),
            checked = control,
            onCheckedChange = { control = it },
        )
        if (basic) {
            Text(
                if (control && !controlReady) {
                    stringResource(Res.string.screen_record_screen_enable_control)
                } else {
                    stringResource(Res.string.screen_record_screen_next)
                },
                color = PmColors.TextMuted,
                fontSize = 12.sp,
            )
        }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(PmRadius.Control))
                .toggleable(value = remember, role = Role.Checkbox, onValueChange = { remember = it })
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = remember,
                onCheckedChange = null,
                colors = CheckboxDefaults.colors(checkedColor = PmColors.Iris, uncheckedColor = PmColors.BorderStrong, checkmarkColor = PmColors.OnIris),
            )
            Text(stringResource(Res.string.screen_dont_ask_again_computer, computer), color = PmColors.TextBody, fontSize = 14.sp, modifier = Modifier.padding(start = 8.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlineButton(stringResource(Res.string.common_dont_allow), onClick = { ScreenChannel.answer(allow = false, control = false) }, modifier = Modifier.weight(1f), height = 48.dp)
            AccentButton(
                stringResource(Res.string.common_allow),
                onClick = {
                    if (remember) stream.host?.let { AppSettings.get(context).setScreenTrusted(it.name, true) }
                    ScreenChannel.answer(allow = true, control = control, basic = basic)
                },
                modifier = Modifier.weight(1f),
                height = 48.dp,
                container = PmColors.Iris,
                content = PmColors.OnIris,
            )
        }
    }
}

/** The "screen is shown" strip. It takes its own space above the page, so it never covers cards. */
@Composable
fun ScreenShareStrip(stream: StreamUiState) {
    AnimatedVisibility(
        visible = stream.screenShared,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) { SharedStrip(stream) }
    }
}

@Composable
private fun SharedStrip(stream: StreamUiState) {
    val context = LocalContext.current
    val computer = computerName(stream, stringResource(Res.string.screen_your_computer))
    // Basic mode without the Accessibility service: the computer's clicks can't do anything.
    val blocked = stream.basicSharing && stream.screenControl && !stream.basicControlReady && ControlService.available(context)
    val color = if (stream.screenPaused) PmColors.Warn else PmColors.Iris
    Row(
        Modifier.padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 10.dp).widthIn(max = 560.dp).fillMaxWidth()
            .shadow(12.dp, RoundedCornerShape(PmRadius.Tile))
            .clip(RoundedCornerShape(PmRadius.Tile))
            .background(if (stream.screenPaused) PmColors.WarnBg else PmColors.IrisBg)
            .border(1.dp, if (stream.screenPaused) PmColors.WarnLine else PmColors.IrisLine, RoundedCornerShape(PmRadius.Tile))
            .padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PulseDot(color, pulsing = !stream.screenPaused, size = 8.dp)
        Column(
            Modifier.weight(1f).then(
                if (blocked) Modifier.clickable(role = Role.Button, onClickLabel = stringResource(Res.string.screen_turn_on_phoneinput_control)) { openAccessibilitySettings(context) } else Modifier,
            ),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                if (stream.screenPaused) stringResource(Res.string.screen_sharing_paused) else stringResource(Res.string.screen_screen_shared),
                color = PmColors.Text,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Text(
                computer,
                color = PmColors.TextMuted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                when {
                    blocked -> stringResource(Res.string.screen_cant_control_tap_fix)
                    else -> {
                        val mode = stringResource(if (stream.screenControl) Res.string.screen_can_control else Res.string.common_view_only)
                        stream.screenCode?.let { stringResource(Res.string.common_eyebrow, mode, it.chunked(3).joinToString("\u00A0")) } ?: mode
                    }
                },
                color = if (blocked) PmColors.Warn else PmColors.TextMuted,
                fontSize = 12.sp,
                lineHeight = 15.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        StripButton(if (stream.screenControl) PmIcons.Mouse else PmIcons.Lock, if (stream.screenControl) stringResource(Res.string.screen_make_view_only) else stringResource(Res.string.screen_allow_control)) {
            ScreenChannel.setControl(!stream.screenControl)
        }
        StripButton(if (stream.screenPaused) PmIcons.Play else PmIcons.Pause, if (stream.screenPaused) stringResource(Res.string.common_resume) else stringResource(Res.string.common_pause)) {
            ScreenChannel.setPaused(!stream.screenPaused)
        }
        StripButton(PmIcons.Stop, stringResource(Res.string.screen_stop_sharing), tint = PmColors.Danger) { ScreenChannel.stop() }
    }
}

/** Android's Accessibility page, where "PhoneInput control" is turned on. */
internal fun openAccessibilitySettings(context: android.content.Context) {
    runCatching {
        context.startActivity(android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

@Composable
private fun StripButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, tint: androidx.compose.ui.graphics.Color = PmColors.Text, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(PmColors.Bg.copy(alpha = 0.5f))
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
    }
}

/** The computer's name; over USB the saved name is the cable's ("USB cable"), so a plain phrase instead. */
private fun computerName(stream: StreamUiState, fallback: String): String {
    val host = stream.host ?: return fallback
    return if (host.transport == app.phoneinput.android.Transport.Usb) fallback else host.name
}

/** Shown once after the computer stops with a reason (e.g. adb lost the phone). */
@Composable
fun ScreenStoppedNote(stream: StreamUiState) {
    val message = stream.screenMessage ?: return
    if (stream.screenShared) return
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(PmRadius.Control)).background(PmColors.DangerBg)
            .border(1.dp, PmColors.DangerLine, RoundedCornerShape(PmRadius.Control))
            .clickable { StreamController.clearScreenMessage() }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(PmIcons.Alert, contentDescription = null, tint = PmColors.Danger, modifier = Modifier.size(18.dp))
        Text(stringResource(Res.string.screen_screen_sharing_stopped, message), color = PmColors.Text, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Icon(PmIcons.Close, contentDescription = stringResource(Res.string.screen_dismiss), tint = PmColors.TextMuted, modifier = Modifier.size(16.dp))
    }
}
