package app.phoneinput.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.os.SystemClock
import app.phoneinput.android.stream.InputChannel
import app.phoneinput.android.stream.LinkState
import app.phoneinput.android.stream.StreamUiState
import app.phoneinput.protocol.InputAccess
import app.phoneinput.protocol.InputAction
import app.phoneinput.protocol.Keys
import app.phoneinput.protocol.Mods
import app.phoneinput.ui.components.AccentButton
import app.phoneinput.ui.components.OutlineButton
import app.phoneinput.ui.components.BarIconButton
import app.phoneinput.ui.components.StatusChip
import app.phoneinput.ui.icons.PmIcons
import app.phoneinput.ui.theme.PmColors
import app.phoneinput.ui.theme.PmDisplay
import app.phoneinput.ui.theme.PmMotion
import app.phoneinput.ui.theme.PmRadius
import app.phoneinput.ui.components.IconTile
import app.phoneinput.ui.components.pressScale
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.ripple
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.verticalScroll
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.StringResource
import app.phoneinput.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/** Screens reachable while connected. */
enum class Dest(val label: StringResource, val icon: ImageVector) {
    Overview(Res.string.settings_dest_overview, PmIcons.Grid),
    Mic(Res.string.common_cap_mic, PmIcons.Mic),
    Mouse(Res.string.common_mouse, PmIcons.Mouse),
    Keyboard(Res.string.common_keyboard, PmIcons.Keyboard),
    Screen(Res.string.common_dest_screen, PmIcons.Screen),
}

/** Phones in portrait get a bottom bar; landscape and tablets get a rail on the left. */
@Composable
fun ConnectedShell(
    current: Dest,
    stream: StreamUiState,
    onSelect: (Dest) -> Unit,
    onSettings: () -> Unit,
    showBottomBar: Boolean = true,
    content: @Composable (wide: Boolean) -> Unit,
) {
    // From the whole screen, not the space left: the system keyboard must not flip the layout.
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    val rail = config.screenWidthDp >= 600 || config.screenWidthDp > config.screenHeightDp
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            ScreenShareStrip(stream)
            if (rail) {
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    NavRail(current, stream, onSelect, onSettings)
                    Box(Modifier.weight(1f).fillMaxHeight()) { content(true) }
                }
            } else {
                Box(Modifier.weight(1f).fillMaxWidth()) { content(false) }
                if (showBottomBar) BottomBar(current, stream, onSelect)
            }
        }
        MutedTalkReminder(stream, Modifier.align(Alignment.TopCenter))
        ScreenShareOverlay(stream)
    }
}

/** Color of the small dot on the Mic destination: live, muted, or none when the mic is off. */
private fun micDot(stream: StreamUiState): Color? = when {
    !stream.micOn -> null
    stream.muted -> PmColors.Warn
    stream.link == LinkState.Live -> PmColors.Accent
    else -> PmColors.TextMuted
}

/** Floating dock: the selected destination grows into a white pill with its label. */
@Composable
private fun BottomBar(current: Dest, stream: StreamUiState, onSelect: (Dest) -> Unit) {
    Box(Modifier.fillMaxWidth().background(PmColors.Bg).padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 12.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(68.dp)
                .shadow(24.dp, RoundedCornerShape(24.dp), ambientColor = Color.Black, spotColor = Color.Black)
                .clip(RoundedCornerShape(24.dp))
                .background(PmColors.Dock)
                .border(1.dp, PmColors.DockLine, RoundedCornerShape(24.dp))
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Dest.entries.forEach { d ->
                val selected = d == current
                // The selected item is as wide as its label needs; the others share what's left.
                DockItem(stringResource(d.label), d.icon, selected, if (d == Dest.Mic) micDot(stream) else null, if (selected) Modifier else Modifier.weight(1f)) { onSelect(d) }
            }
        }
    }
}

@Composable
private fun DockItem(label: String, icon: ImageVector, selected: Boolean, dot: Color?, modifier: Modifier, onClick: () -> Unit) {
    val bg by animateColorAsState(if (selected) PmColors.Text else Color.Transparent, PmMotion.color(), label = "dockBg")
    val fg by animateColorAsState(if (selected) PmColors.Bg else PmColors.TextMuted, PmMotion.color(), label = "dockFg")
    val src = remember { MutableInteractionSource() }
    Row(
        modifier
            .height(50.dp)
            .pressScale(src)
            .clip(RoundedCornerShape(17.dp))
            .background(bg)
            .clickable(src, ripple(), role = Role.Tab, onClick = onClick)
            .semantics { this.selected = selected; contentDescription = label }
            .padding(horizontal = if (selected) 14.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Box {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(22.dp))
            if (dot != null) Box(Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-2).dp).size(8.dp).clip(CircleShape).background(dot).border(1.5.dp, if (selected) PmColors.Text else PmColors.Surface, CircleShape))
        }
        AnimatedVisibility(selected, enter = fadeIn(PmMotion.fade()) + expandHorizontally(PmMotion.slide()), exit = fadeOut(PmMotion.exit()) + shrinkHorizontally(PmMotion.exit())) {
            Text(label, color = fg, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 8.dp))
        }
    }
}

@Composable
private fun NavRail(current: Dest, stream: StreamUiState, onSelect: (Dest) -> Unit, onSettings: () -> Unit) {
    // Short screens (phone landscape) drop the labels so all five items fit.
    val compact = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 480
    Column(
        Modifier.width(if (compact) 68.dp else 88.dp).fillMaxHeight().background(PmColors.Bg).padding(vertical = if (compact) 6.dp else 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 8.dp),
    ) {
        Dest.entries.forEach { d ->
            NavItem(stringResource(d.label), d.icon, d == current, if (d == Dest.Mic) micDot(stream) else null, Modifier.width(if (compact) 56.dp else 64.dp), showLabel = !compact) { onSelect(d) }
        }
        Spacer(Modifier.weight(1f))
        NavItem(stringResource(Res.string.common_settings), PmIcons.Sliders, false, null, Modifier.width(if (compact) 56.dp else 64.dp), showLabel = !compact, onClick = onSettings)
    }
    Box(Modifier.width(1.dp).fillMaxHeight().background(PmColors.Surface2))
}

@Composable
private fun NavItem(label: String, icon: ImageVector, selected: Boolean, dot: Color?, modifier: Modifier, showLabel: Boolean = true, onClick: () -> Unit) {
    val bg by animateColorAsState(if (selected) PmColors.Text else Color.Transparent, PmMotion.color(), label = "railBg")
    val fg by animateColorAsState(if (selected) PmColors.Bg else PmColors.TextMuted, PmMotion.color(), label = "railFg")
    val src = remember { MutableInteractionSource() }
    Column(
        modifier
            .pressScale(src)
            .clip(RoundedCornerShape(16.dp))
            .clickable(src, ripple(), role = Role.Tab, onClick = onClick)
            .semantics {
                this.selected = selected
                if (!showLabel) contentDescription = label
            }
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            Modifier.size(width = 56.dp, height = if (showLabel) 34.dp else 44.dp).clip(RoundedCornerShape(14.dp)).background(bg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(22.dp))
            if (dot != null) {
                Box(Modifier.align(Alignment.TopEnd).offset(x = (-12).dp, y = 4.dp).size(8.dp).clip(CircleShape).background(dot))
            }
        }
        if (showLabel) Text(
            label,
            color = if (selected) PmColors.Text else PmColors.TextMuted,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

/** Title row for a connected screen. */
@Composable
fun ScreenHeader(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = {},
) {
    Row(modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) BarIconButton(PmIcons.Back, stringResource(Res.string.common_back), onBack)
        Text(
            title,
            color = PmColors.Text,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = PmDisplay,
            letterSpacing = (-0.4).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = if (onBack != null) 4.dp else 4.dp),
        )
        trailing()
    }
}

@Composable
fun linkStatus(stream: StreamUiState): Pair<String, Color> = when (stream.link) {
    LinkState.Connecting -> stringResource(Res.string.common_connecting) to PmColors.Warn
    LinkState.Reconnecting -> stringResource(Res.string.common_reconnecting) to PmColors.Warn
    LinkState.Standby -> stringResource(Res.string.common_connected) to PmColors.Accent
    LinkState.Live -> stringResource(Res.string.common_connected) to PmColors.Accent
    LinkState.Idle -> stringResource(Res.string.settings_not_connected) to PmColors.TextMuted
}

@Composable
fun LinkChip(stream: StreamUiState) {
    val (t, c) = linkStatus(stream)
    StatusChip(t, c)
}

/** A small rounded button for a shortcut or a PC key. [active] shows a held modifier. */
@Composable
fun KeyChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    icon: ImageVector? = null,
    height: Dp = 44.dp,
    description: String = label,
) {
    val src = remember { MutableInteractionSource() }
    val bg by animateColorAsState(if (active) PmColors.Iris else Color(0xFF12171E), PmMotion.color(), label = "keyBg")
    Row(
        modifier
            .heightIn(min = height)
            .pressScale(src, 0.92f)
            .clip(RoundedCornerShape(PmRadius.Key))
            .background(bg)
            .border(1.dp, if (active) PmColors.Iris else PmColors.DockLine, RoundedCornerShape(PmRadius.Key))
            .clickable(src, ripple(), role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = if (active) PmColors.OnIris else PmColors.Text, modifier = Modifier.size(18.dp))
        if (label.isNotEmpty()) {
            Text(label, color = if (active) PmColors.OnIris else PmColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, textAlign = TextAlign.Center)
        }
    }
}

/** Common shortcuts, shown on Overview and Keyboard. */
data class Shortcut(val label: StringResource, val run: () -> Unit)

val Shortcuts: List<Shortcut> = listOf(
    Shortcut(Res.string.common_copy) { InputChannel.tap(Keys.letter('c'), Mods.CTRL) },
    Shortcut(Res.string.common_paste) { InputChannel.tap(Keys.letter('v'), Mods.CTRL) },
    Shortcut(Res.string.settings_undo) { InputChannel.tap(Keys.letter('z'), Mods.CTRL) },
    Shortcut(Res.string.common_switch_app) { InputChannel.action(InputAction.SwitchApp) },
    Shortcut(Res.string.settings_show_desktop) { InputChannel.action(InputAction.ShowDesktop) },
    Shortcut(Res.string.settings_lock) { InputChannel.action(InputAction.LockScreen) },
    Shortcut(Res.string.settings_play_pause) { InputChannel.tap(Keys.PLAY_PAUSE) },
    Shortcut(Res.string.settings_volume_down) { InputChannel.tap(Keys.VOLUME_DOWN) },
    Shortcut(Res.string.settings_volume_up) { InputChannel.tap(Keys.VOLUME_UP) },
)

@Composable
fun ShortcutRow(modifier: Modifier = Modifier, items: List<Shortcut> = Shortcuts) {
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { KeyChip(stringResource(it.label), it.run, height = 40.dp) }
    }
}

/** How long to wait for any answer before deciding the computer's PhoneInput is too old. */
private const val UNSUPPORTED_AFTER_MS = 3_000L

@Composable
internal fun localizedTransport(transport: app.phoneinput.android.Transport): String = stringResource(when (transport) {
    app.phoneinput.android.Transport.WiFi -> Res.string.common_transport_wifi
    app.phoneinput.android.Transport.Usb -> Res.string.common_transport_usb
    app.phoneinput.android.Transport.Bluetooth -> Res.string.common_transport_bluetooth
})

/** The computer's name to show: the USB host's saved name ("USB cable") is translated, no host is "computer". */
@Composable
internal fun hostLabel(host: app.phoneinput.android.Host?): String = when {
    host == null -> stringResource(Res.string.connect_computer)
    host.usb -> stringResource(Res.string.common_usb_cable)
    else -> host.name
}

private val CJK_GAP = Regex("(?<=[\\u3000-\\u9fff\\uff00-\\uffef]) +(?=[\\u3000-\\u9fff\\uff00-\\uffef])")

/** Drops the spaces a translation puts around a name when the name itself is Chinese ("等待 电脑" → "等待电脑"). */
internal fun String.tidyCjkSpaces(): String = replace(CJK_GAP, "")

/** What the mouse / keyboard screens show while control isn't allowed (null: allowed). */
@Composable
fun controlBlock(stream: StreamUiState, nowMs: Long): Pair<String, String>? =
    controlBlockText(stream, nowMs)?.let { (title, body) -> title.tidyCjkSpaces() to body.tidyCjkSpaces() }

@Composable
private fun controlBlockText(stream: StreamUiState, nowMs: Long): Pair<String, String>? {
    val host = stream.host?.takeIf { it.transport != app.phoneinput.android.Transport.Usb }?.name
        ?: stringResource(Res.string.settings_computer_fallback)
    return when (stream.inputAccess) {
        InputAccess.Allowed -> null
        InputAccess.Pending -> stringResource(Res.string.settings_waiting_for_host, host) to stringResource(Res.string.settings_pending_body, host)
        InputAccess.Denied -> stringResource(Res.string.settings_not_allowed) to stringResource(Res.string.settings_denied_body, host)
        InputAccess.Unavailable -> stringResource(Res.string.settings_not_available_yet) to stream.inputMessage.ifBlank { stringResource(Res.string.settings_unavailable_body, host) }
        InputAccess.Unsupported -> stringResource(Res.string.settings_update_host, host) to stringResource(Res.string.settings_unsupported_body)
        null -> when {
            stream.link != LinkState.Live && stream.link != LinkState.Standby -> stringResource(Res.string.common_connecting) to stringResource(Res.string.settings_connected_control_body)
            stream.inputAskedAtMs != 0L && nowMs - stream.inputAskedAtMs > UNSUPPORTED_AFTER_MS ->
                stringResource(Res.string.settings_update_host, host) to stringResource(Res.string.settings_old_control_body)
            else -> stringResource(Res.string.settings_asking_host, host) to stringResource(Res.string.settings_asking_body)
        }
    }
}

/**
 * Wraps a screen that sends mouse or keyboard input: asks the computer for control while it's
 * shown, and covers the content with the reason while control isn't allowed. [onClose] adds a
 * way out for full-screen content.
 */
@Composable
fun ControlGate(stream: StreamUiState, modifier: Modifier = Modifier, onClose: (() -> Unit)? = null, content: @Composable () -> Unit) {
    DisposableEffect(Unit) {
        InputChannel.want(true)
        onDispose { InputChannel.want(false) }
    }
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(stream.inputAccess) {
        while (stream.inputAccess != InputAccess.Allowed) {
            now = SystemClock.elapsedRealtime()
            delay(500)
        }
    }
    val block = controlBlock(stream, now)
    Box(modifier) {
        content()
        if (block != null) {
            Box(
                Modifier.fillMaxSize().clip(RoundedCornerShape(20.dp)).background(PmColors.Bg.copy(alpha = 0.96f)).clickable(enabled = true, onClick = {}),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    Modifier.widthIn(max = 360.dp).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    IconTile(PmIcons.Mouse, size = 56.dp, tint = PmColors.Iris, background = PmColors.IrisBg)
                    Text(block.first, color = PmColors.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = PmDisplay, textAlign = TextAlign.Center)
                    Text(block.second, color = PmColors.TextMuted, fontSize = 14.sp, textAlign = TextAlign.Center)
                    if (stream.inputAccess == InputAccess.Denied || stream.inputAccess == InputAccess.Unavailable) {
                        AccentButton(stringResource(Res.string.settings_ask_again), onClick = InputChannel::ask, modifier = Modifier.padding(top = 6.dp), container = PmColors.Iris, content = PmColors.OnIris, height = 48.dp)
                    }
                    if (onClose != null) OutlineButton(stringResource(Res.string.pad_leave), onClick = onClose, height = 48.dp)
                }
            }
        }
    }
}

/**
 * Page with a large title that collapses into the top bar as the content scrolls (first 80 dp),
 * the Halo scroll motion. [eyebrow] sits above the big title (status line); [actions] stay in the bar.
 */
@Composable
fun CollapsingPage(
    title: String,
    modifier: Modifier = Modifier,
    eyebrow: (@Composable () -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable () -> Unit = {},
    scroll: androidx.compose.foundation.ScrollState = rememberScrollState(),
    horizontalPadding: Dp = 20.dp,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val y = with(density) { scroll.value.toDp().value }
    val collapse = (y / 80f).coerceIn(0f, 1f)
    val mini = ((y - 44f) / 36f).coerceIn(0f, 1f)
    Box(modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(scroll).padding(start = horizontalPadding, end = horizontalPadding, top = 56.dp, bottom = 24.dp),
        ) {
            Column(
                Modifier.graphicsLayer {
                    alpha = 1f - collapse
                    translationY = -14.dp.toPx() * collapse
                    val s = 1f - 0.06f * collapse
                    scaleX = s; scaleY = s
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                },
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                eyebrow?.invoke()
                Text(title, color = PmColors.Text, fontSize = 34.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, fontFamily = PmDisplay, letterSpacing = (-0.6).sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(18.dp))
            content()
        }
        Row(
            Modifier
                .fillMaxWidth()
                .height(56.dp)
                .background(PmColors.Bg.copy(alpha = collapse))
                .drawBehind { if (collapse > 0f) drawLine(PmColors.Border.copy(alpha = collapse), androidx.compose.ui.geometry.Offset(0f, size.height), androidx.compose.ui.geometry.Offset(size.width, size.height), 1.dp.toPx()) }
                .padding(start = if (onBack != null) 4.dp else horizontalPadding, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) BarIconButton(PmIcons.Back, stringResource(Res.string.common_back), onBack)
            Text(
                title, color = PmColors.Text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, fontFamily = PmDisplay, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = 4.dp).graphicsLayer { alpha = mini },
            )
            actions()
        }
    }
}

/** "CONNECTED · WI-FI · 8 MS" with a live pulse, above big titles. */
@Composable
fun LinkEyebrow(stream: StreamUiState) {
    val (t, c) = linkStatus(stream)
    val transport = stream.host?.transport ?: app.phoneinput.android.Transport.WiFi
    val text = if (stream.link == LinkState.Live && stream.rttMs != null) {
        stringResource(Res.string.settings_eyebrow_live, t, localizedTransport(transport), stream.rttMs).uppercase()
    } else {
        stringResource(Res.string.common_eyebrow, t, localizedTransport(transport)).uppercase()
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        app.phoneinput.ui.components.PulseDot(c, pulsing = c == PmColors.Accent)
        Text(text, color = c, fontSize = 12.sp, fontFamily = app.phoneinput.ui.theme.PmMono, letterSpacing = 1.2.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
