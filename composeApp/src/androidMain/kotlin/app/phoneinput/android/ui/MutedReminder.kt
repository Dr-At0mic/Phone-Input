package app.phoneinput.android.ui

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.phoneinput.android.stream.MUTED_TALK_SHOW_MS
import app.phoneinput.android.stream.StreamController
import app.phoneinput.android.stream.StreamUiState
import app.phoneinput.android.stream.showMutedTalk
import app.phoneinput.ui.components.AccentButton
import app.phoneinput.ui.components.BarIconButton
import app.phoneinput.ui.icons.PmIcons
import app.phoneinput.ui.theme.PmColors
import kotlinx.coroutines.delay
import app.phoneinput.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * "You're muted" card that drops in over any connected screen while the mic hears the user
 * talking muted, and leaves [MUTED_TALK_SHOW_MS] after they stop. Unmute, or close it for now.
 */
@Composable
fun MutedTalkReminder(stream: StreamUiState, modifier: Modifier = Modifier) {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(stream.mutedTalkAtMs) {
        now = SystemClock.elapsedRealtime()
        while (stream.mutedTalkAtMs > 0L && now - stream.mutedTalkAtMs < MUTED_TALK_SHOW_MS) {
            delay(250)
            now = SystemClock.elapsedRealtime()
        }
    }
    AnimatedVisibility(
        visible = stream.showMutedTalk(now),
        modifier = modifier,
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
    ) {
        Row(
            Modifier
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .shadow(12.dp, RoundedCornerShape(20.dp))
                .clip(RoundedCornerShape(20.dp))
                .background(PmColors.WarnBg)
                .border(1.dp, PmColors.WarnLine, RoundedCornerShape(20.dp))
                .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp)
                .semantics { liveRegion = LiveRegionMode.Assertive },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(PmIcons.MicOff, contentDescription = null, tint = PmColors.Warn, modifier = Modifier.size(22.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(Res.string.input_muted_reminder_title), color = PmColors.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(stringResource(Res.string.input_muted_reminder_body), color = PmColors.TextBody, fontSize = 13.sp)
            }
            AccentButton(
                stringResource(Res.string.common_unmute),
                onClick = { StreamController.setMuted(false) },
                container = PmColors.Warn,
                content = PmColors.OnWarn,
                height = 40.dp,
                horizontalPadding = 14.dp,
            )
            BarIconButton(PmIcons.Close, stringResource(Res.string.input_hide_reminder), onClick = { StreamController.dismissMutedTalk() }, size = 40.dp)
        }
    }
}
