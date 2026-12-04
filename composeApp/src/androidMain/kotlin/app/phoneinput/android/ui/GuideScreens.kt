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
        .putExtra(Intent.EXTRA_SUBJECT, "PhoneInput for your computer")
        .putExtra(Intent.EXTRA_TEXT, "Install PhoneInput on your computer (Windows or Linux): $DESKTOP_DOWNLOAD_URL")
    context.startActivity(Intent.createChooser(send, "Send the link to your computer").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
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
                    "Your phone.\nEvery input.", color = PmColors.Text, fontSize = 34.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold,
                    fontFamily = PmDisplay, letterSpacing = (-0.6).sp, textAlign = TextAlign.Center, modifier = Modifier.rise(2).semantics { heading() },
                )
                Text(
                    "Use it as your computer's microphone, speaker, mouse and keyboard — over Wi-Fi, USB or Bluetooth.",
                    color = PmColors.TextMuted, fontSize = 16.sp, lineHeight = 24.sp, textAlign = TextAlign.Center, modifier = Modifier.rise(3),
                )
            }
            Column(Modifier.rise(4), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Capability(PmIcons.Mic, "Mic", false, Modifier.weight(1f))
                    Capability(PmIcons.Speaker, "Speaker", false, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Capability(PmIcons.Mouse, "Mouse", true, Modifier.weight(1f))
                    Capability(PmIcons.Keyboard, "Keyboard", true, Modifier.weight(1f))
                }
            }
            Text("Set up in three steps", color = PmColors.Text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, fontFamily = PmDisplay, modifier = Modifier.padding(top = 12.dp).rise(5))
            Step(1, PmIcons.Monitor, "Install PhoneInput on your computer", "It's free, for Windows 10/11 and Linux. The phone app needs it to work.") {
                Text(DESKTOP_DOWNLOAD_SHORT, color = PmColors.Accent, fontSize = 13.sp, fontFamily = PmMono)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                    OutlineButton("Send link", onClick = { shareDownloadLink(context) }, height = 40.dp, horizontalPadding = 14.dp)
                    OutlineButton("Open page", onClick = { openDownloadPage(context) }, height = 40.dp, horizontalPadding = 14.dp)
                }
            }
            Step(2, PmIcons.Wifi, "Connect", "Open PhoneInput on both. Pick the computer from the list (same Wi-Fi), scan its QR code, or use USB or Bluetooth.")
            Step(3, PmIcons.Mouse, "Allow on the computer", "For mouse and keyboard, click Allow on the computer the first time. On Linux, click Enable once and enter your password.")

            AccentButton("I've installed it, continue", onClick = onDone, icon = PmIcons.ArrowRight, modifier = Modifier.fillMaxWidth(), height = 56.dp)
            OutlineButton("Read the user guide", onClick = onGuide, modifier = Modifier.fillMaxWidth(), height = 48.dp)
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

private val GUIDE = listOf(
    GuideSection(
        PmIcons.Monitor, "Getting started",
        listOf(
            "Install PhoneInput on your computer from $DESKTOP_DOWNLOAD_SHORT (Windows 10/11, or Linux .deb/.rpm).",
            "Open it on the computer and on this phone.",
            "Windows: PhoneInput offers to install the free VB-CABLE driver it needs for the microphone. Say yes.",
        ),
    ),
    GuideSection(
        PmIcons.Wifi, "Connecting",
        listOf(
            "Wi-Fi: phone and computer on the same network; the computer shows up in the list. Tap it.",
            "Not listed? Tap Scan the QR code and scan the code shown on the computer, or Type an address.",
            "USB: turn on USB debugging on the phone, plug it in, then USB › Connect over USB.",
            "Bluetooth: pair the phone with the computer in system settings first, then pick it under Bluetooth.",
            "Still nothing? Allow UDP ports 5823 and 5824 in the computer's firewall.",
        ),
    ),
    GuideSection(
        PmIcons.Mic, "Microphone",
        listOf(
            "Turn the mic on or off on Overview; the big button on Mic mutes it.",
            "In Zoom, Discord, OBS… choose \"CABLE Output (VB-Audio Virtual Cable)\" on Windows or \"PhoneInput Microphone\" on Linux.",
            "Switch between the phone's microphones and noise suppression in Settings.",
        ),
    ),
    GuideSection(
        PmIcons.Speaker, "Speaker",
        listOf(
            "Turn on Speaker to hear the computer's sound on the phone.",
            "Using the mic at the same time? Use headphones or turn on Echo cancellation in Settings.",
        ),
    ),
    GuideSection(
        PmIcons.Mouse, "Mouse",
        listOf(
            "Touchpad: move one finger to move the pointer; tap to click.",
            "Two fingers: scroll. Two-finger tap: right click. Three-finger tap: middle click.",
            "Double-tap and keep moving to drag, or turn on Drag lock.",
            "Three-finger swipe: sideways switches apps, up shows all windows, down shows the desktop.",
            "Air mouse: hold the circle and turn the phone to point.",
            "Presenter: Next / Previous slides, Start show (F5), Black screen, hold for the PowerPoint laser, and media keys.",
            "Pointer and scroll speed are in Settings › Mouse.",
        ),
    ),
    GuideSection(
        PmIcons.Keyboard, "Keyboard",
        listOf(
            "Type with the phone's keyboard. Live sends each key as you type; On Enter sends the whole line when you press Enter.",
            "The key bar has Esc, Tab, arrows, Home/End, Page Up/Down, Delete and F1–F12 (Fn).",
            "Ctrl, Alt, Win and Shift stay pressed for the next key: tap Ctrl, then type c for Ctrl+C.",
            "Copy, Paste, Undo, Switch app, Lock and volume are one tap away under Shortcuts.",
        ),
    ),
    GuideSection(
        PmIcons.Check, "Allowing control",
        listOf(
            "The first time you use mouse or keyboard, the computer asks whether this phone may control it. Click Allow.",
            "The computer remembers your choice. You can stop it at any time from the computer's PhoneInput window.",
            "Linux: click Enable once and enter your password, so PhoneInput can create its virtual mouse and keyboard.",
        ),
    ),
    GuideSection(
        PmIcons.Alert, "Good to know",
        listOf(
            "\"Update PhoneInput on the computer\": the computer app is older than this one. Install the latest version.",
            "Windows doesn't let apps control windows opened as administrator, or the sign-in screen.",
            "Linux types text with a US keyboard layout; characters without a key are skipped.",
            "Keep the phone on Wi-Fi 5 GHz or use USB for the smoothest pointer.",
        ),
    ),
)

@Composable
fun GuideScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 720.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BarIconButton(PmIcons.Back, "Back", onBack)
                Text("User guide", color = PmColors.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp).semantics { heading() })
            }
            GUIDE.forEach { section ->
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
            OutlineButton("Get the computer app", onClick = { shareDownloadLink(context) }, icon = PmIcons.Monitor, modifier = Modifier.fillMaxWidth())
        }
    }
}
