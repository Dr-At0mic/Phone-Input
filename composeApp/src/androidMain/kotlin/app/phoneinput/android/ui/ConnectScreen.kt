package app.phoneinput.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.phoneinput.android.AppSettings
import app.phoneinput.android.Host
import app.phoneinput.android.Transport
import app.phoneinput.android.stream.DiscoveryClient
import app.phoneinput.android.stream.LinkState
import app.phoneinput.android.stream.StreamUiState
import app.phoneinput.protocol.HostOs
import app.phoneinput.protocol.PhoneInputProtocol
import app.phoneinput.ui.components.AccentButton
import app.phoneinput.ui.components.BarIconButton
import app.phoneinput.ui.components.Banner
import app.phoneinput.ui.components.IconTile
import app.phoneinput.ui.components.OutlineButton
import app.phoneinput.ui.components.RoundIconButton
import app.phoneinput.ui.components.RowDivider
import app.phoneinput.ui.components.SectionLabel
import app.phoneinput.ui.components.StatusChip
import app.phoneinput.ui.icons.PmIcons
import app.phoneinput.ui.theme.PmColors
import app.phoneinput.ui.theme.PmMono
import app.phoneinput.ui.theme.PmDisplay
import app.phoneinput.ui.components.PmTile
import app.phoneinput.ui.components.PulseDot
import app.phoneinput.ui.components.SegmentedControl
import app.phoneinput.ui.components.rise
import androidx.compose.foundation.border

/** One row of the computer list: a saved host, a discovered one, or both. */
private data class HostItem(val host: Host, val saved: Boolean, val online: Boolean)

@Composable
fun ConnectScreen(
    stream: StreamUiState,
    settings: AppSettings,
    permissionDenied: Boolean,
    onConnect: (Host) -> Unit,
    onScanQr: () -> Unit,
    qrBusy: Boolean,
    onOpenLive: () -> Unit,
    onSettings: () -> Unit,
) {
    var mode by rememberSaveable { mutableStateOf(Transport.WiFi) }
    val discovery = remember { DiscoveryClient() }
    DisposableEffect(Unit) {
        discovery.start()
        onDispose { discovery.stop() }
    }
    val found by discovery.hosts.collectAsState()
    val saved by settings.savedHosts.collectAsState()
    var editing by remember { mutableStateOf<Host?>(null) }
    var adding by remember { mutableStateOf(false) }
    var optionsFor by remember { mutableStateOf<Host?>(null) }

    // Saved computers keep the user's name and order; discovered ones not yet saved follow.
    val items = remember(found, saved) {
        val onlineKeys = found.map { it.key }.toSet()
        saved.map { s -> HostItem(found.firstOrNull { it.key == s.key }?.let { s.copy(os = it.os) } ?: s, saved = true, online = s.key in onlineKeys) } +
            found.filter { f -> saved.none { it.key == f.key } }.map { HostItem(it, saved = false, online = true) }
    }
    val idle = stream.link == LinkState.Idle

    val panel: @Composable (Modifier) -> Unit = { m ->
        when (mode) {
            Transport.Usb -> UsbPanel(m, enabled = idle, onConnect = { onConnect(Host.Usb) })
            Transport.Bluetooth -> BluetoothPanel(m, enabled = idle, onConnect = onConnect)
            Transport.WiFi -> Column(m.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                QrHero(enabled = idle && !qrBusy, busy = qrBusy, onScanQr = onScanQr, modifier = Modifier.rise(1))
                Row(Modifier.padding(top = 10.dp).rise(2), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PulseDot(PmColors.Accent, pulsing = true)
                    SectionLabel("On this Wi-Fi", Modifier.weight(1f))
                    Text(if (found.isEmpty()) "Searching…" else "${found.size} found", color = PmColors.TextFaint, fontSize = 12.sp, fontFamily = PmMono)
                }
                if (items.isEmpty()) {
                    val context = androidx.compose.ui.platform.LocalContext.current
                    Column(
                        Modifier.fillMaxWidth().rise(3).clip(RoundedCornerShape(20.dp)).background(PmColors.Surface).border(1.dp, PmColors.Border, RoundedCornerShape(20.dp)).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            "Open PhoneInput on your Windows or Linux computer. It shows up here when both are on the same Wi-Fi.",
                            color = PmColors.TextMuted,
                            fontSize = 14.sp,
                            lineHeight = 21.sp,
                        )
                        OutlineButton("Don't have it? Get the computer app", onClick = { shareDownloadLink(context) }, icon = PmIcons.Monitor, height = 40.dp, horizontalPadding = 14.dp)
                    }
                } else {
                    // Only the list scrolls, and only when there are more computers than fit.
                    LazyColumn(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(items, key = { _, it -> it.host.key }) { i, item ->
                            HostRow(
                                modifier = Modifier.animateItem().rise(3 + i),
                                item = item,
                                primary = i == 0,
                                enabled = idle,
                                onConnect = { onConnect(item.host) },
                                onOptions = if (item.saved) ({ optionsFor = item.host }) else null,
                            )
                        }
                    }
                }
            }
        }
    }
    val status: @Composable () -> Unit = {
        AppUpdateBanner()
        if (permissionDenied) Banner("PhoneInput needs microphone permission to stream. Allow it in the prompt or in system settings.", PmColors.Warn)
        stream.lastError?.let { Banner(it, PmColors.Warn) }
        if (!idle) {
            AccentButton("Connected to ${stream.host?.name ?: "computer"}: open", onClick = onOpenLive, modifier = Modifier.fillMaxWidth())
        }
    }
    val actions: @Composable () -> Unit = {
        if (mode == Transport.WiFi) OutlineButton(
            "Type an address",
            onClick = { adding = true },
            icon = PmIcons.Plus,
            enabled = idle,
            height = 52.dp,
            modifier = Modifier.fillMaxWidth(),
        )
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth > maxHeight && maxHeight < 600.dp) {
            // Phones in landscape are too short for one column: controls scroll on the left, the list fills the right.
            Row(
                Modifier.fillMaxSize().padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Column(
                    Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    TopBar(onSettings)
                    Title(compact = true)
                    status()
                    TransportSelector(mode, onSelect = { mode = it })
                    actions()
                }
                panel(Modifier.weight(1.2f).fillMaxHeight().padding(top = 12.dp))
            }
        } else {
            val compact = maxHeight < 700.dp
            Column(
                Modifier.fillMaxSize().padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 16.dp),
            ) {
                TopBar(onSettings)
                Title(compact)
                status()
                TransportSelector(mode, onSelect = { mode = it })
                panel(Modifier.weight(1f))
                actions()
            }
        }
    }

    optionsFor?.let { host ->
        HostOptionsDialog(
            host = host,
            onEdit = {
                optionsFor = null
                editing = host
            },
            onRemove = {
                optionsFor = null
                settings.removeHost(host)
            },
            onDismiss = { optionsFor = null },
        )
    }
    editing?.let { host ->
        HostEditDialog(
            title = "Edit computer",
            initial = host,
            confirmLabel = "Save",
            onConfirm = { updated ->
                settings.updateHost(host, updated)
                editing = null
            },
            onDismiss = { editing = null },
        )
    }
    if (adding) {
        HostEditDialog(
            title = "Add computer",
            initial = null,
            confirmLabel = "Connect",
            onConfirm = {
                adding = false
                settings.rememberHost(it)
                onConnect(it)
            },
            onDismiss = { adding = false },
        )
    }
}

@Composable
private fun TopBar(onSettings: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(30.dp).clip(RoundedCornerShape(10.dp)).background(PmColors.Accent), contentAlignment = Alignment.Center) {
            Icon(PmIcons.Phone, contentDescription = null, tint = PmColors.OnAccent, modifier = Modifier.size(17.dp))
        }
        Text("PhoneInput", color = PmColors.Text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, fontFamily = PmDisplay, modifier = Modifier.padding(start = 10.dp).weight(1f))
        BarIconButton(PmIcons.Sliders, "Settings", onSettings)
    }
}

@Composable
private fun Title(compact: Boolean) {
    Column(Modifier.rise(0), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Connect", color = PmColors.Text, fontSize = if (compact) 28.sp else 34.sp, fontWeight = FontWeight.Bold, fontFamily = PmDisplay, letterSpacing = (-0.6).sp)
        Text("Pick how this phone reaches your computer.", color = PmColors.TextMuted, fontSize = 15.sp)
    }
}

/** The fastest way in: scan the QR code the computer app shows. */
@Composable
private fun QrHero(enabled: Boolean, busy: Boolean, onScanQr: () -> Unit, modifier: Modifier = Modifier) {
    PmTile(
        onClick = if (enabled) onScanQr else null,
        modifier = modifier.fillMaxWidth(),
        background = PmColors.AccentBg,
        border = PmColors.AccentLine,
        radius = 24.dp,
        padding = androidx.compose.foundation.layout.PaddingValues(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(PmColors.Accent), contentAlignment = Alignment.Center) {
                Icon(PmIcons.Qr, contentDescription = null, tint = PmColors.OnAccent, modifier = Modifier.size(26.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(if (busy) "Connecting…" else "Scan the QR code", color = PmColors.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text("Fastest. It's on the computer app.", color = PmColors.AccentSoft, fontSize = 14.sp)
            }
            Icon(PmIcons.Chevron, contentDescription = null, tint = PmColors.Accent, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun TransportSelector(mode: Transport, onSelect: (Transport) -> Unit) {
    val all = listOf(Transport.WiFi, Transport.Usb, Transport.Bluetooth)
    SegmentedControl(all.map { it.label }, all.indexOf(mode), { onSelect(all[it]) }, Modifier.rise(1))
}

/** USB mode: a short checklist and one Connect button. */
@Composable
private fun UsbPanel(modifier: Modifier, enabled: Boolean, onConnect: () -> Unit) {
    Column(
        modifier.fillMaxWidth().rise(2).clip(RoundedCornerShape(24.dp)).background(PmColors.Surface).border(1.dp, PmColors.Border, RoundedCornerShape(24.dp)).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IconTile(PmIcons.Usb, size = 44.dp, tint = PmColors.Iris, background = PmColors.IrisBg)
                Text("Lowest lag, no Wi-Fi", color = PmColors.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
            UsbStep(1, "Turn on USB debugging: Settings › About phone › tap Build number 7 times, then Developer options › USB debugging.")
            UsbStep(2, "Plug the phone into the computer and tap Allow when asked.")
            UsbStep(3, "Keep PhoneInput open on the computer; it prepares the cable link by itself.")
        }
        AccentButton("Connect over USB", onClick = onConnect, icon = PmIcons.Usb, enabled = enabled, modifier = Modifier.fillMaxWidth(), height = 52.dp)
    }
}

@Composable
internal fun UsbStep(n: Int, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(22.dp).clip(CircleShape).background(PmColors.AccentBg), contentAlignment = Alignment.Center) {
            Text("$n", color = PmColors.Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Text(text, color = PmColors.TextBody, fontSize = 14.sp, lineHeight = 20.sp)
    }
}

@Composable
private fun RowScope.TransportOption(label: String, icon: ImageVector, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .weight(1f)
            .height(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) PmColors.Border else Color.Transparent)
            .selectable(selected = selected, enabled = enabled, role = Role.Tab, onClick = onClick)
            .semantics { if (!enabled) stateDescription = "Coming soon" },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val color = when {
            selected -> PmColors.Text
            enabled -> PmColors.TextMuted
            else -> PmColors.TextMuted.copy(alpha = 0.6f)
        }
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
        Text(label, color = color, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 6.dp))
    }
}

@Composable
private fun HostRow(item: HostItem, primary: Boolean, enabled: Boolean, onConnect: () -> Unit, onOptions: (() -> Unit)?, modifier: Modifier = Modifier) {
    val host = item.host
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(PmColors.Surface).border(1.dp, PmColors.Border, RoundedCornerShape(20.dp))
            .padding(start = 14.dp, end = if (onOptions != null) 2.dp else 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box {
            IconTile(PmIcons.Monitor, size = 44.dp)
            if (item.online) {
                Box(Modifier.align(Alignment.TopEnd).size(12.dp).clip(CircleShape).background(PmColors.Surface).padding(2.dp).clip(CircleShape).background(PmColors.Accent))
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(host.name, color = PmColors.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            // The green dot on the icon already says "on Wi-Fi now".
            val status = when {
                item.online && host.os != HostOs.Unknown -> host.os.label
                item.online -> "On Wi-Fi"
                else -> "Saved · not seen"
            }
            Text(status, color = if (item.online) PmColors.Accent else PmColors.TextMuted, fontSize = 12.sp, maxLines = 1)
            Text(
                if (host.port == PhoneInputProtocol.AUDIO_PORT) host.address else host.key,
                color = PmColors.TextFaint,
                fontSize = 12.sp,
                fontFamily = PmMono,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (primary) AccentButton("Connect", onClick = onConnect, enabled = enabled, height = 40.dp, horizontalPadding = 14.dp)
        else OutlineButton("Connect", onClick = onConnect, enabled = enabled, height = 40.dp, horizontalPadding = 14.dp)
        if (onOptions != null) {
            RoundIconButton(PmIcons.More, "More options for ${host.name}", onOptions, 40.dp, Color.Transparent, PmColors.TextMuted, iconSize = 20.dp)
        }
    }
}

@Composable
private fun HostOptionsDialog(host: Host, onEdit: () -> Unit, onRemove: () -> Unit, onDismiss: () -> Unit) {
    var confirmRemove by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PmColors.Surface,
        title = { Text(host.name, color = PmColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(host.key, color = PmColors.TextMuted, fontSize = 13.sp, fontFamily = PmMono)
                if (confirmRemove) {
                    Text(
                        "Remove ${host.name} from your saved computers? It will still appear when found on Wi-Fi.",
                        color = PmColors.Text,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                } else {
                    DialogAction(PmIcons.Pencil, "Rename or edit address", PmColors.Text, onEdit)
                    DialogAction(PmIcons.Trash, "Remove", PmColors.Danger) { confirmRemove = true }
                }
            }
        },
        confirmButton = {
            if (confirmRemove) {
                TextButton(onClick = onRemove) { Text("Remove", color = PmColors.Danger, fontWeight = FontWeight.Bold) }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = PmColors.TextMuted) }
        },
    )
}

@Composable
private fun DialogAction(icon: ImageVector, label: String, color: Color, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth().height(52.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
            Text(label, color = color, fontSize = 16.sp)
        }
    }
}

@Composable
private fun HostEditDialog(
    title: String,
    initial: Host?,
    confirmLabel: String,
    onConfirm: (Host) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var address by remember { mutableStateOf(initial?.let { if (it.port == PhoneInputProtocol.AUDIO_PORT) it.address else it.key }.orEmpty()) }
    val parsed = remember(address) { parseAddress(address) }
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = PmColors.Accent,
        focusedLabelColor = PmColors.Accent,
        cursorColor = PmColors.Accent,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PmColors.Surface,
        title = { Text(title, color = PmColors.Text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    label = { Text("Name (optional)") },
                    singleLine = true,
                    colors = fieldColors,
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it.trim() },
                    label = { Text("Address") },
                    placeholder = { Text("192.168.1.24") },
                    supportingText = { Text("Shown in PhoneInput on the computer") },
                    singleLine = true,
                    isError = address.isNotEmpty() && parsed == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    colors = fieldColors,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val p = parsed ?: return@TextButton
                    val trimmed = name.trim()
                    onConfirm(
                        p.copy(
                            name = trimmed.ifEmpty { p.address },
                            customName = trimmed.isNotEmpty() && trimmed != p.address,
                            os = initial?.os ?: p.os,
                        ),
                    )
                },
                enabled = parsed != null,
            ) {
                Text(confirmLabel, color = if (parsed != null) PmColors.Accent else PmColors.TextMuted, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = PmColors.TextMuted) }
        },
    )
}

/** Accepts "host" or "host:port". */
internal fun parseAddress(input: String): Host? {
    if (input.isBlank() || input.any { it.isWhitespace() }) return null
    val colon = input.lastIndexOf(':')
    val (address, port) = if (colon > 0 && input.count { it == ':' } == 1) {
        input.substring(0, colon) to (input.substring(colon + 1).toIntOrNull() ?: return null)
    } else {
        input to PhoneInputProtocol.AUDIO_PORT
    }
    if (address.isEmpty() || port !in 1..65535) return null
    return Host(name = address, address = address, port = port, os = HostOs.Unknown)
}
