package app.phoneinput.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.phoneinput.gamepad.PadGames
import app.phoneinput.generated.resources.*
import app.phoneinput.ui.theme.PmColors
import app.phoneinput.ui.theme.PmRadius
import org.jetbrains.compose.resources.stringResource

/** What virtual controllers mean for anti-cheat, and which games to stay out of. The same text on both apps. */
@Composable
fun PadSafetyContent(modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(Res.string.pad_safety_body), color = PmColors.TextBody, fontSize = 14.sp, lineHeight = 20.sp)
        Group(stringResource(Res.string.pad_safety_avoid), PadGames.avoid.joinToString(), PmColors.Danger, PmColors.DangerBg)
        Group(stringResource(Res.string.pad_safety_unclear), PadGames.unclear.joinToString(), PmColors.Warn, PmColors.WarnBg)
        Group(stringResource(Res.string.pad_safety_fine), stringResource(Res.string.pad_safety_fine_body), PmColors.Accent, PmColors.AccentBg)
        Text(stringResource(Res.string.pad_safety_turbo), color = PmColors.TextMuted, fontSize = 13.sp, lineHeight = 19.sp)
        Text(stringResource(Res.string.pad_safety_checked, PadGames.CHECKED), color = PmColors.TextMuted, fontSize = 13.sp, lineHeight = 19.sp)
    }
}

@Composable
private fun Group(title: String, body: String, color: Color, background: Color) {
    val shape = RoundedCornerShape(PmRadius.Control)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(background).border(1.dp, color.copy(alpha = 0.35f), shape).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(title, color = color, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Text(body, color = PmColors.Text, fontSize = 14.sp, lineHeight = 20.sp)
    }
}
