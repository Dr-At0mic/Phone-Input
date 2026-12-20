package app.phoneinput.desktop.ui

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
import app.phoneinput.ui.components.rise
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.phoneinput.desktop.DesktopState
import app.phoneinput.desktop.net.BluetoothStatus
import app.phoneinput.desktop.net.UsbDevice
import app.phoneinput.desktop.net.UsbStatus
import app.phoneinput.ui.components.AccentButton
import app.phoneinput.ui.components.OutlineButton
import app.phoneinput.ui.components.PmCard
import app.phoneinput.ui.icons.PmIcons
import app.phoneinput.ui.theme.PmColors
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import app.phoneinput.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/** Dark-on-white QR code with a quiet zone, drawn as vector cells so it stays sharp at any size. */
@Composable
fun QrCode(content: String, size: Dp, modifier: Modifier = Modifier, label: String = stringResource(Res.string.desktop_qr_label)) {
    val matrix = remember(content) {
        QRCodeWriter().encode(
            content,
            BarcodeFormat.QR_CODE,
            0,
            0,
            mapOf(EncodeHintType.MARGIN to 0, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M),
        )
    }
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.08f))
            .background(Color.White)
            .padding(size * 0.07f)
            .semantics { contentDescription = label },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val n = matrix.width
            val cell = this.size.width / n
            for (y in 0 until n) for (x in 0 until n) {
                if (matrix[x, y]) drawRect(Color(0xFF0B0E13), Offset(x * cell, y * cell), Size(cell + 0.6f, cell + 0.6f))
            }
        }
    }
}

/** The "Scan to connect" card used on the empty state. */
@Composable
fun QrCard(state: DesktopState, modifier: Modifier = Modifier) {
    PmCard(modifier) {
        Text(stringResource(Res.string.desktop_scan_connect), color = PmColors.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = app.phoneinput.ui.theme.PmDisplay)
        val uri = state.pairingUri
        if (uri == null) {
            Text(stringResource(Res.string.desktop_wifi_qr), color = PmColors.Warn, fontSize = 13.sp)
        } else {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { QrCode(uri, 184.dp) }
            Text(
                stringResource(Res.string.desktop_qr_instructions),
                color = PmColors.TextMuted,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Full-window overlay with a large QR code. */
@Composable
fun QrOverlay(state: DesktopState, onClose: () -> Unit) {
    val appUri = state.pairingUri ?: return
    // The PhoneInput app, or any phone browser (no app; see BrowserMicServer).
    var browser by remember { mutableStateOf(false) }
    val browserUrl = state.browserUrl
    val uri = if (browser && browserUrl != null) browserUrl else appUri
    Box(
        Modifier
            .fillMaxSize()
            .background(PmColors.Bg.copy(alpha = 0.82f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .padding(16.dp)
                .rise(0)
                .clip(RoundedCornerShape(app.phoneinput.ui.theme.PmRadius.Hero))
                .background(PmColors.Surface)
                .border(1.dp, PmColors.BorderStrong, RoundedCornerShape(app.phoneinput.ui.theme.PmRadius.Hero))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                // Scrolls in a short window so the instructions and Close stay reachable.
                .verticalScroll(rememberScrollState())
                .padding(32.dp)
                .widthIn(max = 420.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                stringResource(if (browser) Res.string.desktop_browser_title else Res.string.desktop_scan_phoneinput),
                color = PmColors.Text, fontSize = 26.sp, fontWeight = FontWeight.Bold, fontFamily = app.phoneinput.ui.theme.PmDisplay,
                textAlign = TextAlign.Center,
            )
            if (browserUrl != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QrTab(stringResource(Res.string.desktop_qr_tab_app), selected = !browser) { browser = false }
                    QrTab(stringResource(Res.string.desktop_qr_tab_browser), selected = browser) { browser = true }
                }
            }
            Box(Modifier.size(380.dp), contentAlignment = Alignment.Center) {
                app.phoneinput.ui.components.PulseRings(PmColors.Accent, Modifier.size(300.dp), rings = 2, periodMs = 3000, maxScale = 1.3f)
                QrCode(uri, 300.dp)
            }
            Text(if (browser) uri.substringBefore('#') else state.hostName, color = PmColors.TextFaint, fontSize = 13.sp, fontFamily = app.phoneinput.ui.theme.PmMono)
            Text(
                if (browser) stringResource(Res.string.desktop_browser_instructions) else stringResource(Res.string.desktop_qr_overlay_instructions, state.hostName),
                color = PmColors.TextMuted,
                fontSize = 14.sp,
                lineHeight = 21.sp,
                textAlign = TextAlign.Center,
            )
            OutlineButton(stringResource(Res.string.common_close), onClick = onClose, height = 44.dp)
        }
    }
}

@Composable
private fun QrTab(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text,
        color = if (selected) PmColors.Bg else PmColors.Text,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) PmColors.Accent else PmColors.Surface2)
            .border(1.dp, if (selected) PmColors.Accent else PmColors.Border, RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

/** Pairs a phone over Wireless debugging, from the main window. */
@Composable
fun WirelessOverlay(state: DesktopState, controller: app.phoneinput.desktop.DesktopController, onClose: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(PmColors.Bg.copy(alpha = 0.82f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .rise(0)
                .clip(RoundedCornerShape(app.phoneinput.ui.theme.PmRadius.Hero))
                .background(PmColors.Surface)
                .border(1.dp, PmColors.BorderStrong, RoundedCornerShape(app.phoneinput.ui.theme.PmRadius.Hero))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .verticalScroll(rememberScrollState())
                .padding(24.dp)
                .widthIn(max = 460.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(Res.string.desktop_wireless_setup), color = PmColors.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = app.phoneinput.ui.theme.PmDisplay)
            Text(stringResource(Res.string.desktop_wireless_hint), color = PmColors.TextMuted, fontSize = 13.sp, textAlign = TextAlign.Center)
            if (!state.usb.adbFound) OutlineButton(if (state.usb.installing) stringResource(Res.string.phone_installing) else stringResource(Res.string.desktop_install_tools), onClick = controller::installAdb, height = 38.dp)
            WirelessSetup(state, controller)
            OutlineButton(stringResource(Res.string.common_close), onClick = onClose, height = 44.dp)
        }
    }
}

/** USB status and the one action it may need. */
@Composable
fun UsbCard(usb: UsbStatus, onInstallAdb: () -> Unit, modifier: Modifier = Modifier) {
    PmCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(PmIcons.Usb, contentDescription = null, tint = PmColors.Text, modifier = Modifier.size(18.dp))
            Text(stringResource(Res.string.common_transport_usb), color = PmColors.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = app.phoneinput.ui.theme.PmDisplay)
        }
        val cable = usb.devices.filter { !it.wireless }
        when {
            usb.installing -> {
                Text(stringResource(Res.string.desktop_tools_download), color = PmColors.Text, fontSize = 13.sp)
                LinearProgressIndicator(Modifier.fillMaxWidth(), color = PmColors.Accent, trackColor = PmColors.Border)
            }
            !usb.adbFound -> {
                Text(
                    stringResource(Res.string.desktop_adb_missing),
                    color = PmColors.TextMuted,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
                usb.error?.let { Text(it, color = PmColors.Danger, fontSize = 13.sp) }
                AccentButton(stringResource(Res.string.desktop_setup_usb), onClick = onInstallAdb, height = 38.dp)
                Text(stringResource(Res.string.desktop_platform_tools), color = PmColors.TextMuted, fontSize = 12.sp)
            }
            cable.isEmpty() -> UsbHint(stringResource(Res.string.desktop_plug_in))
            else -> cable.forEach { UsbDeviceRow(it) }
        }
    }
}

@Composable
private fun UsbHint(text: String) {
    Text(text, color = PmColors.TextMuted, fontSize = 13.sp, lineHeight = 19.sp)
}

@Composable
private fun UsbDeviceRow(d: UsbDevice) {
    val (text, color) = when (d.state) {
        UsbDevice.State.Ready -> stringResource(Res.string.desktop_usb_ready) to PmColors.Accent
        UsbDevice.State.Unauthorized -> stringResource(Res.string.desktop_usb_allow) to PmColors.Warn
        UsbDevice.State.Offline -> stringResource(Res.string.desktop_replug) to PmColors.Warn
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Column {
            Text(d.model.ifEmpty { stringResource(Res.string.desktop_android_device) }, color = PmColors.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(text, color = color, fontSize = 12.sp)
        }
    }
}

/** Bluetooth status: phones paired with this computer connect over RFCOMM. */
@Composable
fun BluetoothCard(bt: BluetoothStatus, modifier: Modifier = Modifier) {
    PmCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(PmIcons.Bluetooth, contentDescription = null, tint = PmColors.Text, modifier = Modifier.size(18.dp))
            Text(stringResource(Res.string.common_transport_bluetooth), color = PmColors.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = app.phoneinput.ui.theme.PmDisplay)
        }
        when {
            !bt.supported -> UsbHint(stringResource(Res.string.desktop_unsupported))
            bt.listening -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    app.phoneinput.ui.components.PulseDot(PmColors.Accent, pulsing = true, size = 8.dp)
                    Text(stringResource(Res.string.desktop_bt_ready), color = PmColors.Accent, fontSize = 12.sp)
                }
                UsbHint(stringResource(Res.string.desktop_pair_first))
            }
            else -> {
                Text(bt.error ?: stringResource(Res.string.common_starting), color = PmColors.Warn, fontSize = 13.sp, lineHeight = 19.sp)
                UsbHint(stringResource(Res.string.desktop_bt_hint))
            }
        }
    }
}
