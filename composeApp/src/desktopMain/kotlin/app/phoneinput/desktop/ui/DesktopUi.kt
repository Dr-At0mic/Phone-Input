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
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import app.phoneinput.desktop.DesktopState
import app.phoneinput.desktop.audio.InstallState
import app.phoneinput.ui.components.UpdateBanner
import app.phoneinput.ui.components.summary
import app.phoneinput.update.UpdateState
import app.phoneinput.desktop.net.StreamServer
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
import app.phoneinput.ui.components.IconTile
import app.phoneinput.ui.components.PulseDot
import app.phoneinput.ui.components.PulseRings
import app.phoneinput.ui.components.rise
import app.phoneinput.ui.theme.PmDisplay
import app.phoneinput.ui.theme.PmMotion
import app.phoneinput.ui.theme.PmRadius

/** Small status pill shown in the title bar. */
@Composable
fun TitleStatus(state: DesktopState) {
    val active = state.active
    val (text, color) = when {
        active != null && state.muted -> "Muted · ${active.name}" to PmColors.Warn
        active != null -> "Live · ${active.name}" to PmColors.Accent
        !state.virtualMic.ready -> state.virtualMic.deviceName to PmColors.Warn
        else -> "Waiting for a device" to PmColors.TextMuted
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
                SectionLabel("Phones", Modifier.weight(1f))
                if (state.connected.size > 1) Text("Ctrl+1…${state.connected.size.coerceAtMost(9)} to switch", color = PmColors.TextFaint, fontSize = 11.sp, fontFamily = PmMono)
            }
            if (state.connected.isEmpty()) {
                Text(
                    "No devices connected yet.",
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
                    SectionLabel("Recent", Modifier.weight(1f))
                    TextLink("Clear", onClick = controller::clearRecent)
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
                    device.active && muted -> Text("Active · muted", color = PmColors.Warn, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    device.active -> Text("Active mic", color = PmColors.Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    else -> Text("Standby", color = PmColors.TextMuted, fontSize = 12.sp)
                }
                when (device.transport) {
                    app.phoneinput.desktop.net.Transport.Usb ->
                        Icon(PmIcons.Usb, contentDescription = "USB", tint = PmColors.TextMuted, modifier = Modifier.size(12.dp))
                    app.phoneinput.desktop.net.Transport.Bluetooth ->
                        Icon(PmIcons.Bluetooth, contentDescription = "Bluetooth", tint = PmColors.TextMuted, modifier = Modifier.size(12.dp))
                    app.phoneinput.desktop.net.Transport.WiFi -> Unit
                }
                if (device.control == InputAccess.Allowed) {
                    Icon(PmIcons.Mouse, contentDescription = "Controls the mouse and keyboard", tint = PmColors.Iris, modifier = Modifier.size(12.dp))
                }
                if (device.speaker) {
                    Icon(PmIcons.Speaker, contentDescription = "Playing this computer's audio", tint = PmColors.Accent, modifier = Modifier.size(12.dp))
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
        RoundIconButton(PmIcons.Close, "Remove ${device.name} from Recent", onForget, 32.dp, Color.Transparent, PmColors.TextMuted, iconSize = 14.dp)
    }
}

@Composable
private fun ThisComputer(state: DesktopState, controller: DesktopController, onShowQr: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(PmRadius.Tile)).background(PmColors.Surface).border(1.dp, PmColors.Border, RoundedCornerShape(PmRadius.Tile)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        SectionLabel("This computer")
        Text(state.hostName, color = PmColors.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = PmDisplay, maxLines = 1, overflow = TextOverflow.Ellipsis)
        state.addresses.forEach { Text("$it:${PhoneInputProtocol.AUDIO_PORT}", color = PmColors.TextMuted, fontSize = 12.sp, fontFamily = PmMono) }
        if (state.addresses.isEmpty()) Text("Not on a network", color = PmColors.Warn, fontSize = 12.sp)
        val usbReady = state.usb.devices.count { !it.wireless && it.state == app.phoneinput.desktop.net.UsbDevice.State.Ready }
        Text(
            when {
                !state.usb.adbFound -> "USB: not set up"
                usbReady > 0 -> "USB: $usbReady device${if (usbReady > 1) "s" else ""} ready"
                else -> "USB: no cable connected"
            },
            color = if (usbReady > 0) PmColors.Accent else PmColors.TextMuted,
            fontSize = 12.sp,
        )
        if (state.bluetooth.supported) {
            Text(
                if (state.bluetooth.listening) "Bluetooth: ready" else "Bluetooth: off",
                color = if (state.bluetooth.listening) PmColors.Accent else PmColors.TextMuted,
                fontSize = 12.sp,
            )
        }
        if (state.pairingUri != null) TextLink("Show QR code", onClick = onShowQr)
        Text(
            "PhoneInput ${controller.appVersion ?: "dev"} · " +
                if (StorePackage.isPackaged) "Updates from the Microsoft Store" else state.update.summary(),
            color = if (state.update is UpdateState.Failed) PmColors.Warn else PmColors.TextMuted,
            fontSize = 12.sp,
        )
        if (StorePackage.isPackaged) {
            TextLink("Check for updates", onClick = StorePackage::openStorePage)
        } else if (state.update !is UpdateState.Disabled) {
            TextLink("Check for updates", onClick = controller::checkForUpdates)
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
                installLabel = "Restart to update",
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
        ControlCard(state, controller)
        if (state.outputError) Banner("Couldn't play into ${state.virtualMic.deviceName}. Retrying…", PmColors.Warn)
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
            Text("Connect a phone or tablet", color = PmColors.Text, fontSize = 32.sp, fontWeight = FontWeight.Bold, fontFamily = PmDisplay, letterSpacing = (-0.6).sp)
            Text(
                "PhoneInput turns it into a microphone for this computer. Several devices can stay connected; pick the one to use from the list.",
                color = PmColors.TextMuted,
                fontSize = 14.sp,
                lineHeight = 21.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 520.dp),
            )
        }
        BoxWithConstraints(Modifier.widthIn(max = 900.dp).fillMaxWidth().rise(2)) {
            val steps: List<@Composable (Modifier) -> Unit> = listOf(
                { m -> Step(m, 1, "Open PhoneInput", "Install the Android app and open it on your phone or tablet.") },
                { m -> Step(m, 2, "Scan the QR code", "Tap Scan the QR code in the app and point it at this screen. It connects right away.") },
                { m -> Step(m, 3, "Or pick from the list", "On the same Wi-Fi, ${state.hostName} appears in the app. With a cable choose USB; if paired, Bluetooth.") },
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
                Text("Apps will hear it as “${state.virtualMic.deviceName}”", color = PmColors.AccentSoft, fontSize = 13.sp)
            }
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
                        (if (state.muted) "Muted" else "Live") + " · " + active.transport.label + " · " + active.codec.label,
                        color = tint, fontSize = 12.sp, fontFamily = PmMono, letterSpacing = 1.2.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { stateDescription = if (state.muted) "Muted" else "Live" },
                    )
                }
                Text(
                    active.name, color = PmColors.Text, fontSize = 30.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, fontFamily = PmDisplay,
                    letterSpacing = (-0.5).sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            AccentButton(
                text = if (state.muted) "Unmute" else "Mute",
                onClick = { controller.setMuted(!state.muted) },
                icon = if (state.muted) PmIcons.Mic else PmIcons.MicOff,
                container = if (state.muted) PmColors.Warn else PmColors.Surface2,
                content = if (state.muted) PmColors.OnWarn else PmColors.Text,
                height = 44.dp,
            )
            OutlineButton(
                "Disconnect", onClick = { controller.disconnect(active.sessionId) }, height = 44.dp,
                contentColor = PmColors.Danger, borderColor = PmColors.DangerLine,
            )
        }
        LevelMeter(state.levels, barCount = 72, active = !state.muted, modifier = Modifier.fillMaxWidth().height(96.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HeroStat("Level", Formats.dbfs(state.rmsDb), Modifier.weight(1f))
            HeroStat("Peak", Formats.db(state.peakDb) + " dB", Modifier.weight(1f))
            HeroStat("Buffer", "${state.bufferMs} ms", Modifier.weight(1f))
            HeroStat("Loss", "${"%.1f".format(state.lossPercent)}%", Modifier.weight(1f))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (active.transport == app.phoneinput.desktop.net.Transport.WiFi) active.address else active.transport.label,
                color = PmColors.TextFaint, fontSize = 12.sp, fontFamily = PmMono, modifier = Modifier.weight(1f),
            )
            Text("Ctrl+M mutes", color = PmColors.TextFaint, fontSize = 12.sp, fontFamily = PmMono)
        }
        if (state.connected.size > 1) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(PmColors.Border))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Switch to", color = PmColors.TextMuted, fontSize = 13.sp)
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

/** A phone asks to control the mouse and keyboard. */
/** Shows the active phone's screen in its own window, where this computer's mouse and keyboard control it. */
@Composable
private fun ScreenCard(state: DesktopState, controller: DesktopController, onWireless: () -> Unit) {
    val active = state.active ?: return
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
            Text("Phone screen", color = PmColors.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(
                if (open != null) "${open.phoneName}'s screen is open in its own window."
                else "See ${active.name}'s screen here and use it with this mouse and keyboard. For full control, use a USB cable or Wireless setup.",
                color = PmColors.TextMuted,
                fontSize = 12.sp,
            )
        }
        if (open != null) {
            OutlineButton("Stop", onClick = controller::closeScreen, height = 40.dp, contentColor = PmColors.Danger, borderColor = PmColors.DangerLine)
        } else {
            OutlineButton("Wireless setup", onClick = onWireless, icon = PmIcons.Wifi, height = 40.dp)
            AccentButton("Open phone screen", onClick = { controller.openScreen(active.sessionId) }, icon = PmIcons.Screen, height = 40.dp, container = PmColors.Iris, content = PmColors.OnIris)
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
            Text("${device.name} wants to control this computer's mouse and keyboard", color = PmColors.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text("Allow only phones you own. It's remembered for this phone; you can stop it any time.", color = PmColors.IrisSoft.copy(alpha = 0.8f), fontSize = 12.sp)
        }
        OutlineButton("Don't allow", onClick = { controller.setControl(device.sessionId, false) }, height = 40.dp, borderColor = PmColors.IrisLine)
        AccentButton("Allow", onClick = { controller.setControl(device.sessionId, true) }, height = 40.dp, container = PmColors.Iris, content = PmColors.OnIris)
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
            Text("A phone wants to use the mouse and keyboard", color = PmColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(
                "PhoneInput needs permission to create a virtual mouse and keyboard (/dev/uinput). This is asked once.",
                color = PmColors.TextMuted,
                fontSize = 12.sp,
            )
        }
        AccentButton(
            if (state.enablingInput) "Enabling…" else "Enable",
            onClick = controller::enableInput,
            enabled = !state.enablingInput,
            height = 38.dp,
        )
    }
}

/** Phones currently allowed to control the mouse and keyboard, each with a way to stop it. */
@Composable
private fun ControlCard(state: DesktopState, controller: DesktopController) {
    val controlling = state.connected.filter { it.control == InputAccess.Allowed }
    if (controlling.isEmpty()) return
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(PmRadius.Tile)).background(PmColors.IrisBg).border(1.dp, PmColors.IrisLine, RoundedCornerShape(PmRadius.Tile))
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PulseDot(PmColors.Iris, pulsing = true, size = 8.dp)
        Icon(PmIcons.Mouse, contentDescription = null, tint = PmColors.Iris, modifier = Modifier.size(20.dp))
        Text(
            "Mouse & keyboard: " + controlling.joinToString { it.name },
            color = PmColors.Text,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        controlling.forEach { d ->
            OutlineButton(if (controlling.size > 1) "Stop ${d.name}" else "Stop", onClick = { controller.setControl(d.sessionId, false) }, height = 36.dp, contentColor = PmColors.IrisSoft, borderColor = PmColors.IrisLine)
        }
    }
}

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
        Text("Output", color = PmColors.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = PmDisplay)
        Text(
            if (vm.ready) "Pick this as the microphone in Discord, Zoom, OBS or your recorder." else vm.help ?: "",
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
            Text(vm.deviceName, color = PmColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        }
        if (!vm.ready && state.canInstallDriver) {
            DriverInstall(state, controller)
        } else {
            TextLink("Open sound settings", onClick = controller::openSoundSettings)
        }
    }
}

@Composable
private fun DriverInstall(state: DesktopState, controller: DesktopController) {
    when (val install = state.driverInstall) {
        is InstallState.Downloading -> {
            Text("Downloading VB-CABLE…", color = PmColors.Text, fontSize = 14.sp)
            if (install.progress != null) {
                LinearProgressIndicator(progress = { install.progress }, modifier = Modifier.fillMaxWidth(), color = PmColors.Accent, trackColor = PmColors.Border)
            } else {
                LinearProgressIndicator(Modifier.fillMaxWidth(), color = PmColors.Accent, trackColor = PmColors.Border)
            }
        }
        InstallState.WaitingForSetup -> {
            Text(
                "Finish in the VB-CABLE window: click “Install Driver”, then close it when it says it's done.",
                color = PmColors.Text,
                fontSize = 14.sp,
                lineHeight = 21.sp,
            )
            LinearProgressIndicator(Modifier.fillMaxWidth(), color = PmColors.Accent, trackColor = PmColors.Border)
        }
        InstallState.NeedsRestart -> {
            Banner("VB-CABLE is installed. Restart your computer to finish, then open PhoneInput again.", PmColors.Warn)
            TextLink("Check again", onClick = controller::recheckVirtualMic)
        }
        is InstallState.Failed, InstallState.Idle -> {
            if (install is InstallState.Failed) Banner(install.message, PmColors.Danger)
            AccentButton(text = if (install is InstallState.Failed) "Try again" else "Install VB-CABLE", onClick = controller::installDriver, height = 40.dp)
            Text(
                "Downloads the free VB-CABLE driver (donationware by VB-Audio) and opens its installer. Windows will ask for permission.",
                color = PmColors.TextMuted,
                fontSize = 12.sp,
                lineHeight = 18.sp,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                TextLink("Check again", onClick = controller::recheckVirtualMic)
                state.virtualMic.helpUrl?.let { url -> TextLink("About VB-CABLE", onClick = { controller.openUrl(url) }) }
            }
        }
    }
}

@Composable
private fun SoundCard(state: DesktopState, controller: DesktopController, modifier: Modifier) {
    PmCard(modifier) {
        Text("Sound", color = PmColors.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = PmDisplay)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(Modifier.fillMaxWidth()) {
                Text("Gain", color = PmColors.Text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text(Formats.signedDb(state.gainDb), color = PmColors.TextMuted, fontSize = 14.sp, fontFamily = PmMono)
            }
            Slider(
                value = state.gainDb,
                onValueChange = { controller.setGain(it.roundToInt().toFloat()) },
                valueRange = -12f..24f,
                modifier = Modifier.semantics {
                    contentDescription = "Gain"
                    stateDescription = Formats.signedDb(state.gainDb)
                },
                colors = SliderDefaults.colors(thumbColor = PmColors.Accent, activeTrackColor = PmColors.Accent, inactiveTrackColor = PmColors.BorderStrong),
            )
        }
        SwitchRow(
            title = "Listen on this computer",
            subtitle = "Play the active device through your speakers",
            checked = state.monitor,
            onCheckedChange = controller::setMonitor,
            minHeight = 44.dp,
            padding = PaddingValues(0.dp),
        )
        Text("Noise suppression is set on each phone (Settings › Noise suppression).", color = PmColors.TextMuted, fontSize = 12.sp, lineHeight = 18.sp)
    }
}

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
