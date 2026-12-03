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
import app.phoneinput.ui.components.BarIconButton
import app.phoneinput.ui.components.StatusChip
import app.phoneinput.ui.icons.PmIcons
import app.phoneinput.ui.theme.PmColors
import kotlinx.coroutines.delay

/** Screens reachable while connected. */
enum class Dest(val label: String, val icon: ImageVector) {
    Overview("Overview", PmIcons.Grid),
    Mic("Mic", PmIcons.Mic),
    Mouse("Mouse", PmIcons.Mouse),
    Keyboard("Keyboard", PmIcons.Keyboard),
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
        if (rail) {
            Row(Modifier.fillMaxSize()) {
                NavRail(current, stream, onSelect, onSettings)
                Box(Modifier.weight(1f).fillMaxHeight()) { content(true) }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth()) { content(false) }
                if (showBottomBar) BottomBar(current, stream, onSelect)
            }
        }
    }
}

/** Color of the small dot on the Mic destination: live, muted, or none when the mic is off. */
private fun micDot(stream: StreamUiState): Color? = when {
    !stream.micOn -> null
    stream.muted -> PmColors.Warn
    stream.link == LinkState.Live -> PmColors.Accent
    else -> PmColors.TextMuted
}

@Composable
private fun BottomBar(current: Dest, stream: StreamUiState, onSelect: (Dest) -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(PmColors.Surface).padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceAround,
    ) {
        Dest.entries.forEach { d ->
            NavItem(d.label, d.icon, d == current, if (d == Dest.Mic) micDot(stream) else null, Modifier.weight(1f)) { onSelect(d) }
        }
    }
}

@Composable
private fun NavRail(current: Dest, stream: StreamUiState, onSelect: (Dest) -> Unit, onSettings: () -> Unit) {
    // Short screens (phone landscape) drop the labels so all five items fit.
    val compact = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 480
    Column(
        Modifier.width(if (compact) 68.dp else 84.dp).fillMaxHeight().background(PmColors.Surface).padding(vertical = if (compact) 4.dp else 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (compact) 0.dp else 4.dp),
    ) {
        Dest.entries.forEach { d ->
            NavItem(d.label, d.icon, d == current, if (d == Dest.Mic) micDot(stream) else null, Modifier.width(64.dp), showLabel = !compact) { onSelect(d) }
        }
        Spacer(Modifier.weight(1f))
        NavItem("Settings", PmIcons.Sliders, false, null, Modifier.width(64.dp), showLabel = !compact, onClick = onSettings)
    }
}

@Composable
private fun NavItem(label: String, icon: ImageVector, selected: Boolean, dot: Color?, modifier: Modifier, showLabel: Boolean = true, onClick: () -> Unit) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics {
                this.selected = selected
                if (!showLabel) contentDescription = label
            }
            .padding(vertical = if (showLabel) 6.dp else 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            Modifier
                .size(width = 56.dp, height = 30.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(if (selected) PmColors.AccentBg else Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = if (selected) PmColors.Accent else PmColors.TextMuted, modifier = Modifier.size(22.dp))
            if (dot != null) {
                Box(Modifier.align(Alignment.TopEnd).offset(x = (-12).dp, y = 3.dp).size(8.dp).clip(CircleShape).background(dot))
            }
        }
        if (showLabel) Text(
            label,
            color = if (selected) PmColors.Text else PmColors.TextMuted,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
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
        if (onBack != null) BarIconButton(PmIcons.Back, "Back", onBack)
        Text(
            title,
            color = PmColors.Text,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = if (onBack != null) 4.dp else 0.dp),
        )
        trailing()
    }
}

@Composable
fun linkStatus(stream: StreamUiState): Pair<String, Color> = when (stream.link) {
    LinkState.Connecting -> "Connecting…" to PmColors.Warn
    LinkState.Reconnecting -> "Reconnecting…" to PmColors.Warn
    LinkState.Standby -> "Connected" to PmColors.Accent
    LinkState.Live -> "Connected" to PmColors.Accent
    LinkState.Idle -> "Not connected" to PmColors.TextMuted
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
    Row(
        modifier
            .heightIn(min = height)
            .clip(RoundedCornerShape(12.dp))
            .background(if (active) PmColors.AccentBg else PmColors.Surface2)
            .border(1.dp, if (active) PmColors.Accent else PmColors.Border, RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = if (active) PmColors.Accent else PmColors.Text, modifier = Modifier.size(18.dp))
        if (label.isNotEmpty()) {
            Text(label, color = if (active) PmColors.Accent else PmColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, textAlign = TextAlign.Center)
        }
    }
}

/** Common shortcuts, shown on Overview and Keyboard. */
data class Shortcut(val label: String, val run: () -> Unit)

val Shortcuts: List<Shortcut> = listOf(
    Shortcut("Copy") { InputChannel.tap(Keys.letter('c'), Mods.CTRL) },
    Shortcut("Paste") { InputChannel.tap(Keys.letter('v'), Mods.CTRL) },
    Shortcut("Undo") { InputChannel.tap(Keys.letter('z'), Mods.CTRL) },
    Shortcut("Switch app") { InputChannel.action(InputAction.SwitchApp) },
    Shortcut("Show desktop") { InputChannel.action(InputAction.ShowDesktop) },
    Shortcut("Lock") { InputChannel.action(InputAction.LockScreen) },
    Shortcut("Play/Pause") { InputChannel.tap(Keys.PLAY_PAUSE) },
    Shortcut("Vol −") { InputChannel.tap(Keys.VOLUME_DOWN) },
    Shortcut("Vol +") { InputChannel.tap(Keys.VOLUME_UP) },
)

@Composable
fun ShortcutRow(modifier: Modifier = Modifier, items: List<Shortcut> = Shortcuts) {
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { KeyChip(it.label, it.run, height = 40.dp) }
    }
}

/** How long to wait for any answer before deciding the computer's PhoneInput is too old. */
private const val UNSUPPORTED_AFTER_MS = 3_000L

/** What the mouse / keyboard screens show while control isn't allowed (null: allowed). */
fun controlBlock(stream: StreamUiState, nowMs: Long): Pair<String, String>? {
    val host = stream.host?.takeIf { it.transport != app.phoneinput.android.Transport.Usb }?.name ?: "the computer"
    return when (stream.inputAccess) {
        InputAccess.Allowed -> null
        InputAccess.Pending -> "Waiting for $host" to "Click Allow on $host to let this phone use its mouse and keyboard."
        InputAccess.Denied -> "Not allowed" to "$host said no. Ask again, then click Allow on the computer."
        InputAccess.Unavailable -> "Not available yet" to stream.inputMessage.ifBlank { "$host can't take mouse and keyboard input right now." }
        InputAccess.Unsupported -> "Update PhoneInput on $host" to "The PhoneInput there is too old for mouse and keyboard."
        null -> when {
            stream.link != LinkState.Live && stream.link != LinkState.Standby -> "Connecting…" to "Mouse and keyboard work once the phone is connected."
            stream.inputAskedAtMs != 0L && nowMs - stream.inputAskedAtMs > UNSUPPORTED_AFTER_MS ->
                "Update PhoneInput on $host" to "The PhoneInput there doesn't answer mouse and keyboard requests; it's too old."
            else -> "Asking $host…" to "Click Allow on the computer when it asks."
        }
    }
}

/**
 * Wraps a screen that sends mouse or keyboard input: asks the computer for control while it's
 * shown, and covers the content with the reason while control isn't allowed.
 */
@Composable
fun ControlGate(stream: StreamUiState, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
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
                    Icon(PmIcons.Mouse, contentDescription = null, tint = PmColors.Accent, modifier = Modifier.size(36.dp))
                    Text(block.first, color = PmColors.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Text(block.second, color = PmColors.TextMuted, fontSize = 14.sp, textAlign = TextAlign.Center)
                    if (stream.inputAccess == InputAccess.Denied || stream.inputAccess == InputAccess.Unavailable) {
                        AccentButton("Ask again", onClick = InputChannel::ask, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
        }
    }
}
