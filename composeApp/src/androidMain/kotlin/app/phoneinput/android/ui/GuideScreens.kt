package app.phoneinput.android.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.phoneinput.ui.components.AccentButton
import app.phoneinput.ui.components.BarIconButton
import app.phoneinput.ui.components.OutlineButton
import app.phoneinput.ui.icons.PmIcons
import app.phoneinput.ui.theme.PmColors
import app.phoneinput.ui.theme.PmMono
import app.phoneinput.ui.theme.PmDisplay
import app.phoneinput.ui.components.PulseRings
import app.phoneinput.ui.components.rise
import androidx.compose.foundation.border
import app.phoneinput.update.ReleaseFeed
import app.phoneinput.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/** Where the computer app is downloaded from (Windows and Linux installers). */
const val DESKTOP_DOWNLOAD_URL = ReleaseFeed.RELEASES_PAGE

/** Short form to read out or type on the computer. */
private val DESKTOP_DOWNLOAD_SHORT = DESKTOP_DOWNLOAD_URL.removePrefix("https://")

fun openDownloadPage(context: Context) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(DESKTOP_DOWNLOAD_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        shareDownloadLink(context)
    }
}

/** Sends the link elsewhere (email, chat, Quick Share…) so it can be opened on the computer. */
fun shareDownloadLink(context: Context) {
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_TEXT, DESKTOP_DOWNLOAD_URL)
    context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** Shown the first time the app opens: PhoneInput needs its computer app too. */
@Composable
fun WelcomeScreen(onDone: () -> Unit, onGuide: () -> Unit) {
    val context = LocalContext.current
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(180.dp).rise(0), contentAlignment = Alignment.Center) {
                    PulseRings(PmColors.Accent, Modifier.size(150.dp), rings = 3, periodMs = 2800, maxScale = 1.55f)
                    Box(Modifier.size(90.dp).clip(CircleShape).background(PmColors.Surface).border(1.dp, PmColors.BorderStrong, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(PmIcons.Phone, contentDescription = null, tint = PmColors.Accent, modifier = Modifier.size(40.dp))
                    }
                }
                Text("PHONEINPUT", color = PmColors.Accent, fontSize = 12.sp, fontFamily = PmMono, letterSpacing = 1.7.sp, modifier = Modifier.rise(1))
                Text(
                    stringResource(Res.string.settings_welcome_title), color = PmColors.Text, fontSize = 34.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold,
                    fontFamily = PmDisplay, letterSpacing = (-0.6).sp, textAlign = TextAlign.Center, modifier = Modifier.rise(2).semantics { heading() },
                )
                Text(
                    stringResource(Res.string.settings_welcome_body),
                    color = PmColors.TextMuted, fontSize = 16.sp, lineHeight = 24.sp, textAlign = TextAlign.Center, modifier = Modifier.rise(3),
                )
            }
            Column(Modifier.rise(4), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Capability(PmIcons.Mic, stringResource(Res.string.common_cap_mic), false, Modifier.weight(1f))
                    Capability(PmIcons.Speaker, stringResource(Res.string.common_speaker), false, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Capability(PmIcons.Mouse, stringResource(Res.string.common_mouse), true, Modifier.weight(1f))
                    Capability(PmIcons.Keyboard, stringResource(Res.string.common_keyboard), true, Modifier.weight(1f))
                }
            }
            Text(stringResource(Res.string.settings_setup_steps), color = PmColors.Text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, fontFamily = PmDisplay, modifier = Modifier.padding(top = 12.dp).rise(5))
            Step(1, PmIcons.Monitor, stringResource(Res.string.settings_step_install_title), stringResource(Res.string.settings_step_install_body)) {
                Text(DESKTOP_DOWNLOAD_SHORT, color = PmColors.Accent, fontSize = 13.sp, fontFamily = PmMono)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                    OutlineButton(stringResource(Res.string.settings_send_link), onClick = { shareDownloadLink(context) }, height = 40.dp, horizontalPadding = 14.dp)
                    OutlineButton(stringResource(Res.string.settings_open_page), onClick = { openDownloadPage(context) }, height = 40.dp, horizontalPadding = 14.dp)
                }
            }
            Step(2, PmIcons.Wifi, stringResource(Res.string.common_step_connect_title), stringResource(Res.string.settings_step_connect_body))
            Step(3, PmIcons.Mouse, stringResource(Res.string.settings_step_allow_title), stringResource(Res.string.settings_step_allow_body))

            AccentButton(stringResource(Res.string.settings_continue_installed), onClick = onDone, icon = PmIcons.ArrowRight, modifier = Modifier.fillMaxWidth(), height = 56.dp)
            OutlineButton(stringResource(Res.string.settings_read_guide), onClick = onGuide, modifier = Modifier.fillMaxWidth(), height = 48.dp)
        }
    }
}

@Composable
private fun Step(n: Int, icon: ImageVector, title: String, body: String, extra: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().rise(5 + n).clip(RoundedCornerShape(20.dp)).background(PmColors.Surface).border(1.dp, PmColors.Border, RoundedCornerShape(20.dp)).padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(28.dp).clip(CircleShape).border(1.dp, PmColors.AccentLine, CircleShape), contentAlignment = Alignment.Center) {
            Text("$n", color = PmColors.Accent, fontSize = 13.sp, fontFamily = PmMono)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(icon, contentDescription = null, tint = PmColors.TextMuted, modifier = Modifier.size(18.dp))
                Text(title, color = PmColors.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
            Text(body, color = PmColors.TextMuted, fontSize = 14.sp)
            extra()
        }
    }
}

@Composable
private fun Capability(icon: ImageVector, label: String, control: Boolean, modifier: Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(18.dp)).background(PmColors.Surface).border(1.dp, PmColors.Border, RoundedCornerShape(18.dp)).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        app.phoneinput.ui.components.IconTile(icon, size = 34.dp, tint = if (control) PmColors.Iris else PmColors.Accent, background = if (control) PmColors.IrisBg else PmColors.AccentBg)
        Text(label, color = PmColors.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

private class GuideSection(val icon: ImageVector, val title: String, val items: List<String>)

@Composable
private fun guideSections(downloadShort: String) = listOf(
    GuideSection(
        PmIcons.Monitor, stringResource(Res.string.settings_guide_started),
        listOf(
            stringResource(Res.string.settings_guide_started_1, downloadShort),
            stringResource(Res.string.settings_guide_started_2),
            stringResource(Res.string.settings_guide_started_3),
        ),
    ),
    GuideSection(
        PmIcons.Wifi, stringResource(Res.string.settings_guide_connecting),
        listOf(
            stringResource(Res.string.settings_guide_connecting_1),
            stringResource(Res.string.settings_guide_connecting_2),
            stringResource(Res.string.settings_guide_connecting_3),
            stringResource(Res.string.settings_guide_connecting_4),
            stringResource(Res.string.settings_guide_connecting_5),
        ),
    ),
    GuideSection(
        PmIcons.Mic, stringResource(Res.string.common_microphone),
        listOf(
            stringResource(Res.string.settings_guide_mic_1),
            stringResource(Res.string.settings_guide_mic_2),
            stringResource(Res.string.settings_guide_mic_3),
        ),
    ),
    GuideSection(
        PmIcons.Speaker, stringResource(Res.string.common_speaker),
        listOf(
            stringResource(Res.string.settings_guide_speaker_1),
            stringResource(Res.string.settings_guide_speaker_2),
        ),
    ),
    GuideSection(
        PmIcons.Mouse, stringResource(Res.string.common_mouse),
        listOf(
            stringResource(Res.string.settings_guide_mouse_1),
            stringResource(Res.string.settings_guide_mouse_2),
            stringResource(Res.string.settings_guide_mouse_3),
            stringResource(Res.string.settings_guide_mouse_4),
            stringResource(Res.string.settings_guide_mouse_5),
            stringResource(Res.string.settings_guide_mouse_6),
            stringResource(Res.string.settings_guide_mouse_7),
        ),
    ),
    GuideSection(
        PmIcons.Keyboard, stringResource(Res.string.common_keyboard),
        listOf(
            stringResource(Res.string.settings_guide_keyboard_1),
            stringResource(Res.string.settings_guide_keyboard_2),
            stringResource(Res.string.settings_guide_keyboard_3),
            stringResource(Res.string.settings_guide_keyboard_4),
        ),
    ),
    GuideSection(
        PmIcons.Gamepad, stringResource(Res.string.settings_guide_pad),
        listOf(
            stringResource(Res.string.pad_experimental_note),
            stringResource(Res.string.settings_guide_pad_1),
            stringResource(Res.string.settings_guide_pad_2),
            stringResource(Res.string.settings_guide_pad_3),
            stringResource(Res.string.settings_guide_pad_4),
            stringResource(Res.string.settings_guide_pad_5),
        ),
    ),
    GuideSection(
        PmIcons.Check, stringResource(Res.string.settings_guide_allowing),
        listOf(
            stringResource(Res.string.settings_guide_allowing_1),
            stringResource(Res.string.settings_guide_allowing_2),
            stringResource(Res.string.settings_guide_allowing_3),
        ),
    ),
    GuideSection(
        PmIcons.Alert, stringResource(Res.string.settings_guide_good_to_know),
        listOf(
            stringResource(Res.string.settings_guide_good_to_know_1),
            stringResource(Res.string.settings_guide_good_to_know_2),
            stringResource(Res.string.settings_guide_good_to_know_3),
            stringResource(Res.string.settings_guide_good_to_know_4),
        ),
    ),
)

@Composable
fun GuideScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val guide = guideSections(DESKTOP_DOWNLOAD_SHORT)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 720.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BarIconButton(PmIcons.Back, stringResource(Res.string.common_back), onBack)
                Text(stringResource(Res.string.settings_user_guide), color = PmColors.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp).semantics { heading() })
            }
            guide.forEach { section ->
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(PmColors.Surface).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(section.icon, contentDescription = null, tint = PmColors.Accent, modifier = Modifier.size(20.dp))
                        Text(section.title, color = PmColors.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
                    }
                    section.items.forEach { line ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("•", color = PmColors.Accent, fontSize = 14.sp)
                            Text(line, color = PmColors.TextMuted, fontSize = 14.sp)
                        }
                    }
                }
            }
            OutlineButton(stringResource(Res.string.settings_get_computer_app), onClick = { shareDownloadLink(context) }, icon = PmIcons.Monitor, modifier = Modifier.fillMaxWidth())
        }
    }
}
