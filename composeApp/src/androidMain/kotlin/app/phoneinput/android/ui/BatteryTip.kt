package app.phoneinput.android.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.phoneinput.android.AppSettings
import app.phoneinput.android.BackgroundRun
import app.phoneinput.generated.resources.*
import app.phoneinput.ui.components.AccentButton
import app.phoneinput.ui.components.OutlineButton
import app.phoneinput.ui.theme.PmColors
import org.jetbrains.compose.resources.stringResource

/** Whether Android may stop PhoneInput in the background; re-checked each time the app comes back. */
@Composable
internal fun rememberBackgroundRestricted(): Boolean {
    val context = LocalContext.current
    var restricted by remember { mutableStateOf(BackgroundRun.restricted(context)) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { restricted = BackgroundRun.restricted(context) }
    }
    return restricted
}

/**
 * Asks once, while streaming, to let PhoneInput run without battery limits, so the mic isn't cut
 * when the screen goes off. Hidden once allowed or after "Later" (Settings keeps the switch).
 */
@Composable
internal fun BatteryTip(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val settings = remember { AppSettings.get(context) }
    val dismissed by settings.batteryTipDismissed.state.collectAsState()
    val restricted = rememberBackgroundRestricted()
    if (dismissed || !restricted) return
    val brand = remember { BackgroundRun.aggressiveBrand() }
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(PmColors.Surface)
            .border(1.dp, PmColors.Warn.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(stringResource(Res.string.battery_title), color = PmColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Text(
            if (brand != null) {
                stringResource(Res.string.battery_body_brand, android.os.Build.MANUFACTURER.replaceFirstChar { it.uppercase() })
            } else {
                stringResource(Res.string.battery_body)
            },
            color = PmColors.TextMuted, fontSize = 13.sp,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AccentButton(stringResource(Res.string.common_allow), onClick = { BackgroundRun.request(context) }, height = 36.dp, horizontalPadding = 14.dp)
            if (brand != null) {
                OutlineButton(
                    stringResource(Res.string.battery_tips),
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(BackgroundRun.tipsUrl(brand))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    },
                    height = 36.dp, horizontalPadding = 14.dp,
                )
            }
            OutlineButton(stringResource(Res.string.update_later), onClick = { settings.batteryTipDismissed.set(true) }, height = 36.dp, horizontalPadding = 14.dp)
        }
    }
}
