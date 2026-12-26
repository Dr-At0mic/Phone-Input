package app.phoneinput.desktop.ui

import app.phoneinput.protocol.InputAccess
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.phoneinput.audio.AudioLevels
import app.phoneinput.audio.Formats
import app.phoneinput.desktop.DesktopController
import app.phoneinput.desktop.DesktopLocale
import app.phoneinput.ui.AppLanguage
import app.phoneinput.desktop.DesktopState
import app.phoneinput.desktop.audio.InstallState
import app.phoneinput.audio.LinkQuality
import app.phoneinput.ui.components.BufferModePicker
import app.phoneinput.ui.components.LinkKind
import app.phoneinput.ui.components.LinkQualityLine
import app.phoneinput.ui.components.UpdateBanner
import app.phoneinput.ui.components.summary
import app.phoneinput.update.UpdateState
import app.phoneinput.desktop.net.StreamServer
import app.phoneinput.desktop.pad.ViGEmInstaller
import app.phoneinput.desktop.win.StorePackage
import app.phoneinput.protocol.PhoneInputProtocol
import app.phoneinput.ui.components.AccentButton
import app.phoneinput.ui.components.Banner
import app.phoneinput.ui.components.LevelMeter
import app.phoneinput.ui.components.OutlineButton
import app.phoneinput.ui.components.PmCard
import app.phoneinput.ui.components.RoundIconButton
import app.phoneinput.ui.components.SectionLabel
import app.phoneinput.ui.components.StatusChip
import app.phoneinput.ui.components.SwitchRow
import app.phoneinput.ui.icons.PmIcons
import app.phoneinput.ui.theme.PmColors
import app.phoneinput.ui.theme.PmMono
import kotlin.math.roundToInt
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.graphicsLayer
import app.phoneinput.ui.components.PadSafetyContent
import app.phoneinput.gamepad.PadGames
import androidx.compose.material3.AlertDialog
import app.phoneinput.ui.components.IconTile
import app.phoneinput.ui.components.PulseDot
import app.phoneinput.ui.components.PulseRings
import app.phoneinput.ui.components.rise
import app.phoneinput.ui.theme.PmDisplay
import app.phoneinput.ui.theme.PmMotion
import app.phoneinput.ui.theme.PmRadius
import app.phoneinput.desktop.audio.MicTarget
import app.phoneinput.desktop.audio.VirtualMicStatus
import app.phoneinput.generated.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
private fun VirtualMicStatus.displayName(): String = when {
    this == VirtualMicStatus.Checking -> stringResource(Res.string.update_checking)
    !ready && helpUrl != null -> stringResource(Res.string.desktop_driver_missing)
    else -> deviceName
}

/** Small status pill shown in the title bar. */
@Composable
fun TitleStatus(state: DesktopState) {
    val active = state.active
    val (text, color) = when {
        active != null && state.muted -> stringResource(Res.string.desktop_muted_name, active.name) to PmColors.Warn
        active != null -> stringResource(Res.string.desktop_live_name, active.name) to PmColors.Accent
        !state.virtualMic.ready -> state.virtualMic.displayName() to PmColors.Warn
        else -> stringResource(Res.string.desktop_waiting) to PmColors.TextMuted
    }
    Row(
        Modifier.clip(CircleShape).background(color.copy(alpha = 0.12f)).border(1.dp, color.copy(alpha = 0.28f), CircleShape).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PulseDot(color, pulsing = active != null && !state.muted, size = 7.dp)
        Text(text, color = if (color == PmColors.TextMuted) PmColors.TextMuted else color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 260.dp))
    }
}

@Composable
fun DesktopRoot(state: DesktopState, controller: DesktopController) {
    var showQr by remember { mutableStateOf(false) }
    var showWireless by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        DesktopLayout(state, controller, onShowQr = { showQr = true }, onWireless = { showWireless = true })
        if (showQr) QrOverlay(state, onClose = { showQr = false })
        if (showWireless) WirelessOverlay(state, controller, onClose = { showWireless = false })
    }
}

@Composable
private fun DesktopLayout(state: DesktopState, controller: DesktopController, onShowQr: () -> Unit, onWireless: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().background(PmColors.Bg)) {
        if (maxWidth >= 820.dp) {
            Row(Modifier.fillMaxSize()) {
                Sidebar(state, controller, onShowQr, Modifier.width(280.dp).fillMaxHeight())
                Box(Modifier.width(1.dp).fillMaxHeight().background(PmColors.Border))
                MainPane(state, controller, onWireless, Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()))
            }
        } else {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                Sidebar(state, controller, onShowQr, Modifier.fillMaxWidth(), scroll = false)
                Box(Modifier.fillMaxWidth().height(1.dp).background(PmColors.Border))
                MainPane(state, controller, onWireless, Modifier.fillMaxWidth())
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Sidebar: device switcher + this computer

@Composable
private fun Sidebar(state: DesktopState, controller: DesktopController, onShowQr: () -> Unit, modifier: Modifier, scroll: Boolean = true) {
    Column(modifier.background(PmColors.Bg).padding(horizontal = 14.dp, vertical = 18.dp)) {
        Column(
            (if (scroll) Modifier.weight(1f).verticalScroll(rememberScrollState()) else Modifier).fillMaxWidth().selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(Modifier.padding(start = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                SectionLabel(stringResource(Res.string.desktop_phones), Modifier.weight(1f))
                if (state.connected.size > 1) Text(stringResource(Res.string.desktop_switch_shortcut, state.connected.size.coerceAtMost(9)), color = PmColors.TextFaint, fontSize = 11.sp, fontFamily = PmMono)
            }
            if (state.connected.isEmpty()) {
                Text(
                    stringResource(Res.string.desktop_no_devices),
                    color = PmColors.TextMuted,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }
            state.connected.forEachIndexed { i, device ->
                DeviceRow(device, index = i, level = state.deviceLevels[device.sessionId], muted = state.muted, onSelect = { controller.select(device.sessionId) })
            }
            val recent = state.devices.filter { !it.connected }
            if (recent.isNotEmpty()) {
                Row(Modifier.padding(start = 6.dp, end = 6.dp, top = 14.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    SectionLabel(stringResource(Res.string.desktop_recent), Modifier.weight(1f))
                    TextLink(stringResource(Res.string.desktop_clear), onClick = controller::clearRecent)
                }
                recent.forEach { RecentRow(it, onForget = { controller.forgetRecent(it.sessionId) }) }
            }
        }
        ThisComputer(state, controller, onShowQr)
    }
}

@Composable
private fun DeviceRow(device: StreamServer.Device, index: Int, level: Float?, muted: Boolean, onSelect: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val bg = when {
        device.active -> PmColors.LiveBg
        hovered -> PmColors.Surface
        else -> Color.Transparent
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .border(1.dp, if (device.active) PmColors.AccentLine else if (hovered) PmColors.Border else Color.Transparent, RoundedCornerShape(16.dp))
            .selectable(selected = device.active, interactionSource = interaction, indication = null, role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(if (device.active) PmColors.AccentBg else PmColors.Surface2),
            contentAlignment = Alignment.Center,
        ) {
            Icon(PmIcons.Phone, contentDescription = null, tint = if (device.active) PmColors.Accent else PmColors.TextMuted, modifier = Modifier.size(18.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(device.name, color = PmColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    device.active && muted -> Text(stringResource(Res.string.desktop_active_muted), color = PmColors.Warn, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    device.active -> Text(stringResource(Res.string.desktop_active_mic), color = PmColors.Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    else -> Text(stringResource(Res.string.common_standby), color = PmColors.TextMuted, fontSize = 12.sp)
                }
                when (device.transport) {
                    app.phoneinput.desktop.net.Transport.Usb ->
                        Icon(PmIcons.Usb, contentDescription = stringResource(Res.string.common_transport_usb), tint = PmColors.TextMuted, modifier = Modifier.size(12.dp))
                    app.phoneinput.desktop.net.Transport.Bluetooth ->
                        Icon(PmIcons.Bluetooth, contentDescription = stringResource(Res.string.common_transport_bluetooth), tint = PmColors.TextMuted, modifier = Modifier.size(12.dp))
                    app.phoneinput.desktop.net.Transport.Browser ->
                        Icon(PmIcons.Link, contentDescription = stringResource(Res.string.common_transport_browser), tint = PmColors.TextMuted, modifier = Modifier.size(12.dp))
                    app.phoneinput.desktop.net.Transport.WiFi -> Unit
                }
                if (device.control == InputAccess.Allowed) {
                    Icon(PmIcons.Mouse, contentDescription = stringResource(Res.string.desktop_controls), tint = PmColors.Iris, modifier = Modifier.size(12.dp))
                }
                if (device.speaker) {
                    Icon(PmIcons.Speaker, contentDescription = stringResource(Res.string.desktop_playing), tint = PmColors.Accent, modifier = Modifier.size(12.dp))
                }
                MiniMeter(level, active = device.active, modifier = Modifier.weight(1f))
            }
        }
        if (index < 9) {
            Text(
                "${index + 1}",
                color = PmColors.TextMuted,
                fontSize = 11.sp,
                fontFamily = PmMono,
                modifier = Modifier.clip(RoundedCornerShape(5.dp)).border(1.dp, PmColors.Border, RoundedCornerShape(5.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun MiniMeter(levelDb: Float?, active: Boolean, modifier: Modifier) {
    val v = AudioLevels.toMeter(levelDb ?: AudioLevels.FLOOR_DB)
    Box(modifier.height(4.dp).clip(CircleShape).background(PmColors.Border)) {
        Box(
            Modifier.fillMaxHeight().fillMaxWidth(v.coerceIn(0.02f, 1f))
                .background(if (active) PmColors.Accent else PmColors.TextMuted.copy(alpha = 0.6f)),
        )
    }
}

@Composable
private fun RecentRow(device: StreamServer.Device, onForget: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 12.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(PmIcons.Phone, contentDescription = null, tint = PmColors.TextMuted.copy(alpha = 0.7f), modifier = Modifier.size(16.dp))
        Column(Modifier.weight(1f)) {
            Text(device.name, color = PmColors.TextMuted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(device.address, color = PmColors.TextMuted.copy(alpha = 0.75f), fontSize = 11.sp, fontFamily = PmMono)
        }
        RoundIconButton(PmIcons.Close, stringResource(Res.string.desktop_forget, device.name), onForget, 32.dp, Color.Transparent, PmColors.TextMuted, iconSize = 14.dp)
    }
}

@Composable
private fun ThisComputer(state: DesktopState, controller: DesktopController, onShowQr: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(PmRadius.Tile)).background(PmColors.Surface).border(1.dp, PmColors.Border, RoundedCornerShape(PmRadius.Tile)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        SectionLabel(stringResource(Res.string.desktop_this_computer))
        Text(state.hostName, color = PmColors.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = PmDisplay, maxLines = 1, overflow = TextOverflow.Ellipsis)
        state.addresses.forEach { Text("$it:${PhoneInputProtocol.AUDIO_PORT}", color = PmColors.TextMuted, fontSize = 12.sp, fontFamily = PmMono) }
        if (state.addresses.isEmpty()) Text(stringResource(Res.string.desktop_not_network), color = PmColors.Warn, fontSize = 12.sp)
        val usbReady = state.usb.devices.count { !it.wireless && it.state == app.phoneinput.desktop.net.UsbDevice.State.Ready }
        Text(
            when {
                !state.usb.adbFound -> stringResource(Res.string.desktop_usb_setup)
                usbReady > 0 -> stringResource(if (usbReady > 1) Res.string.desktop_usb_many else Res.string.desktop_usb_one, usbReady)
                else -> stringResource(Res.string.desktop_usb_none)
            },
            color = if (usbReady > 0) PmColors.Accent else PmColors.TextMuted,
            fontSize = 12.sp,
        )
        if (state.bluetooth.supported) {
            Text(
                if (state.bluetooth.listening) stringResource(Res.string.desktop_bluetooth_on) else stringResource(Res.string.desktop_bluetooth_off),
                color = if (state.bluetooth.listening) PmColors.Accent else PmColors.TextMuted,
                fontSize = 12.sp,
            )
        }
        if (state.pairingUri != null) TextLink(stringResource(Res.string.desktop_show_qr), onClick = onShowQr)
        LanguagePicker()
        Text(
            stringResource(
                Res.string.desktop_version, controller.appVersion ?: stringResource(Res.string.settings_dev),
                if (StorePackage.isPackaged) stringResource(Res.string.desktop_store) else state.update.summary(),
            ),
            color = if (state.update is UpdateState.Failed) PmColors.Warn else PmColors.TextMuted,
            fontSize = 12.sp,
        )
        if (StorePackage.isPackaged) {
            TextLink(stringResource(Res.string.desktop_check_updates), onClick = StorePackage::openStorePage)
        } else if (state.update !is UpdateState.Disabled) {
            TextLink(stringResource(Res.string.desktop_check_updates), onClick = controller::checkForUpdates)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Main pane

@Composable
private fun MainPane(state: DesktopState, controller: DesktopController, onWireless: () -> Unit, modifier: Modifier) {
    Column(modifier.padding(28.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        val update = state.update
        val hidden = (update as? UpdateState.Available)?.release?.version ?: (update as? UpdateState.Ready)?.release?.version
        if (hidden == null || hidden != state.dismissedUpdate) {
            UpdateBanner(
                state = update,
                installLabel = stringResource(Res.string.desktop_restart),
                onDownload = controller::downloadUpdate,
                onInstall = controller::installUpdate,
                onOpenPage = controller::openUrl,
                onDismiss = controller::dismissUpdate,
            )
        }
        state.serverError?.let { Banner(it, PmColors.Danger) }
        ShareCards(state, controller)
        state.controlRequests.forEach { key(it.sessionId) { Box(Modifier.rise(0)) { ControlRequest(it, controller) } } }
        if (state.inputUnavailable) InputSetup(state, controller)
        if (state.padDriverWanted || state.padDriverInstall != InstallState.Idle) PadDriverCard(state, controller)
        ControlCard(state, controller)
        if (state.outputError) Banner(stringResource(Res.string.desktop_output_error, state.virtualMic.displayName()), PmColors.Warn)
        if (state.active == null) {
            EmptyState(state, controller)
        } else {
            key(state.active?.sessionId) { Box(Modifier.rise(0)) { ActiveCard(state, controller) } }
            Box(Modifier.rise(1)) { ScreenCard(state, controller, onWireless) }
            BoxWithConstraints(Modifier.fillMaxWidth().rise(2)) {
                val twoColumns = maxWidth >= 640.dp
                if (twoColumns) {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        OutputCard(state, controller, Modifier.weight(1f))
                        SoundCard(state, controller, Modifier.weight(1f))
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        OutputCard(state, controller, Modifier.fillMaxWidth())
                        SoundCard(state, controller, Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyState(state: DesktopState, controller: DesktopController) {
    Column(
        Modifier.fillMaxWidth().heightIn(min = 520.dp).padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterVertically),
    ) {
        Box(Modifier.rise(0)) { ConnectIllustration() }
        Column(Modifier.rise(1), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(Res.string.desktop_connect_phone_tablet), color = PmColors.Text, fontSize = 32.sp, fontWeight = FontWeight.Bold, fontFamily = PmDisplay, letterSpacing = (-0.6).sp)
            Text(
                stringResource(Res.string.desktop_intro),
                color = PmColors.TextMuted,
                fontSize = 14.sp,
                lineHeight = 21.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 520.dp),
            )
        }
        BoxWithConstraints(Modifier.widthIn(max = 900.dp).fillMaxWidth().rise(2)) {
            val steps: List<@Composable (Modifier) -> Unit> = listOf(
                { m -> Step(m, 1, stringResource(Res.string.desktop_open), stringResource(Res.string.desktop_install)) },
                { m -> Step(m, 2, stringResource(Res.string.connect_scan_qr), stringResource(Res.string.desktop_scan_hint)) },
                { m -> Step(m, 3, stringResource(Res.string.desktop_list), stringResource(Res.string.desktop_list_hint, state.hostName)) },
            )
            if (maxWidth >= 720.dp) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    QrCard(state, Modifier.width(260.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        steps.forEach { it(Modifier.fillMaxWidth()) }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    QrCard(state, Modifier.fillMaxWidth())
                    steps.forEach { it(Modifier.fillMaxWidth()) }
                }
            }
        }
        UsbCard(state.usb, onInstallAdb = controller::installAdb, modifier = Modifier.widthIn(max = 900.dp).fillMaxWidth().rise(3))
        BluetoothCard(state.bluetooth, modifier = Modifier.widthIn(max = 900.dp).fillMaxWidth().rise(4))
        if (!state.virtualMic.ready) {
            OutputCard(state, controller, Modifier.widthIn(max = 560.dp).fillMaxWidth())
        } else {
            Row(
                Modifier.rise(5).clip(CircleShape).background(PmColors.AccentBg).border(1.dp, PmColors.AccentLine, CircleShape).padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(PmIcons.Check, contentDescription = null, tint = PmColors.Accent, modifier = Modifier.size(16.dp))
                // A plain playback device isn't a recording device itself: say where the voice goes instead.
                val plain = state.virtualMic.target is app.phoneinput.desktop.audio.MicTarget.Device
                Text(
                    if (plain) stringResource(Res.string.desktop_output_to, state.virtualMic.deviceName)
                    else stringResource(Res.string.desktop_output_as, state.virtualMic.displayName()),
                    color = PmColors.AccentSoft, fontSize = 13.sp,
                )
            }
            // Keeps the output choice reachable before any phone connects.
            if (state.canInstallDriver) Box(Modifier.rise(5)) { MicTargetPicker(state, controller) }
        }
    }
}

@Composable
private fun ConnectIllustration() {
    val t = rememberInfiniteTransition(label = "wave")
    val phase by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Restart), label = "phase")
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        Box(Modifier.size(112.dp), contentAlignment = Alignment.Center) {
            PulseRings(PmColors.Accent, Modifier.size(112.dp), rings = 2, maxScale = 1.4f)
            IllustrationTile(PmIcons.Phone, 72.dp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            repeat(5) { i ->
                val a = (0.5f + 0.5f * kotlin.math.sin((phase - i / 5f) * 2f * kotlin.math.PI.toFloat())).coerceIn(0f, 1f)
                Box(Modifier.size(width = 6.dp, height = 36.dp).graphicsLayer { scaleY = 0.25f + 0.75f * a }.clip(CircleShape).background(PmColors.Accent.copy(alpha = 0.3f + 0.6f * a)))
            }
        }
        IllustrationTile(PmIcons.Monitor, 88.dp)
    }
}

@Composable
private fun IllustrationTile(icon: ImageVector, size: Dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(26.dp)).background(PmColors.Surface).border(1.dp, PmColors.BorderStrong, RoundedCornerShape(26.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = PmColors.Text, modifier = Modifier.size(size * 0.42f))
    }
}

@Composable
private fun Step(modifier: Modifier, number: Int, title: String, body: String) {
    Row(
        modifier.clip(RoundedCornerShape(PmRadius.Tile)).background(PmColors.Surface).border(1.dp, PmColors.Border, RoundedCornerShape(PmRadius.Tile)).padding(18.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(30.dp).clip(RoundedCornerShape(10.dp)).background(PmColors.AccentBg).border(1.dp, PmColors.AccentLine, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
            Text("0$number", color = PmColors.Accent, fontSize = 12.sp, fontFamily = PmMono, fontWeight = FontWeight.Medium)
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, color = PmColors.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = PmDisplay)
            Text(body, color = PmColors.TextMuted, fontSize = 13.sp, lineHeight = 19.sp)
        }
    }
}

@Composable
private fun ActiveCard(state: DesktopState, controller: DesktopController) {
    val active = state.active ?: return
    val tint = if (state.muted) PmColors.Warn else PmColors.Accent
    val status = stringResource(if (state.muted) Res.string.input_muted else Res.string.desktop_live)
    val transport = when (active.transport) {
        app.phoneinput.desktop.net.Transport.Bluetooth -> stringResource(Res.string.common_transport_bluetooth)
        app.phoneinput.desktop.net.Transport.Browser -> stringResource(Res.string.common_transport_browser)
        else -> active.transport.label
    }
    val bg by animateColorAsState(if (state.muted) PmColors.Surface else PmColors.LiveBg, PmMotion.color(), label = "heroBg")
    val line by animateColorAsState(if (state.muted) PmColors.WarnLine else PmColors.AccentLine, PmMotion.color(), label = "heroLine")
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(PmRadius.Hero)).background(bg).border(1.dp, line, RoundedCornerShape(PmRadius.Hero))
            .padding(horizontal = 28.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PulseDot(tint, pulsing = !state.muted)
                    Text(
                        stringResource(Res.string.common_status, status, transport, active.codec.label),
                        color = tint, fontSize = 12.sp, fontFamily = PmMono, letterSpacing = 1.2.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { stateDescription = status },
                    )
                }
                Text(
                    active.name, color = PmColors.Text, fontSize = 30.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, fontFamily = PmDisplay,
                    letterSpacing = (-0.5).sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            AccentButton(
                text = if (state.muted) stringResource(Res.string.common_unmute) else stringResource(Res.string.common_mute),
                onClick = { controller.setMuted(!state.muted) },
                icon = if (state.muted) PmIcons.Mic else PmIcons.MicOff,
                container = if (state.muted) PmColors.Warn else PmColors.Surface2,
                content = if (state.muted) PmColors.OnWarn else PmColors.Text,
                height = 44.dp,
            )
            OutlineButton(
                stringResource(Res.string.common_disconnect), onClick = { controller.disconnect(active.sessionId) }, height = 44.dp,
                contentColor = PmColors.Danger, borderColor = PmColors.DangerLine,
            )
        }
        LevelMeter(state.levels, barCount = 72, active = !state.muted, modifier = Modifier.fillMaxWidth().height(96.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HeroStat(stringResource(Res.string.desktop_level), Formats.dbfs(state.rmsDb), Modifier.weight(1f))
            HeroStat(stringResource(Res.string.desktop_peak), stringResource(Res.string.common_db, Formats.db(state.peakDb)), Modifier.weight(1f))
            HeroStat(stringResource(Res.string.desktop_buffer), stringResource(Res.string.common_ms, state.bufferMs), Modifier.weight(1f))
            HeroStat(stringResource(Res.string.desktop_loss), stringResource(Res.string.common_percent, "%.1f".format(state.lossPercent)), Modifier.weight(1f))
            HeroStat(
                stringResource(Res.string.link_delay),
                LinkQuality.delayMs(state.rttMs, state.bufferMs)?.let { stringResource(Res.string.link_delay_value, it) } ?: "—",
                Modifier.weight(1f),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            LinkQualityLine(
                LinkQuality.of(state.lossPercent, state.rttMs, state.bufferMs),
                when (active.transport) {
                    app.phoneinput.desktop.net.Transport.WiFi, app.phoneinput.desktop.net.Transport.Browser -> LinkKind.WiFi
                    app.phoneinput.desktop.net.Transport.Usb -> LinkKind.Usb
                    app.phoneinput.desktop.net.Transport.Bluetooth -> LinkKind.Bluetooth
                },
                Modifier.weight(1f),
            )
            Text(stringResource(Res.string.buffer_mode), color = PmColors.TextMuted, fontSize = 12.sp)
            BufferModePicker(state.bufferMode, controller::setBufferMode)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (active.transport == app.phoneinput.desktop.net.Transport.WiFi) active.address else transport,
                color = PmColors.TextFaint, fontSize = 12.sp, fontFamily = PmMono, modifier = Modifier.weight(1f),
            )
            Text(stringResource(Res.string.desktop_mute_keys), color = PmColors.TextFaint, fontSize = 12.sp, fontFamily = PmMono)
        }
        if (state.connected.size > 1) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(PmColors.Border))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(Res.string.desktop_switch), color = PmColors.TextMuted, fontSize = 13.sp)
                state.connected.filter { !it.active }.take(4).forEach { d ->
                    SwitchChip(d.name, onClick = { controller.select(d.sessionId) })
                }
            }
        }
    }
}

@Composable
private fun HeroStat(label: String, value: String, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(PmColors.Bg.copy(alpha = 0.55f)).border(1.dp, PmColors.Border, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, color = PmColors.TextMuted, fontSize = 11.sp)
        Text(value, color = PmColors.Text, fontSize = 15.sp, fontFamily = PmMono, maxLines = 1)
    }
}

/** Shows the active phone's screen in its own window, where this computer's mouse and keyboard control it. */
@Composable
private fun ScreenCard(state: DesktopState, controller: DesktopController, onWireless: () -> Unit) {
    val active = state.active ?: return
    // A phone browser (no app) can only send its mic.
    if (active.transport == app.phoneinput.desktop.net.Transport.Browser) return
    val open = state.screen
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(PmRadius.Tile)).background(PmColors.Surface)
            .border(1.dp, PmColors.Border, RoundedCornerShape(PmRadius.Tile))
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        IconTile(PmIcons.Screen, size = 40.dp, tint = PmColors.Iris, background = PmColors.IrisBg)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(Res.string.desktop_phone_screen), color = PmColors.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(
                if (open != null) stringResource(Res.string.desktop_separate_window, open.phoneName)
                else stringResource(Res.string.desktop_screen_hint, active.name),
                color = PmColors.TextMuted,
                fontSize = 12.sp,
            )
        }
        if (open != null) {
            OutlineButton(stringResource(Res.string.phone_stop), onClick = controller::closeScreen, height = 40.dp, contentColor = PmColors.Danger, borderColor = PmColors.DangerLine)
        } else {
            OutlineButton(stringResource(Res.string.desktop_wireless_setup), onClick = onWireless, icon = PmIcons.Wifi, height = 40.dp)
            AccentButton(stringResource(Res.string.desktop_open_screen), onClick = { controller.openScreen(active.sessionId) }, icon = PmIcons.Screen, height = 40.dp, container = PmColors.Iris, content = PmColors.OnIris)
        }
    }
}

@Composable
private fun ControlRequest(device: StreamServer.Device, controller: DesktopController) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(PmRadius.Tile))
            .background(PmColors.IrisBg)
            .border(1.dp, PmColors.IrisLine, RoundedCornerShape(PmRadius.Tile))
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
            PulseRings(PmColors.Iris, Modifier.size(44.dp), rings = 2, maxScale = 1.35f)
            IconTile(PmIcons.Mouse, size = 40.dp, tint = PmColors.Iris, background = PmColors.Bg.copy(alpha = 0.5f))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(Res.string.desktop_control_request, device.name), color = PmColors.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(stringResource(Res.string.desktop_control_hint), color = PmColors.IrisSoft.copy(alpha = 0.8f), fontSize = 12.sp)
        }
        OutlineButton(stringResource(Res.string.common_dont_allow), onClick = { controller.setControl(device.sessionId, false) }, height = 40.dp, borderColor = PmColors.IrisLine)
        AccentButton(stringResource(Res.string.common_allow), onClick = { controller.setControl(device.sessionId, true) }, height = 40.dp, container = PmColors.Iris, content = PmColors.OnIris)
    }
}

/** Linux: input needs access to /dev/uinput first. */
@Composable
private fun InputSetup(state: DesktopState, controller: DesktopController) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(PmRadius.Tile))
            .background(PmColors.WarnBg)
            .border(1.dp, PmColors.WarnLine, RoundedCornerShape(PmRadius.Tile))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(PmIcons.Alert, contentDescription = null, tint = PmColors.Warn, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(Res.string.desktop_input_request), color = PmColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(
                stringResource(Res.string.desktop_input_hint),
                color = PmColors.TextMuted,
                fontSize = 12.sp,
            )
        }
        AccentButton(
            if (state.enablingInput) stringResource(Res.string.desktop_enabling) else stringResource(Res.string.desktop_enable),
            onClick = controller::enableInput,
            enabled = !state.enablingInput,
            height = 38.dp,
        )
    }
}

/** Windows: a phone opened its game controller, which needs the ViGEmBus driver. */
@Composable
private fun PadDriverCard(state: DesktopState, controller: DesktopController) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(PmRadius.Tile))
            .background(PmColors.IrisBg)
            .border(1.dp, PmColors.IrisLine, RoundedCornerShape(PmRadius.Tile))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            IconTile(PmIcons.Gamepad, size = 40.dp, tint = PmColors.Iris, background = PmColors.Bg.copy(alpha = 0.5f))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(Res.string.pad_desktop_wanted), color = PmColors.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(stringResource(Res.string.pad_desktop_driver_hint), color = PmColors.IrisSoft.copy(alpha = 0.8f), fontSize = 12.sp, lineHeight = 18.sp)
            }
        }
        PadSafetyNote(onOpenPage = controller::openUrl)
        when (val install = state.padDriverInstall) {
            is InstallState.Downloading, InstallState.WaitingForSetup -> {
                val progress = (install as? InstallState.Downloading)?.progress
                Text(
                    stringResource(if (install is InstallState.Downloading) Res.string.pad_desktop_downloading else Res.string.pad_desktop_setup),
                    color = PmColors.Text, fontSize = 13.sp,
                )
                if (progress != null) {
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), color = PmColors.Iris, trackColor = PmColors.IrisLine)
                } else {
                    LinearProgressIndicator(Modifier.fillMaxWidth(), color = PmColors.Iris, trackColor = PmColors.IrisLine)
                }
            }
            InstallState.NeedsRestart -> {
                Banner(stringResource(Res.string.pad_desktop_restart), PmColors.Warn)
                TextLink(stringResource(Res.string.desktop_check_again), onClick = controller::recheckPadDriver)
            }
            is InstallState.Failed, InstallState.Idle -> {
                if (install is InstallState.Failed) Banner(install.message, PmColors.Danger)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    AccentButton(stringResource(Res.string.pad_desktop_install), onClick = controller::installPadDriver, height = 40.dp, container = PmColors.Iris, content = PmColors.OnIris)
                    TextLink(stringResource(Res.string.desktop_check_again), onClick = controller::recheckPadDriver)
                    TextLink(stringResource(Res.string.pad_desktop_about), onClick = { controller.openUrl(ViGEmInstaller.INFO_URL) })
                }
            }
        }
    }
}

private val isWindows = System.getProperty("os.name").orEmpty().startsWith("Windows")

/** The anti-cheat warning in one line, with the games behind a link. */
@Composable
private fun PadSafetyNote(onOpenPage: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(PmIcons.Alert, contentDescription = null, tint = PmColors.Warn, modifier = Modifier.size(14.dp))
        Text(stringResource(Res.string.pad_safety_short), color = PmColors.Warn, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.weight(1f, fill = false))
        TextLink(stringResource(Res.string.pad_safety_which), onClick = { open = true })
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            containerColor = PmColors.Surface,
            title = { Text(stringResource(Res.string.pad_safety_title), color = PmColors.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = PmDisplay) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PadSafetyContent()
                    if (isWindows) Text(stringResource(Res.string.pad_safety_driver), color = PmColors.TextMuted, fontSize = 13.sp, lineHeight = 19.sp)
                    TextLink(stringResource(Res.string.pad_safety_more), onClick = { onOpenPage(PadGames.INFO_URL) })
                }
            },
            confirmButton = { AccentButton(stringResource(Res.string.pad_safety_accept), onClick = { open = false }, height = 40.dp, container = PmColors.Iris, content = PmColors.OnIris) },
        )
    }
}

/** Phones currently allowed to control the mouse and keyboard, each with a way to stop it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ControlCard(state: DesktopState, controller: DesktopController) {
    val controlling = state.connected.filter { it.control == InputAccess.Allowed }.sortedBy { state.pads[it.sessionId] ?: Int.MAX_VALUE }
    if (controlling.isEmpty()) return
    // "Pixel 8 (player 1)": the number also tells phones of the same model apart.
    val named = controlling.map { d -> state.pads[d.sessionId]?.let { stringResource(Res.string.pad_desktop_named, d.name, it) } ?: d.name }
    val several = controlling.size > 1
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(PmRadius.Tile)).background(PmColors.IrisBg).border(1.dp, PmColors.IrisLine, RoundedCornerShape(PmRadius.Tile))
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PulseDot(PmColors.Iris, pulsing = true, size = 8.dp)
            Icon(if (state.pads.isEmpty()) PmIcons.Mouse else PmIcons.Gamepad, contentDescription = null, tint = PmColors.Iris, modifier = Modifier.size(20.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(Res.string.desktop_controlling, controlling.joinToString { it.name }),
                    color = PmColors.Text,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (controlling.any { it.sessionId in state.pads }) {
                    Text(
                        stringResource(Res.string.pad_desktop_playing, named.filterIndexed { i, _ -> controlling[i].sessionId in state.pads }.joinToString()),
                        color = PmColors.IrisSoft,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    PadSafetyNote(onOpenPage = controller::openUrl)
                }
            }
            if (!several) StopControl(stringResource(Res.string.phone_stop)) { controller.setControl(controlling[0].sessionId, false) }
        }
        // Beside the text, a few phones' buttons would leave it no room.
        if (several) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                controlling.forEachIndexed { i, d -> StopControl(stringResource(Res.string.desktop_stop_device, named[i])) { controller.setControl(d.sessionId, false) } }
            }
        }
    }
}

@Composable
private fun StopControl(label: String, onClick: () -> Unit) =
    OutlineButton(label, onClick = onClick, height = 36.dp, contentColor = PmColors.IrisSoft, borderColor = PmColors.IrisLine)

@Composable
private fun SwitchChip(name: String, onClick: () -> Unit) {
    Row(
        Modifier
            .clip(CircleShape)
            .border(BorderStroke(1.dp, PmColors.BorderStrong), CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(PmIcons.Phone, contentDescription = null, tint = PmColors.TextMuted, modifier = Modifier.size(14.dp))
        Text(name, color = PmColors.Text, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 160.dp))
    }
}

@Composable
private fun OutputCard(state: DesktopState, controller: DesktopController, modifier: Modifier) {
    val vm = state.virtualMic
    PmCard(modifier) {
        Text(stringResource(Res.string.desktop_output), color = PmColors.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = PmDisplay)
        Text(
            when {
                vm.ready -> stringResource(Res.string.desktop_pick_mic)
                vm.helpUrl != null -> stringResource(Res.string.desktop_driver_help)
                else -> vm.help.orEmpty()
            },
            color = PmColors.TextMuted,
            fontSize = 14.sp,
            lineHeight = 21.sp,
        )
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(PmRadius.Control)).background(if (vm.ready) PmColors.AccentBg else PmColors.WarnBg)
                .border(1.dp, if (vm.ready) PmColors.AccentLine else PmColors.WarnLine, RoundedCornerShape(PmRadius.Control)).padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(if (vm.ready) PmIcons.Mic else PmIcons.Alert, contentDescription = null, tint = if (vm.ready) PmColors.Accent else PmColors.Warn, modifier = Modifier.size(18.dp))
            Text(vm.displayName(), color = PmColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        }
        if (state.canInstallDriver) MicTargetPicker(state, controller)
        val target = vm.target
        if (vm.ready && target is MicTarget.Device) {
            Text(stringResource(Res.string.desktop_mic_target_device_hint, target.name), color = PmColors.TextMuted, fontSize = 12.sp, lineHeight = 18.sp)
        }
        if (!vm.ready && target != null && target != MicTarget.VbCable) {
            Banner(stringResource(Res.string.desktop_mic_target_not_found, target.label()), PmColors.Warn)
        } else if (!vm.ready && state.canInstallDriver) {
            DriverInstall(state, controller)
        } else {
            TextLink(stringResource(Res.string.desktop_sound_settings), onClick = controller::openSoundSettings)
        }
    }
}

@Composable
private fun DriverInstall(state: DesktopState, controller: DesktopController) {
    when (val install = state.driverInstall) {
        is InstallState.Downloading -> {
            Text(stringResource(Res.string.desktop_driver_download), color = PmColors.Text, fontSize = 14.sp)
            if (install.progress != null) {
                LinearProgressIndicator(progress = { install.progress }, modifier = Modifier.fillMaxWidth(), color = PmColors.Accent, trackColor = PmColors.Border)
            } else {
                LinearProgressIndicator(Modifier.fillMaxWidth(), color = PmColors.Accent, trackColor = PmColors.Border)
            }
        }
        InstallState.WaitingForSetup -> {
            Text(
                stringResource(Res.string.desktop_driver_prompt),
                color = PmColors.Text,
                fontSize = 14.sp,
                lineHeight = 21.sp,
            )
            LinearProgressIndicator(Modifier.fillMaxWidth(), color = PmColors.Accent, trackColor = PmColors.Border)
        }
        InstallState.NeedsRestart -> {
            Banner(stringResource(Res.string.desktop_driver_restart), PmColors.Warn)
            TextLink(stringResource(Res.string.desktop_check_again), onClick = controller::recheckVirtualMic)
        }
        is InstallState.Failed, InstallState.Idle -> {
            if (install is InstallState.Failed) Banner(install.message, PmColors.Danger)
            AccentButton(text = if (install is InstallState.Failed) stringResource(Res.string.phone_try_again) else stringResource(Res.string.desktop_install_driver), onClick = controller::installDriver, height = 40.dp)
            Text(
                stringResource(Res.string.desktop_driver_hint),
                color = PmColors.TextMuted,
                fontSize = 12.sp,
                lineHeight = 18.sp,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                TextLink(stringResource(Res.string.desktop_check_again), onClick = controller::recheckVirtualMic)
                state.virtualMic.helpUrl?.let { url -> TextLink(stringResource(Res.string.desktop_driver_info), onClick = { controller.openUrl(url) }) }
            }
        }
    }
}

@Composable
private fun SoundCard(state: DesktopState, controller: DesktopController, modifier: Modifier) {
    PmCard(modifier) {
        Text(stringResource(Res.string.desktop_sound), color = PmColors.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = PmDisplay)
        val gainLabel = stringResource(Res.string.desktop_gain)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(Modifier.fillMaxWidth()) {
                Text(gainLabel, color = PmColors.Text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text(Formats.signedDb(state.gainDb), color = PmColors.TextMuted, fontSize = 14.sp, fontFamily = PmMono)
            }
            Slider(
                value = state.gainDb,
                onValueChange = { controller.setGain(it.roundToInt().toFloat()) },
                valueRange = -12f..24f,
                modifier = Modifier.semantics {
                    contentDescription = gainLabel
                    stateDescription = Formats.signedDb(state.gainDb)
                },
                colors = SliderDefaults.colors(thumbColor = PmColors.Accent, activeTrackColor = PmColors.Accent, inactiveTrackColor = PmColors.BorderStrong),
            )
        }
        SwitchRow(
            title = stringResource(Res.string.desktop_denoise),
            subtitle = stringResource(if (state.denoiseUnavailable) Res.string.desktop_denoise_unavailable else Res.string.desktop_denoise_hint),
            checked = state.denoise,
            onCheckedChange = controller::setDenoise,
            minHeight = 44.dp,
            padding = PaddingValues(0.dp),
        )
        SwitchRow(
            title = stringResource(Res.string.desktop_monitor),
            subtitle = stringResource(Res.string.desktop_monitor_hint),
            checked = state.monitor,
            onCheckedChange = controller::setMonitor,
            minHeight = 44.dp,
            padding = PaddingValues(0.dp),
        )
        Text(stringResource(Res.string.desktop_noise_hint), color = PmColors.TextMuted, fontSize = 12.sp, lineHeight = 18.sp)
    }
}

/**
 * Windows: "Send the voice to: …" with a menu of virtual cables (Automatic, PhoneInput's driver, VB-CABLE,
 * Virtual Audio Cable) and every other playback device, for setups like Voicemeeter.
 */
@Composable
private fun MicTargetPicker(state: DesktopState, controller: DesktopController) {
    var open by remember { mutableStateOf(false) }
    val chosen = state.micTarget
    val current = if (chosen == null) {
        val using = state.virtualMic.target?.takeIf { state.virtualMic.ready }
        if (using != null) stringResource(Res.string.desktop_mic_target_auto_using, using.label()) else stringResource(Res.string.desktop_mic_target_auto)
    } else {
        chosen.label()
    }
    Box {
        TextLink(stringResource(Res.string.settings_ns_value, stringResource(Res.string.desktop_mic_target), current), onClick = { open = true })
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = PmColors.Surface2) {
            val options: List<MicTarget?> = listOf(null) + MicTarget.known + MicTarget.others(state.playbackDevices).map { MicTarget.Device(it) }
            options.forEach { option ->
                val installed = option == null || state.playbackDevices.any(option::matches)
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(
                                if (option == null) stringResource(Res.string.desktop_mic_target_auto) else option.label(),
                                color = PmColors.Text, fontSize = 14.sp, fontWeight = if (option == chosen) FontWeight.Bold else FontWeight.Normal,
                            )
                            val sub = when {
                                option == null -> stringResource(Res.string.desktop_mic_target_auto_hint)
                                !installed -> stringResource(Res.string.desktop_mic_target_missing)
                                else -> option.recordName?.let { stringResource(Res.string.desktop_output_as, it) }
                            }
                            if (sub != null) Text(sub, color = PmColors.TextMuted, fontSize = 12.sp)
                        }
                    },
                    leadingIcon = { RadioButton(selected = option == chosen, onClick = null) },
                    onClick = {
                        open = false
                        controller.setMicTarget(option)
                    },
                )
            }
        }
    }
}

@Composable
private fun MicTarget.label(): String = when (this) {
    MicTarget.PhoneInputDriver -> stringResource(Res.string.desktop_mic_target_phoneinput)
    MicTarget.VbCable -> "VB-CABLE"
    MicTarget.VirtualAudioCable -> "Virtual Audio Cable"
    is MicTarget.Device -> name
}

/** "Language: …" with a menu: the computer's language (automatic) or a fixed one. Switches at once. */
@Composable
private fun LanguagePicker() {
    val language by DesktopLocale.language.collectAsState()
    var open by remember { mutableStateOf(false) }
    Box {
        TextLink(stringResource(Res.string.settings_ns_value, stringResource(Res.string.common_language), language.pickerLabel()), onClick = { open = true })
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = PmColors.Surface2) {
            AppLanguage.entries.forEach { option ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(option.pickerLabel(), color = PmColors.Text, fontSize = 14.sp, fontWeight = if (option == language) FontWeight.Bold else FontWeight.Normal)
                            if (option == AppLanguage.System) {
                                val system = DesktopLocale.systemLocale
                                Text(stringResource(Res.string.desktop_language_follow_computer, system.getDisplayName(system)), color = PmColors.TextMuted, fontSize = 12.sp)
                            }
                        }
                    },
                    leadingIcon = { RadioButton(selected = option == language, onClick = null) },
                    onClick = {
                        open = false
                        DesktopLocale.set(option)
                    },
                )
            }
        }
    }
}

@Composable
private fun AppLanguage.pickerLabel(): String = if (this == AppLanguage.System) stringResource(Res.string.common_language_system) else nativeName

@Composable
private fun TextLink(text: String, onClick: () -> Unit) {
    Text(
        text,
        color = PmColors.Text,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        textDecoration = TextDecoration.Underline,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 2.dp),
    )
}
