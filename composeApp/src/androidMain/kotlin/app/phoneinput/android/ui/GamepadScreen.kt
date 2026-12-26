package app.phoneinput.android.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import app.phoneinput.android.AppSettings
import app.phoneinput.android.PadStore
import app.phoneinput.android.rememberQrScanner
import app.phoneinput.android.stream.GamepadChannel
import app.phoneinput.android.stream.StreamUiState
import app.phoneinput.gamepad.PadGames
import app.phoneinput.gamepad.PadMotion
import app.phoneinput.gamepad.PadPreset
import app.phoneinput.gamepad.PadProfile
import app.phoneinput.gamepad.PadProfileJson
import app.phoneinput.gamepad.PadShare
import app.phoneinput.gamepad.PadStage
import app.phoneinput.generated.resources.*
import app.phoneinput.protocol.InputAccess
import app.phoneinput.protocol.PadStatus
import app.phoneinput.ui.components.AccentButton
import app.phoneinput.ui.components.IconTile
import app.phoneinput.ui.components.NavRow
import app.phoneinput.ui.components.OutlineButton
import app.phoneinput.ui.components.PadSafetyContent
import app.phoneinput.ui.components.RoundIconButton
import app.phoneinput.ui.components.SectionLabel
import app.phoneinput.ui.components.SwitchRow
import app.phoneinput.ui.icons.PmIcons
import app.phoneinput.ui.theme.PmColors
import app.phoneinput.ui.theme.PmDisplay
import app.phoneinput.ui.theme.PmMono
import app.phoneinput.ui.theme.PmRadius
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import org.jetbrains.compose.resources.stringResource
import kotlin.math.ceil

/** The preset's name in the current language, for layouts the user hasn't named. */
@Composable
fun PadPreset.title(): String = stringResource(
    when (this) {
        PadPreset.Xbox -> Res.string.pad_preset_standard
        PadPreset.PlayStation -> Res.string.pad_preset_playstation
        PadPreset.Switch -> Res.string.pad_preset_switch
        PadPreset.Action -> Res.string.pad_preset_action
        PadPreset.Sports -> Res.string.pad_preset_sports
        PadPreset.Fighting -> Res.string.pad_preset_fighting
        PadPreset.Racing -> Res.string.pad_preset_racing
        PadPreset.TiltRacing -> Res.string.pad_preset_tilt
        PadPreset.Flight -> Res.string.pad_preset_flight
        PadPreset.Drone -> Res.string.pad_preset_drone
        PadPreset.Classic -> Res.string.pad_preset_classic
        PadPreset.Shooter -> Res.string.pad_preset_shooter
        PadPreset.Retro -> Res.string.pad_preset_retro
        PadPreset.Empty -> Res.string.pad_preset_empty
    },
)

@Composable
fun PadProfile.title(): String =
    if (name.startsWith(PadStore.PRESET_NAME)) PadPreset.of(name.removePrefix(PadStore.PRESET_NAME)).title() else name

private enum class PadMode { Play, Menu, Edit }

/** The phone as a game controller: full screen, sideways, with a menu behind the small bar on top. */
@Composable
fun GamepadScreen(stream: StreamUiState, settings: AppSettings, onClose: () -> Unit) {
    Immersive()
    // Before anything is plugged in on the computer: a game that's running there could see it.
    val read by settings.padSafetyRead.state.collectAsState()
    if (read) {
        Controller(stream, settings, onClose)
    } else {
        PadSafetyPage(onAccept = { settings.padSafetyRead.set(true) }, onBack = onClose)
    }
}

/** What to know before playing online. [onAccept] is null when it's only being read again. */
@Composable
private fun PadSafetyPage(onAccept: (() -> Unit)?, onBack: () -> Unit) {
    val context = LocalContext.current
    BackHandler(onBack = onBack)
    Column(
        Modifier.fillMaxSize().background(PmColors.Bg).clickable(interactionSource = null, indication = null) {}.padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(Res.string.pad_safety_title), color = PmColors.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = PmDisplay, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            OutlineButton(stringResource(if (onAccept != null) Res.string.pad_leave else Res.string.pad_done), onClick = onBack, height = 44.dp)
            if (onAccept != null) AccentButton(stringResource(Res.string.pad_safety_accept), onClick = onAccept, height = 44.dp, container = PmColors.Iris, content = PmColors.OnIris)
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PadSafetyContent()
            DialogButton(stringResource(Res.string.pad_safety_more)) {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PadGames.INFO_URL))) }
            }
        }
    }
}

@Composable
private fun Controller(stream: StreamUiState, settings: AppSettings, onClose: () -> Unit) {
    val context = LocalContext.current
    val store = remember { PadStore.get(context) }
    val profiles by store.state.collectAsState()
    val profile = profiles.selected
    val keyboardMode by settings.padKeyboardMode.state.collectAsState()
    val rumble by settings.padRumble.state.collectAsState()
    val feel by settings.padButtonFeel.state.collectAsState()
    val pad by GamepadChannel.ui.collectAsState()
    var mode by rememberSaveable { mutableStateOf(PadMode.Play) }

    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    // The controller stays plugged in while the menu or the editor is open, so the game doesn't lose it.
    DisposableEffect(Unit) {
        GamepadChannel.open(profile, keyboardMode)
        onDispose { GamepadChannel.close() }
    }
    LaunchedEffect(profile, keyboardMode, mode) {
        GamepadChannel.input {
            if (mode != PadMode.Play) releaseAll()
            this.profile = profile
            this.keyboardMode = keyboardMode
        }
    }
    DisposableEffect(rumble) {
        GamepadChannel.onRumble = if (rumble) Buzzer::rumble else { _, _ -> }
        onDispose {
            GamepadChannel.onRumble = { _, _ -> }
            Buzzer.rumble(0, 0)
        }
    }
    if (mode == PadMode.Play) PadMotionSensor(profile.motion)

    // Back never leaves in the middle of a game: it opens the menu first.
    BackHandler { mode = if (mode == PadMode.Menu) PadMode.Play else PadMode.Menu }

    ControlGate(stream, Modifier.fillMaxSize().background(PmColors.Bg), onClose = onClose) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val density = LocalDensity.current.density
            val stage = remember(constraints, density) { PadStage.of(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat(), density) }
            if (mode == PadMode.Edit) {
                GamepadEditor(
                    profile = profile,
                    screen = stage,
                    onDone = {
                        store.save(it)
                        mode = PadMode.Play
                    },
                    onCancel = { mode = PadMode.Menu },
                )
            } else {
                PadSurface(profile, stage, stringResource(Res.string.pad_title), feel, Modifier.fillMaxSize())
                StatusBar(pad, keyboardMode, onOpen = { mode = PadMode.Menu }, modifier = Modifier.align(Alignment.TopCenter))
                if (mode == PadMode.Play && !keyboardMode && stream.inputAccess == InputAccess.Allowed) {
                    Problem(pad, onKeyboard = { settings.padKeyboardMode.set(true) }, modifier = Modifier.align(Alignment.Center))
                }
                if (mode == PadMode.Menu) {
                    PadMenu(profiles, store, settings, onPlay = { mode = PadMode.Play }, onEdit = { mode = PadMode.Edit }, onLeave = onClose)
                }
            }
        }
    }
}

/** Player, delay and the way into the menu. Small, so it never covers a control. */
@Composable
private fun StatusBar(pad: GamepadChannel.Ui, keyboardMode: Boolean, onOpen: () -> Unit, modifier: Modifier) {
    val menu = stringResource(Res.string.pad_menu)
    val ready = pad.status == PadStatus.Ready
    val color = when {
        keyboardMode || ready -> PmColors.Accent
        pad.status == null || pad.status == PadStatus.Starting || pad.status == PadStatus.NotAllowed -> PmColors.Warn
        else -> PmColors.Danger
    }
    Box(modifier.clickable(role = Role.Button, onClick = onOpen).semantics { contentDescription = menu }.padding(start = 14.dp, end = 14.dp, top = 5.dp, bottom = 9.dp)) {
        Row(
            Modifier.clip(CircleShape).background(PmColors.Dock).border(1.dp, PmColors.DockLine, CircleShape).padding(horizontal = 12.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(color))
            Text(
                when {
                    keyboardMode -> stringResource(Res.string.pad_keyboard_short)
                    ready -> stringResource(Res.string.pad_player, pad.player)
                    else -> stringResource(Res.string.pad_title)
                },
                color = PmColors.TextBody, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            )
            val delay = pad.delayMs
            if (ready && !keyboardMode && delay != null) {
                Text(stringResource(Res.string.common_ms, ceil(delay).toInt()), color = PmColors.TextMuted, fontSize = 12.sp, fontFamily = PmMono, maxLines = 1)
            }
            Box(Modifier.width(14.dp).height(2.dp).clip(CircleShape).background(PmColors.TextFaint))
        }
    }
}

/** Why there's no controller on the computer, and what to do. Nothing while it's fine. */
@Composable
private fun Problem(pad: GamepadChannel.Ui, onKeyboard: () -> Unit, modifier: Modifier) {
    val (title, body) = when (pad.status) {
        PadStatus.DriverMissing -> stringResource(Res.string.pad_driver_title) to stringResource(Res.string.pad_driver_body)
        PadStatus.Unsupported -> stringResource(Res.string.pad_unsupported_title) to stringResource(Res.string.pad_unsupported_body)
        PadStatus.Full -> stringResource(Res.string.pad_full_title) to stringResource(Res.string.pad_full_body)
        PadStatus.Failed -> stringResource(Res.string.pad_failed_title) to pad.message
        PadStatus.Ready, PadStatus.Starting, PadStatus.NotAllowed, null -> return
    }
    Column(
        modifier
            .padding(16.dp)
            .widthIn(max = 420.dp)
            .clip(RoundedCornerShape(PmRadius.Hero))
            .background(PmColors.Surface)
            .border(1.dp, PmColors.IrisLine, RoundedCornerShape(PmRadius.Hero))
            .verticalScroll(rememberScrollState())
            .padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        IconTile(PmIcons.Gamepad, size = 48.dp, tint = PmColors.Iris, background = PmColors.IrisBg)
        Text(title, color = PmColors.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = PmDisplay, textAlign = TextAlign.Center)
        if (body.isNotBlank()) Text(body, color = PmColors.TextMuted, fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center)
        AccentButton(stringResource(Res.string.pad_use_keyboard), onClick = onKeyboard, height = 48.dp, container = PmColors.Iris, content = PmColors.OnIris)
    }
}

// --- Menu ----------------------------------------------------------------------------------------

@Composable
private fun PadMenu(state: PadStore.State, store: PadStore, settings: AppSettings, onPlay: () -> Unit, onEdit: () -> Unit, onLeave: () -> Unit) {
    val context = LocalContext.current
    val profile = state.selected
    var share by remember { mutableStateOf<PadProfile?>(null) }
    var newLayout by remember { mutableStateOf(false) }
    var safety by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<Pair<PadProfile?, Int>?>(null) }
    val scan = rememberQrScanner(
        onResult = { raw ->
            val added = store.importLink(raw)
            if (added != null) store.select(added.id)
            message = added to (message?.second ?: 0) + 1
        },
        onError = { Toast.makeText(context, it, Toast.LENGTH_LONG).show() },
    )
    message?.let { (added, count) ->
        val text = if (added != null) stringResource(Res.string.pad_imported, added.title()) else stringResource(Res.string.pad_import_failed)
        LaunchedEffect(count) { Toast.makeText(context, text, Toast.LENGTH_LONG).show() }
    }

    Column(Modifier.fillMaxSize().background(PmColors.Bg).clickable(interactionSource = null, indication = null) {}.padding(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(Res.string.pad_title), color = PmColors.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = PmDisplay, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            OutlineButton(stringResource(Res.string.pad_leave), onClick = onLeave, height = 44.dp, icon = PmIcons.Close)
            AccentButton(stringResource(Res.string.pad_play), onClick = onPlay, height = 44.dp, icon = PmIcons.Play, container = PmColors.Iris, content = PmColors.OnIris)
        }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Column(Modifier.weight(1.15f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel(stringResource(Res.string.pad_layouts))
                state.profiles.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { p -> LayoutCard(p, p.id == profile.id, onClick = { store.select(p.id) }, modifier = Modifier.weight(1f)) }
                        if (row.size == 1) Box(Modifier.weight(1f))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlineButton(stringResource(Res.string.pad_new), onClick = { newLayout = true }, height = 44.dp, icon = PmIcons.Plus, modifier = Modifier.weight(1f))
                    OutlineButton(stringResource(Res.string.pad_scan), onClick = scan, height = 44.dp, icon = PmIcons.Qr, modifier = Modifier.weight(1f))
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                LayoutActions(profile, store, onEdit, onShare = { share = profile })
                MotionSettings(profile, onChange = store::save)
                Column(Modifier.clip(RoundedCornerShape(PmRadius.Tile)).background(PmColors.Surface).border(1.dp, PmColors.Border, RoundedCornerShape(PmRadius.Tile))) {
                    val keyboard by settings.padKeyboardMode.state.collectAsState()
                    val rumble by settings.padRumble.state.collectAsState()
                    val feel by settings.padButtonFeel.state.collectAsState()
                    SwitchRow(stringResource(Res.string.pad_keyboard_mode), keyboard, settings.padKeyboardMode::set, subtitle = stringResource(Res.string.pad_keyboard_mode_hint))
                    SwitchRow(stringResource(Res.string.pad_vibration), rumble, settings.padRumble::set, minHeight = 56.dp)
                    SwitchRow(stringResource(Res.string.pad_button_feel), feel, settings.padButtonFeel::set, minHeight = 56.dp)
                    NavRow(stringResource(Res.string.pad_safety_row), onClick = { safety = true }, subtitle = stringResource(Res.string.pad_safety_row_hint))
                }
            }
        }
    }

    if (safety) PadSafetyPage(onAccept = null, onBack = { safety = false })
    share?.let { ShareDialog(it, onClose = { share = null }) }
    if (newLayout) {
        AlertDialog(
            onDismissRequest = { newLayout = false },
            containerColor = PmColors.Surface,
            title = { Text(stringResource(Res.string.pad_new), fontFamily = PmDisplay) },
            text = {
                ScrollingChips {
                    PadPreset.entries.forEach { preset ->
                        PadChip(preset.title(), selected = false) {
                            store.add(preset)
                            newLayout = false
                            if (preset == PadPreset.Empty) onEdit()
                        }
                    }
                }
            },
            confirmButton = { DialogButton(stringResource(Res.string.pad_cancel)) { newLayout = false } },
        )
    }
}

/** Many chips on a sideways phone don't fit in a dialog without scrolling. */
@Composable
private fun ScrollingChips(content: @Composable () -> Unit) {
    Column(Modifier.verticalScroll(rememberScrollState())) { ChipFlow(content) }
}

/** A layout with a small picture of itself. */
@Composable
private fun LayoutCard(p: PadProfile, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val text = rememberTextMeasurer()
    val font = PmDisplay
    val shape = RoundedCornerShape(PmRadius.Control)
    Column(
        modifier
            .clip(shape)
            .background(if (selected) PmColors.IrisBg else PmColors.Surface)
            .border(1.dp, if (selected) PmColors.Iris else PmColors.Border, shape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Canvas(Modifier.fillMaxWidth().height(72.dp)) {
            // Always the shape the layouts are drawn for, centered.
            val w = minOf(size.width, size.height / 0.45f)
            val stage = PadStage.of(w, w * 0.45f, density)
            drawContext.transform.translate((size.width - w) / 2, (size.height - w * 0.45f) / 2)
            drawPad(p, stage, p.accent.palette(), text, font) { PadLook() }
        }
        Text(p.title(), color = if (selected) PmColors.IrisSoft else PmColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun LayoutActions(profile: PadProfile, store: PadStore, onEdit: () -> Unit, onShare: () -> Unit) {
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val title = profile.title()
    val copyName = stringResource(Res.string.pad_copy_name, title)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionLabel(title)
        AccentButton(stringResource(Res.string.pad_edit), onClick = onEdit, icon = PmIcons.Move, height = 48.dp, container = PmColors.IrisBg, content = PmColors.IrisSoft, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RoundIconButton(PmIcons.Share, stringResource(Res.string.pad_share), onShare, 48.dp, PmColors.Surface2, PmColors.TextBody)
            RoundIconButton(PmIcons.Pencil, stringResource(Res.string.pad_rename), { renaming = true }, 48.dp, PmColors.Surface2, PmColors.TextBody)
            RoundIconButton(PmIcons.Copy, stringResource(Res.string.pad_duplicate), { store.duplicate(profile, copyName) }, 48.dp, PmColors.Surface2, PmColors.TextBody)
            RoundIconButton(PmIcons.Trash, stringResource(Res.string.pad_delete), { deleting = true }, 48.dp, PmColors.Surface2, PmColors.Danger)
        }
    }
    if (renaming) TextDialog(stringResource(Res.string.pad_name), title, PadProfileJson.MAX_NAME, onDismiss = { renaming = false }) { store.save(profile.copy(name = it)) }
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            containerColor = PmColors.Surface,
            title = { Text(stringResource(Res.string.pad_delete_confirm, title), fontFamily = PmDisplay) },
            confirmButton = {
                DialogButton(stringResource(Res.string.pad_delete), PmColors.Danger) {
                    deleting = false
                    store.delete(profile.id)
                }
            },
            dismissButton = { DialogButton(stringResource(Res.string.pad_cancel), PmColors.TextMuted) { deleting = false } },
        )
    }
}

@Composable
private fun MotionSettings(profile: PadProfile, onChange: (PadProfile) -> Unit) {
    val context = LocalContext.current
    val support = remember { PadMotionSupport(context) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel(stringResource(Res.string.pad_motion))
        ChipFlow {
            listOf(
                PadMotion.Off to Res.string.pad_motion_off,
                PadMotion.Aim to Res.string.pad_motion_aim,
                PadMotion.AimWhileHeld to Res.string.pad_motion_aim_held,
                PadMotion.Steer to Res.string.pad_motion_steer,
            ).filter { support.supports(it.first) }.forEach { (m, label) ->
                PadChip(stringResource(label), selected = profile.motion == m) { onChange(profile.copy(motion = m)) }
            }
        }
        if (!support.supports(PadMotion.Aim)) Text(stringResource(Res.string.pad_motion_none), color = PmColors.TextFaint, fontSize = 12.sp)
        if (profile.motion != PadMotion.Off) {
            PadSlider(stringResource(Res.string.pad_sensitivity), profile.motionSensitivity, 0.2f..3f) { onChange(profile.copy(motionSensitivity = it)) }
        }
    }
}

@Composable
private fun ShareDialog(profile: PadProfile, onClose: () -> Unit) {
    val context = LocalContext.current
    val title = profile.title()
    val link = remember(profile, title) { PadShare.link(profile.copy(name = title)) }
    AlertDialog(
        onDismissRequest = onClose,
        modifier = Modifier.widthIn(max = 500.dp),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        containerColor = PmColors.Surface,
        title = { Text(title, fontFamily = PmDisplay, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                if (link.length <= PadShare.MAX_QR_CHARS) {
                    PadQrCode(link, Modifier.size(210.dp))
                    Text(stringResource(Res.string.pad_share_title), color = PmColors.TextMuted, fontSize = 13.sp, lineHeight = 19.sp)
                } else {
                    Text(stringResource(Res.string.pad_share_too_big), color = PmColors.TextMuted, fontSize = 14.sp)
                }
            }
        },
        confirmButton = { DialogButton(stringResource(Res.string.pad_share_link)) { context.shareText(link) } },
        dismissButton = { DialogButton(stringResource(Res.string.pad_done), PmColors.TextMuted, onClose) },
    )
}

private fun Context.shareText(text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    runCatching { startActivity(Intent.createChooser(send, null)) }
}

@Composable
private fun PadQrCode(content: String, modifier: Modifier) {
    val matrix = remember(content) {
        QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 0, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.L))
    }
    Canvas(modifier.clip(RoundedCornerShape(12.dp)).background(Color.White).padding(12.dp)) {
        val n = matrix.width
        val cell = size.width / n
        for (y in 0 until n) for (x in 0 until n) {
            if (matrix[x, y]) drawRect(Color.Black, Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
        }
    }
}

// --- Small pieces shared with the editor -----------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChipFlow(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

@Composable
internal fun PadChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(PmRadius.Key)
    Box(
        Modifier
            .heightIn(min = 40.dp)
            .widthIn(min = 44.dp)
            .clip(shape)
            .background(if (selected) PmColors.IrisBg else PmColors.Surface2)
            .border(1.dp, if (selected) PmColors.Iris else PmColors.BorderStrong, shape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = 12.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (selected) PmColors.IrisSoft else PmColors.TextBody, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** [onDone] runs when the finger lifts; [onChange] while it moves. */
@Composable
internal fun PadSlider(title: String, value: Float, range: ClosedFloatingPointRange<Float>, onDone: () -> Unit = {}, onChange: (Float) -> Unit) {
    Column {
        Row {
            Text(title, color = PmColors.TextMuted, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text(if (range.endInclusive > 5f) "%.0f".format(value) else "%.2f".format(value), color = PmColors.TextBody, fontSize = 12.sp, fontFamily = PmMono)
        }
        Slider(value.coerceIn(range), withEdgeFeel(value, range, onChange), valueRange = range, onValueChangeFinished = onDone, colors = pmSliderColors(), modifier = Modifier.height(36.dp).semantics { contentDescription = title })
    }
}

@Composable
internal fun DialogButton(text: String, color: Color = PmColors.Iris, onClick: () -> Unit) {
    TextButton(onClick = onClick) { Text(text, color = color, fontWeight = FontWeight.SemiBold) }
}

@Composable
internal fun TextDialog(title: String, initial: String, max: Int, allowEmpty: Boolean = false, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    val valid = allowEmpty || (text.isNotBlank() && !text.startsWith(PadStore.PRESET_NAME))
    fun save() {
        if (!valid) return
        onSave(text.trim())
        onDismiss()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PmColors.Surface,
        title = { Text(title, fontFamily = PmDisplay) },
        text = {
            OutlinedTextField(
                text, { text = it.take(max) }, singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { save() }),
            )
        },
        confirmButton = { DialogButton(stringResource(Res.string.pad_save), if (valid) PmColors.Iris else PmColors.TextFaint, ::save) },
        dismissButton = { DialogButton(stringResource(Res.string.pad_cancel), PmColors.TextMuted, onDismiss) },
    )
}
