package app.phoneinput.android.ui

import android.content.Intent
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
    val basic = preferBasic || !(usb || wireless)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Screen", color = PmColors.Text, fontSize = 32.sp, fontWeight = FontWeight.SemiBold)
        if (bluetooth) {
            Text("Screens need Wi-Fi or a USB cable. Bluetooth is too slow for video.", color = PmColors.Warn, fontSize = 14.sp)
        }

        BigCard(
            icon = PmIcons.Monitor,
            title = "See the computer's screen",
            body = "Use the computer from here: tap to click, or move a pointer like a touchpad. Its sound can come along.",
        ) {
            AccentButton("Open", onClick = onOpenPcScreen, enabled = live && !bluetooth, height = 44.dp, container = PmColors.Iris, content = PmColors.OnIris)
        }

        BigCard(
            icon = PmIcons.Phone,
            title = "Show this phone on the computer",
            body = when {
                stream.screenShared -> "Shown now. Use the strip at the top to pause or stop."
                !basic -> "Full control: the computer's mouse and keyboard work on this phone (USB or Wireless debugging is on)."
                controlAvailable && controlOn -> "Basic mode: the computer can tap, swipe and type. Android asks to record the screen each time."
                controlAvailable -> "Basic mode: view only until you turn on PhoneInput control below. Android asks to record the screen each time."
                else -> "Basic mode: view only. For control, turn on USB or Wireless debugging below."
            },
        ) {
            AccentButton(
                if (stream.screenShared) "Shown" else "Show on computer",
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
                    title = "Phone sound on the computer",
                    subtitle = when {
                        stream.phoneSoundOn -> "Playing on the computer's speakers"
                        stream.phoneSound -> "Starting…"
                        else -> "Videos, music and games. Some apps don't allow it."
                    },
                    checked = stream.phoneSound,
                    onCheckedChange = { on -> StreamController.update { it.copy(phoneSound = on) } },
                )
            }
        }

        SectionLabel("Full control setup", Modifier.padding(top = 6.dp))
        Text(
            "Turn on USB debugging once: the computer can then use this phone like its own screen, keys and all. Nothing else is installed.",
            color = PmColors.TextMuted,
            fontSize = 13.sp,
        )
        CheckRow(
            done = dev,
            title = "Developer options",
            body = "Settings › About phone › tap Build number 7 times.",
            action = if (!dev) "Open" to { context.startActivity(Intent(Settings.ACTION_DEVICE_INFO_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } else null,
        )
        CheckRow(
            done = usb || wireless,
            title = if (wireless && !usb) "Wireless debugging" else "USB debugging",
            body = "Developer options › USB debugging (or Wireless debugging, then pair on the computer). Tap Allow when the computer asks.",
            action = if (dev && !(usb || wireless)) "Open" to { context.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } else null,
        )
        if (controlAvailable) {
            SectionLabel("Basic mode", Modifier.padding(top = 6.dp))
            CheckRow(
                done = controlOn,
                title = "PhoneInput control",
                body = "Without debugging, the computer can still tap and type through Accessibility › PhoneInput control.",
                action = if (!controlOn) "Open" to { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } else null,
            )
        }
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(PmRadius.Tile)).background(PmColors.Surface).border(1.dp, PmColors.Border, RoundedCornerShape(PmRadius.Tile))) {
            SwitchRow(
                title = "Always use Basic mode",
                subtitle = "Even when debugging is on",
                checked = preferBasic,
                onCheckedChange = settings.preferBasicScreen::set,
            )
        }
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
            if (done) Icon(PmIcons.Check, contentDescription = "Done", tint = PmColors.OnAccent, modifier = Modifier.size(16.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = PmColors.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(body, color = PmColors.TextMuted, fontSize = 12.sp)
        }
        action?.let { (label, onClick) -> OutlineButton(label, onClick = onClick, height = 38.dp) }
    }
}
