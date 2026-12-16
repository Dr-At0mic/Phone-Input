package app.phoneinput.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.phoneinput.ui.icons.PmIcons
import app.phoneinput.ui.theme.PmColors
import app.phoneinput.update.UpdateState
import app.phoneinput.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * "A new version is available" card. Shows nothing unless an update was found, so callers can
 * place it unconditionally. [installLabel] differs per platform ("Restart to update" / "Install").
 */
@Composable
fun UpdateBanner(
    state: UpdateState,
    installLabel: String,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
    onOpenPage: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (title, body) = when (state) {
        is UpdateState.Available -> stringResource(Res.string.update_available, state.release.version) to
            if (state.asset != null) stringResource(Res.string.update_download_body) else stringResource(Res.string.update_page_body)
        is UpdateState.Downloading -> stringResource(Res.string.update_downloading, state.release.version) to
            (state.progress?.let { stringResource(Res.string.common_percent, (it * 100).toInt()) } ?: stringResource(Res.string.update_starting))
        is UpdateState.Ready -> stringResource(Res.string.update_ready, state.release.version) to stringResource(Res.string.update_ready_body)
        is UpdateState.Installing -> stringResource(Res.string.update_installing, state.release.version) to stringResource(Res.string.update_installing_body)
        else -> return
    }
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(PmColors.Surface)
            .border(1.dp, PmColors.Accent.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(PmIcons.AppMark, contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(20.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = PmColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(body, color = PmColors.TextMuted, fontSize = 13.sp)
            }
        }
        val buttons: List<Pair<String, () -> Unit>> = when (state) {
            is UpdateState.Available -> if (state.asset != null) listOf(stringResource(Res.string.update_download) to onDownload) else listOf(stringResource(Res.string.update_open_releases) to { onOpenPage(state.release.pageUrl) })
            is UpdateState.Ready -> listOf(installLabel to onInstall)
            else -> emptyList()
        }
        if (buttons.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                buttons.forEach { (label, action) -> AccentButton(label, onClick = action, height = 36.dp) }
                OutlineButton(stringResource(Res.string.update_later), onClick = onDismiss, height = 36.dp)
            }
        }
    }
}

/** One-line status for a settings row ("Up to date", "Downloading 40%", …). */
@Composable
fun UpdateState.summary(): String = when (this) {
    UpdateState.Disabled -> stringResource(Res.string.update_disabled)
    UpdateState.Idle -> stringResource(Res.string.update_check)
    UpdateState.Checking -> stringResource(Res.string.update_checking)
    UpdateState.UpToDate -> stringResource(Res.string.update_up_to_date)
    is UpdateState.Available -> stringResource(Res.string.update_version_available, release.version)
    is UpdateState.Downloading -> progress?.let {
        stringResource(Res.string.update_downloading_summary, release.version, (it * 100).toInt())
    } ?: stringResource(Res.string.update_downloading_summary_no_progress, release.version)
    is UpdateState.Ready -> stringResource(Res.string.update_ready_summary, release.version)
    is UpdateState.Installing -> stringResource(Res.string.update_installing_summary, release.version)
    is UpdateState.Failed -> message
}
