package app.phoneinput.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.ApplicationScope
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import app.phoneinput.desktop.DesktopController
import app.phoneinput.desktop.DesktopState
import app.phoneinput.desktop.share.ShareRequest
import app.phoneinput.desktop.share.ShareSession
import app.phoneinput.ui.components.AccentButton
import app.phoneinput.ui.components.IconTile
import app.phoneinput.ui.components.OutlineButton
import app.phoneinput.ui.components.PulseDot
import app.phoneinput.ui.components.SwitchRow
import app.phoneinput.ui.icons.PmIcons
import app.phoneinput.ui.theme.PhoneInputTheme
import app.phoneinput.ui.theme.PmColors
import app.phoneinput.ui.theme.PmMono
import app.phoneinput.ui.theme.PmRadius
import java.awt.GraphicsEnvironment

/** Phones asking to see this computer's screen, then phones that see it. Top of the main pane. */
@Composable
fun ShareCards(state: DesktopState, controller: DesktopController) {
    state.shareRequests.forEach { key(it.id) { ShareRequestCard(it, state, controller) } }
    state.shareSessions.forEach { key(it.id) { ShareSessionCard(it, state, controller) } }
}

@Composable
private fun ShareRequestCard(req: ShareRequest, state: DesktopState, controller: DesktopController) {
    var control by remember { mutableStateOf(false) }
    var display by remember { mutableIntStateOf(0) }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(PmRadius.Tile)).background(PmColors.IrisBg)
            .border(1.dp, PmColors.IrisLine, RoundedCornerShape(PmRadius.Tile))
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            IconTile(PmIcons.Monitor, size = 40.dp, tint = PmColors.Iris, background = PmColors.Bg.copy(alpha = 0.5f))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("${req.phoneName} wants to see this computer's screen", color = PmColors.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text("Allow only if the phone shows the same code.", color = PmColors.IrisSoft.copy(alpha = 0.85f), fontSize = 12.sp)
            }
            Text(
                req.code.chunked(3).joinToString(" "),
                color = PmColors.Text,
                fontFamily = PmMono,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(PmRadius.Control)).background(PmColors.Bg.copy(alpha = 0.6f)).padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
        if (state.displays.size > 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Show", color = PmColors.TextMuted, fontSize = 13.sp)
                state.displays.forEach { d ->
                    Chip("${d.name} · ${d.width}×${d.height}", selected = display == d.index) { display = d.index }
                }
            }
        }
        if (req.wantsControl) {
            SwitchRow(
                title = "Let it use the mouse and keyboard",
                subtitle = "Off: it can only watch",
                checked = control,
                onCheckedChange = { control = it },
                minHeight = 48.dp,
                padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp, vertical = 4.dp),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End), modifier = Modifier.fillMaxWidth()) {
            OutlineButton("Don't allow", onClick = { controller.answerShare(req.id, false, false, 0) }, height = 40.dp, borderColor = PmColors.IrisLine)
            AccentButton("Allow", onClick = { controller.answerShare(req.id, true, control, display) }, height = 40.dp, container = PmColors.Iris, content = PmColors.OnIris)
        }
    }
}

@Composable
private fun ShareSessionCard(s: ShareSession, state: DesktopState, controller: DesktopController) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(PmRadius.Tile)).background(PmColors.IrisBg)
            .border(1.dp, PmColors.IrisLine, RoundedCornerShape(PmRadius.Tile))
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PulseDot(if (s.paused) PmColors.Warn else PmColors.Iris, pulsing = !s.paused, size = 8.dp)
        Icon(PmIcons.Monitor, contentDescription = null, tint = PmColors.Iris, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f)) {
            Text(
                (if (s.paused) "Paused: " else "This screen is shown on ") + s.phoneName,
                color = PmColors.Text,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                (if (s.control) "It can use the mouse and keyboard" else "View only") + (if (!s.paused && s.fps > 0) " · ${s.fps} fps" else ""),
                color = PmColors.TextMuted,
                fontSize = 12.sp,
            )
        }
        OutlineButton(if (s.control) "View only" else "Allow control", onClick = { controller.setShareControl(s.id, !s.control) }, height = 36.dp, contentColor = PmColors.IrisSoft, borderColor = PmColors.IrisLine)
        OutlineButton(if (s.paused) "Resume" else "Pause", onClick = { controller.setSharePaused(s.id, !s.paused) }, height = 36.dp, contentColor = PmColors.IrisSoft, borderColor = PmColors.IrisLine)
        OutlineButton("Stop", onClick = { controller.stopShare(s.id) }, height = 36.dp, contentColor = PmColors.Danger, borderColor = PmColors.DangerLine)
    }
}

@Composable
private fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text,
        color = if (selected) PmColors.OnIris else PmColors.TextBody,
        fontSize = 12.sp,
        modifier = Modifier.clip(CircleShape).background(if (selected) PmColors.Iris else PmColors.Bg.copy(alpha = 0.5f))
            .clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp),
    )
}

/**
 * While a phone sees this screen: a small bar at the top of the shared display that says so, with
 * View only / Pause / Stop. Always on top, so it's in the picture too.
 */
@Composable
fun ApplicationScope.SharingBar(state: DesktopState, controller: DesktopController) {
    val s = state.shareSessions.firstOrNull() ?: return
    key(s.id, s.display) {
        val bounds = remember(s.display) {
            runCatching {
                val env = GraphicsEnvironment.getLocalGraphicsEnvironment()
                val devices = listOf(env.defaultScreenDevice) + env.screenDevices.filter { it != env.defaultScreenDevice }
                devices[s.display.coerceIn(0, devices.size - 1)].defaultConfiguration.bounds
            }.getOrNull()
        }
        val width = 520
        val windowState = rememberWindowState(
            size = DpSize(width.dp, 46.dp),
            position = if (bounds != null) WindowPosition((bounds.x + (bounds.width - width) / 2).dp, (bounds.y + 8).dp) else WindowPosition(Alignment.TopCenter),
        )
        Window(
            onCloseRequest = { controller.stopShare(s.id) },
            state = windowState,
            title = "PhoneInput sharing",
            undecorated = true,
            transparent = true,
            alwaysOnTop = true,
            focusable = false,
            resizable = false,
        ) {
            PhoneInputTheme {
                Box(Modifier.fillMaxSize().clip(CircleShape).background(Color(0xF0141A3A)).border(1.dp, PmColors.Iris, CircleShape)) {
                    Row(
                        Modifier.fillMaxSize().padding(start = 16.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PulseDot(if (s.paused) PmColors.Warn else PmColors.Danger, pulsing = !s.paused, size = 8.dp)
                        Text(
                            (if (s.paused) "Paused · " else "Sharing screen with ") + s.phoneName,
                            color = PmColors.Text,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        BarButton(if (s.control) "View only" else "Allow control") { controller.setShareControl(s.id, !s.control) }
                        BarButton(if (s.paused) "Resume" else "Pause") { controller.setSharePaused(s.id, !s.paused) }
                        BarButton("Stop", PmColors.Danger) { controller.stopShare(s.id) }
                    }
                }
            }
        }
    }
}

@Composable
private fun BarButton(text: String, color: Color = PmColors.Text, onClick: () -> Unit) {
    Text(
        text,
        color = color,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(CircleShape).background(PmColors.Bg.copy(alpha = 0.5f)).clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    )
}
