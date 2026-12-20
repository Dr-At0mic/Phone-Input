package app.phoneinput.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.phoneinput.audio.BufferMode
import app.phoneinput.audio.LinkQuality
import app.phoneinput.generated.resources.*
import app.phoneinput.ui.theme.PmColors
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Which kind of link the audio takes, to pick the advice shown when it's struggling. */
enum class LinkKind { WiFi, Usb, Bluetooth }

fun LinkQuality.color(): Color = when (this) {
    LinkQuality.Good -> PmColors.Accent
    LinkQuality.Fair -> PmColors.Warn
    LinkQuality.Poor -> PmColors.Danger
}

/**
 * "Good connection" with a coloured dot; when the link is uneven or poor, one line of advice for
 * this kind of link underneath. Announced politely to screen readers when it changes.
 */
@Composable
fun LinkQualityLine(quality: LinkQuality, kind: LinkKind, modifier: Modifier = Modifier) {
    Column(modifier.semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.size(8.dp).clip(CircleShape).background(quality.color())) {}
            Text(
                stringResource(
                    when (quality) {
                        LinkQuality.Good -> Res.string.link_good
                        LinkQuality.Fair -> Res.string.link_fair
                        LinkQuality.Poor -> Res.string.link_poor
                    },
                ),
                color = PmColors.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            )
        }
        if (quality != LinkQuality.Good) {
            Text(
                stringResource(
                    when (kind) {
                        LinkKind.WiFi -> Res.string.link_hint_wifi
                        LinkKind.Usb -> Res.string.link_hint_usb
                        LinkKind.Bluetooth -> Res.string.link_hint_bluetooth
                    },
                ),
                color = PmColors.TextMuted, fontSize = 12.sp, lineHeight = 16.sp,
            )
        }
    }
}

val BufferMode.label: StringResource
    get() = when (this) {
        BufferMode.LowDelay -> Res.string.buffer_low_delay
        BufferMode.Balanced -> Res.string.buffer_balanced
        BufferMode.Stable -> Res.string.buffer_stable
    }

/** Low delay · Balanced · Stable, as a row of pill buttons. */
@Composable
fun BufferModePicker(mode: BufferMode, onPick: (BufferMode) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        BufferMode.entries.forEach { m ->
            val on = m == mode
            Text(
                stringResource(m.label),
                color = if (on) PmColors.OnAccent else PmColors.Text,
                fontSize = 12.sp,
                fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (on) PmColors.Accent else Color.Transparent)
                    .border(1.dp, if (on) PmColors.Accent else PmColors.BorderStrong, CircleShape)
                    .clickable(role = Role.RadioButton) { onPick(m) }
                    .semantics { selected = on }
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                maxLines = 1,
            )
        }
    }
}
