package app.phoneinput.android.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.phoneinput.android.Transport
import app.phoneinput.android.stream.LinkState
import app.phoneinput.android.stream.StreamController
import app.phoneinput.android.stream.StreamUiState
import app.phoneinput.ui.components.AccentButton
import app.phoneinput.ui.components.BarIconButton
import app.phoneinput.ui.components.PulseRings
import app.phoneinput.ui.components.rise
import app.phoneinput.ui.icons.PmIcons
import app.phoneinput.ui.theme.PmColors
import app.phoneinput.ui.theme.PmDisplay
import app.phoneinput.ui.theme.PmMono
import kotlinx.coroutines.delay
import app.phoneinput.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Shown between tapping a computer and the Overview hub: the phone and the computer with a flowing
 * link, and three checks that tick off as the session comes up. [onReady] fires shortly after
 * the computer answers; [onOpen] lets the user skip the short pause.
 */
@Composable
fun ConnectingScreen(stream: StreamUiState, onOpen: () -> Unit) {
    val context = LocalContext.current
    val answered = stream.link == LinkState.Live || stream.link == LinkState.Standby
    // Checks tick one after another so each change is readable (0..3 done).
    var done by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { delay(350); if (done < 1) done = 1 }
    LaunchedEffect(answered) {
        if (answered) {
            while (done < 3) { delay(320); done++ }
            delay(650)
            onOpen()
        }
    }
    val host = stream.host
    val transport = host?.transport ?: Transport.WiFi
    val ready = done >= 3

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            BarIconButton(PmIcons.Close, stringResource(Res.string.common_cancel), { StreamController.stop(context) })
        }
        Spacer(Modifier.weight(0.6f))
        LinkDiagram(ready, Modifier.widthIn(max = 340.dp).fillMaxWidth().height(170.dp).rise(0))
        Spacer(Modifier.height(28.dp))
        AnimatedContent(ready, transitionSpec = { (fadeIn(tween(220)) + scaleIn(initialScale = 0.96f)) togetherWith fadeOut(tween(140)) }, label = "title") { r ->
            Text(
                if (r) stringResource(Res.string.common_connected) else if (stream.link == LinkState.Reconnecting) stringResource(Res.string.common_reconnecting) else stringResource(Res.string.common_connecting),
                color = PmColors.Text, fontSize = 28.sp, fontWeight = FontWeight.Bold, fontFamily = PmDisplay, textAlign = TextAlign.Center,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        Spacer(Modifier.height(8.dp))
        val name = host?.name ?: stringResource(Res.string.connect_computer)
        val link = localizedTransport(transport)
        val sub = when {
            host?.usb == true -> name
            host != null && host.address != host.name -> stringResource(Res.string.common_status, name, host.address, link)
            else -> stringResource(Res.string.common_eyebrow, name, link)
        }
        Text(sub, color = PmColors.TextFaint, fontSize = 13.sp, fontFamily = PmMono, textAlign = TextAlign.Center, modifier = Modifier.rise(1))
        Spacer(Modifier.height(28.dp))
        Column(
            Modifier.widthIn(max = 420.dp).fillMaxWidth().rise(2)
                .background(PmColors.Surface, RoundedCornerShape(24.dp))
                .border(1.dp, PmColors.Border, RoundedCornerShape(24.dp))
                .padding(horizontal = 18.dp, vertical = 4.dp),
        ) {
            CheckRow(stringResource(Res.string.connection_reaching_computer, name), 0, done, link)
            CheckRow(stringResource(Res.string.connection_computer_answered), 1, done, if (answered) stringResource(Res.string.connection_ok) else "")
            CheckRow(stringResource(Res.string.connection_audio_input_channels), 2, done, if (ready) stringResource(Res.string.common_ready) else "", last = true)
        }
        Spacer(Modifier.weight(1f))
        if (ready) {
            AccentButton(stringResource(Res.string.connection_open_controls), onClick = onOpen, icon = PmIcons.ArrowRight, modifier = Modifier.fillMaxWidth().rise(0), height = 56.dp)
        } else {
            Text(
                stringResource(Res.string.connection_first_use_permission_note),
                color = PmColors.TextMuted, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(bottom = 16.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun CheckRow(label: String, index: Int, done: Int, meta: String, last: Boolean = false) {
    val isDone = index < done
    val isNow = index == done
    val color by animateColorAsState(if (index <= done) PmColors.Text else PmColors.TextFaint, tween(300), label = "check")
    Row(
        Modifier.fillMaxWidth().height(54.dp).then(
            if (!last) Modifier.drawLineBelow() else Modifier,
        ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            when {
                isDone -> Box(Modifier.size(22.dp).rise(0).background(PmColors.AccentBg, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(PmIcons.Check, contentDescription = null, tint = PmColors.Accent, modifier = Modifier.size(13.dp))
                }
                isNow -> CircularProgressIndicator(Modifier.size(18.dp), color = PmColors.Accent, trackColor = PmColors.BorderStrong, strokeWidth = 2.dp)
                else -> Box(Modifier.size(8.dp).background(PmColors.BorderStrong, CircleShape))
            }
        }
        Text(label, color = color, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f), maxLines = 1)
        if (isDone) Text(meta, color = PmColors.TextFaint, fontSize = 12.sp, fontFamily = PmMono)
    }
}

private fun Modifier.drawLineBelow(): Modifier = this.drawBehind {
    drawLine(PmColors.Border, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
}

/** Phone and computer joined by a dashed line that flows while connecting and turns mint when ready. */
@Composable
private fun LinkDiagram(ready: Boolean, modifier: Modifier) {
    val t = rememberInfiniteTransition(label = "flow")
    val phase by t.animateFloat(0f, 1f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart), label = "phase")
    val line by animateColorAsState(if (ready) PmColors.Accent else PmColors.BorderStrong, tween(400), label = "line")
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxWidth().height(4.dp).padding(horizontal = 70.dp)) {
            val step = 10.dp.toPx()
            drawLine(
                line, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 2.dp.toPx(), StrokeCap.Round,
                PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 6.dp.toPx()), -phase * step),
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Device(PmIcons.Phone, PmColors.Accent, pulsing = true, badge = false)
            Device(PmIcons.Monitor, PmColors.Iris, pulsing = ready, badge = ready)
        }
    }
}

@Composable
private fun Device(icon: ImageVector, ring: androidx.compose.ui.graphics.Color, pulsing: Boolean, badge: Boolean) {
    Box(Modifier.size(104.dp), contentAlignment = Alignment.Center) {
        if (pulsing) PulseRings(ring, Modifier.size(104.dp), rings = 2)
        Box(
            Modifier.size(84.dp).background(PmColors.Surface, RoundedCornerShape(26.dp)).border(1.dp, PmColors.BorderStrong, RoundedCornerShape(26.dp)),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = null, tint = PmColors.Text, modifier = Modifier.size(34.dp)) }
        if (badge) {
            Box(
                Modifier.align(Alignment.TopEnd).offset((-2).dp, 2.dp).rise(0).size(30.dp).background(PmColors.Bg, CircleShape).padding(3.dp).background(PmColors.Accent, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(PmIcons.Check, contentDescription = null, tint = PmColors.OnAccent, modifier = Modifier.size(15.dp)) }
        }
    }
}
