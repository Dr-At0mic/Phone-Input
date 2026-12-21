package app.phoneinput.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.phoneinput.gamepad.PadAccent
import app.phoneinput.gamepad.PadControl
import app.phoneinput.gamepad.PadCurve
import app.phoneinput.gamepad.PadKind
import app.phoneinput.gamepad.PadPress
import app.phoneinput.gamepad.PadProfile
import app.phoneinput.gamepad.PadProfileJson
import app.phoneinput.gamepad.PadStage
import app.phoneinput.gamepad.PadTarget
import app.phoneinput.generated.resources.*
import app.phoneinput.protocol.MouseButton
import app.phoneinput.protocol.PadButton
import app.phoneinput.ui.components.AccentButton
import app.phoneinput.ui.components.RoundIconButton
import app.phoneinput.ui.components.SectionLabel
import app.phoneinput.ui.components.SwitchRow
import app.phoneinput.ui.icons.PmIcons
import app.phoneinput.ui.theme.PmColors
import app.phoneinput.ui.theme.PmDisplay
import app.phoneinput.ui.theme.PmRadius
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/** Move, resize, remap, add and remove controls. Nothing is stored until Done. [screen] is the real size it plays at. */
@Composable
fun GamepadEditor(profile: PadProfile, screen: PadStage, onDone: (PadProfile) -> Unit, onCancel: () -> Unit) {
    var draft by remember(profile.id) { mutableStateOf(profile) }
    val undo = remember(profile.id) { mutableStateListOf<PadProfile>() }
    var selectedId by remember(profile.id) { mutableStateOf<Int?>(null) }
    var adding by remember { mutableStateOf(false) }
    val selected = selectedId?.let(draft::control)

    /** Remembers the state before a change; [draft] itself may then change many times (drags, sliders). */
    fun checkpoint() {
        if (undo.lastOrNull() == draft) return
        undo += draft
        if (undo.size > 60) undo.removeAt(0)
    }
    fun change(next: PadProfile) {
        checkpoint()
        draft = next
    }
    BackHandler { if (selectedId != null) selectedId = null else onCancel() }

    Row(Modifier.fillMaxSize().background(PmColors.Bg).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RoundIconButton(PmIcons.Close, stringResource(Res.string.pad_cancel), onCancel, 44.dp, PmColors.Surface2, PmColors.TextBody)
                RoundIconButton(
                    PmIcons.Undo, stringResource(Res.string.pad_undo),
                    { if (undo.isNotEmpty()) draft = undo.removeAt(undo.lastIndex) },
                    44.dp, PmColors.Surface2, if (undo.isEmpty()) PmColors.TextFaint.copy(alpha = 0.5f) else PmColors.TextBody,
                )
                RoundIconButton(PmIcons.Mirror, stringResource(Res.string.pad_mirror), { change(draft.mirrored()) }, 44.dp, PmColors.Surface2, PmColors.TextBody)
                Text(stringResource(Res.string.pad_edit_hint), color = PmColors.TextMuted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 6.dp))
                AccentButton(stringResource(Res.string.pad_done), onClick = { onDone(draft) }, height = 44.dp, icon = PmIcons.Check, container = PmColors.Iris, content = PmColors.OnIris)
            }
            EditStage(draft, screen, selectedId, onSelect = { selectedId = it }, onStart = ::checkpoint, onMove = { draft = draft.with(it) }, Modifier.weight(1f).fillMaxWidth())
        }
        Column(
            Modifier
                .width(272.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(PmRadius.Tile))
                .background(PmColors.Surface)
                .border(1.dp, PmColors.Border, RoundedCornerShape(PmRadius.Tile))
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (selected == null) {
                AccentButton(stringResource(Res.string.pad_add), onClick = { adding = true }, icon = PmIcons.Plus, height = 48.dp, container = PmColors.IrisBg, content = PmColors.IrisSoft, modifier = Modifier.fillMaxWidth(), enabled = draft.controls.size < PadProfileJson.MAX_CONTROLS)
                SectionLabel(stringResource(Res.string.pad_color))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PadAccent.entries.forEach { accent -> ColorDot(accent, draft.accent == accent) { change(draft.copy(accent = accent)) } }
                }
                PadChip(stringResource(Res.string.pad_reset), selected = false) { change(draft.copy(controls = draft.preset.controls())) }
            } else {
                ControlPanel(
                    c = selected,
                    onCheckpoint = ::checkpoint,
                    onLive = { draft = draft.with(it) },
                    onChange = { change(draft.with(it)) },
                    onDuplicate = {
                        val copy = selected.copy(id = draft.nextId(), x = (selected.x + 0.06f).coerceAtMost(0.95f), y = (selected.y + 0.06f).coerceAtMost(0.9f))
                        change(draft.copy(controls = draft.controls + copy))
                        selectedId = copy.id
                    },
                    onDelete = {
                        change(draft.copy(controls = draft.controls.filter { it.id != selected.id }))
                        selectedId = null
                    },
                )
            }
        }
    }

    if (adding) {
        AlertDialog(
            onDismissRequest = { adding = false },
            containerColor = PmColors.Surface,
            title = { Text(stringResource(Res.string.pad_add), fontFamily = PmDisplay) },
            text = {
                ChipFlow {
                    PadKind.entries.forEach { kind ->
                        PadChip(kind.title(), selected = false) {
                            val c = newControl(draft.nextId(), kind)
                            change(draft.copy(controls = draft.controls + c))
                            selectedId = c.id
                            adding = false
                        }
                    }
                }
            },
            confirmButton = { DialogButton(stringResource(Res.string.pad_cancel)) { adding = false } },
        )
    }
}

private fun newControl(id: Int, kind: PadKind): PadControl {
    val a = PadTarget.Button(PadButton.A)
    return when (kind) {
        PadKind.Button -> PadControl(id, kind, "A", 0.5f, 0.5f, 9f, target = a)
        PadKind.Pill -> PadControl(id, kind, "A", 0.5f, 0.5f, 11f, 6f, a)
        PadKind.Trigger -> PadControl(id, kind, "RT", 0.5f, 0.5f, 13f, 9f, PadTarget.Trigger(left = false))
        PadKind.Stick -> PadControl(id, kind, "R", 0.5f, 0.5f, 17f, target = PadTarget.RightStick)
        PadKind.Dpad -> PadControl(id, kind, "", 0.5f, 0.5f, 17f, target = PadTarget.Dpad)
        PadKind.Look -> PadControl(id, kind, "", 0.5f, 0.55f, 30f, 24f, PadTarget.RightStick)
        PadKind.Wheel -> PadControl(id, kind, "", 0.5f, 0.55f, 28f, target = PadTarget.LeftStick, deadZone = 0f)
    }
}

/** The layout at the largest size that fits; dragging moves a control, tapping selects it. */
@Composable
private fun EditStage(profile: PadProfile, screen: PadStage, selectedId: Int?, onSelect: (Int?) -> Unit, onStart: () -> Unit, onMove: (PadControl) -> Unit, modifier: Modifier) {
    val text = rememberTextMeasurer(cacheSize = 64)
    val font = PmDisplay
    val current by rememberUpdatedState(profile)
    var guides by remember { mutableStateOf<Pair<Float?, Float?>>(null to null) }
    val label = stringResource(Res.string.pad_edit)
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val density = LocalDensity.current
        val k = minOf(constraints.maxWidth / screen.width, constraints.maxHeight / screen.height)
        val stage = remember(screen, k) { screen.scaled(k) }
        val shape = RoundedCornerShape(14.dp)
        Canvas(
            with(density) { Modifier.size(stage.width.toDp(), stage.height.toDp()) }
                .clip(shape)
                .background(PmColors.Surface.copy(alpha = 0.5f))
                .border(1.dp, PmColors.BorderStrong, shape)
                .semantics { contentDescription = label }
                .pointerInput(stage) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val start = stage.hit(current, down.position.x, down.position.y)
                        onSelect(start?.id)
                        if (start == null) return@awaitEachGesture
                        val grab = down.position - Offset(stage.centerX(start), stage.centerY(start))
                        var moving = false
                        while (true) {
                            val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!ch.pressed) break
                            if (!moving && (ch.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                                moving = true
                                onStart()
                            }
                            if (moving) {
                                val others = current.controls.filter { it.id != start.id }
                                val at = ch.position - grab
                                val (x, gx) = snap(at.x, others.map(stage::centerX), stage.unit)
                                val (y, gy) = snap(at.y, others.map(stage::centerY), stage.unit)
                                guides = gx to gy
                                onMove(stage.moved(start, x, y))
                            }
                            ch.consume()
                        }
                        guides = null to null
                    }
                },
        ) {
            drawPad(profile, stage, profile.accent.palette(), text, font) { PadLook() }
            val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
            guides.first?.let { drawLine(PmColors.Iris, Offset(it, 0f), Offset(it, size.height), 1.5f, pathEffect = dash) }
            guides.second?.let { drawLine(PmColors.Iris, Offset(0f, it), Offset(size.width, it), 1.5f, pathEffect = dash) }
            selectedId?.let(profile::control)?.let { c ->
                val pad = stage.unit * 0.8f
                val w = stage.widthOf(c) + pad * 2
                val h = stage.heightOf(c) + pad * 2
                drawRoundRect(PmColors.Iris, Offset(stage.centerX(c) - w / 2, stage.centerY(c) - h / 2), Size(w, h), CornerRadius(pad * 2), style = Stroke(2.dp.toPx()))
            }
        }
    }
}

/** Lines up with another control's center when close, else with a one-unit grid. Returns the place and the guide to show. */
private fun snap(at: Float, others: List<Float>, unit: Float): Pair<Float, Float?> {
    val near = others.minByOrNull { abs(it - at) }
    if (near != null && abs(near - at) < unit * 0.9f) return near to near
    return (at / unit).roundToInt() * unit to null
}

@Composable
private fun ColorDot(accent: PadAccent, selected: Boolean, onClick: () -> Unit) {
    val p = accent.palette()
    val name = "${stringResource(Res.string.pad_color)} ${accent.ordinal + 1}"
    Box(
        Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.RadioButton, onClick = onClick).semantics {
            contentDescription = name
            this.selected = selected
        }.border(2.dp, if (selected) p.main else PmColors.Border, CircleShape).padding(8.dp),
    ) {
        Box(Modifier.fillMaxSize().clip(CircleShape).background(p.main))
    }
}

/** Everything about one control. [onLive] follows a slider; [onChange] is one undoable step. */
@Composable
private fun ControlPanel(c: PadControl, onCheckpoint: () -> Unit, onLive: (PadControl) -> Unit, onChange: (PadControl) -> Unit, onDuplicate: () -> Unit, onDelete: () -> Unit) {
    var renaming by remember(c.id) { mutableStateOf(false) }
    var picking by remember(c.id) { mutableStateOf(false) }
    var addingStep by remember(c.id) { mutableStateOf(false) }
    // The first step of a slider drag stores the state from before it.
    var sliding by remember(c.id) { mutableStateOf(false) }
    fun live(next: PadControl) {
        if (!sliding) {
            sliding = true
            onCheckpoint()
        }
        onLive(next)
    }
    val done = { sliding = false }

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(c.kind.title(), color = PmColors.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold, fontFamily = PmDisplay, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        RoundIconButton(PmIcons.Copy, stringResource(Res.string.pad_duplicate), onDuplicate, 44.dp, PmColors.Surface2, PmColors.TextBody)
        RoundIconButton(PmIcons.Trash, stringResource(Res.string.pad_delete), onDelete, 44.dp, PmColors.Surface2, PmColors.Danger)
    }
    if (c.kind != PadKind.Dpad && c.kind != PadKind.Wheel) {
        ValueRow(stringResource(Res.string.pad_label), c.label.ifEmpty { "–" }) { renaming = true }
    }
    if (c.macro.isEmpty()) ValueRow(stringResource(Res.string.pad_sends), c.target.title()) { picking = true }
    PadSlider(stringResource(Res.string.pad_size), c.w, SIZES, done) { w ->
        live(c.copy(w = w, h = (c.h * w / c.w).coerceIn(PadProfileJson.MIN_SIZE, PadProfileJson.MAX_SIZE)))
    }
    PadSlider(stringResource(Res.string.pad_opacity), c.opacity, 0.15f..1f, done) { live(c.copy(opacity = it)) }

    if (c.kind.directional) {
        if (c.kind != PadKind.Dpad) PadSlider(stringResource(Res.string.pad_sensitivity), c.sensitivity, 0.2f..3f, done) { live(c.copy(sensitivity = it)) }
        if (c.kind == PadKind.Stick || c.kind == PadKind.Wheel) {
            PadSlider(stringResource(Res.string.pad_dead_zone), c.deadZone, 0f..0.5f, done) { live(c.copy(deadZone = it)) }
            SectionLabel(stringResource(Res.string.pad_curve))
            ChipFlow {
                listOf(PadCurve.Linear to Res.string.pad_curve_linear, PadCurve.Precise to Res.string.pad_curve_precise, PadCurve.Quick to Res.string.pad_curve_quick).forEach { (curve, name) ->
                    PadChip(stringResource(name), c.curve == curve) { onChange(c.copy(curve = curve)) }
                }
            }
        }
        if (c.kind == PadKind.Stick) PanelSwitch(stringResource(Res.string.pad_floating), c.floating) { onChange(c.copy(floating = it)) }
    } else {
        if (c.macro.isEmpty()) {
            SectionLabel(stringResource(Res.string.pad_press))
            ChipFlow {
                listOf(PadPress.Hold to Res.string.pad_press_hold, PadPress.Toggle to Res.string.pad_press_toggle, PadPress.Turbo to Res.string.pad_press_turbo).forEach { (press, name) ->
                    PadChip(stringResource(name), c.press == press) { onChange(c.copy(press = press)) }
                }
            }
        }
        if (c.kind == PadKind.Trigger) PanelSwitch(stringResource(Res.string.pad_analog), c.analog) { onChange(c.copy(analog = it)) }
        SectionLabel(stringResource(Res.string.pad_macro))
        Text(stringResource(Res.string.pad_macro_hint), color = PmColors.TextFaint, fontSize = 12.sp)
        ChipFlow {
            c.macro.forEachIndexed { i, step ->
                PadChip("${i + 1}. ${step.title()}  ×", selected = true) { onChange(c.copy(macro = c.macro.filterIndexed { j, _ -> j != i })) }
            }
            if (c.macro.size < PadProfileJson.MAX_MACRO) PadChip("+ ${stringResource(Res.string.pad_macro_add)}", selected = false) { addingStep = true }
        }
    }

    if (renaming) TextDialog(stringResource(Res.string.pad_label), c.label, PadProfileJson.MAX_LABEL, allowEmpty = true, onDismiss = { renaming = false }) { onChange(c.copy(label = it)) }
    if (picking) {
        TargetDialog(stringResource(Res.string.pad_sends), c.kind.directional, c.target, onDismiss = { picking = false }) { target, name ->
            // A label the user chose stays; one that only named the old target follows the new one.
            val auto = c.label.isEmpty() || (PadTarget.padButtons + PadTarget.keys).any { it.second == c.target && it.first == c.label }
            onChange(c.copy(target = target, label = if (!c.kind.directional && auto) name.take(PadProfileJson.MAX_LABEL) else c.label))
        }
    }
    if (addingStep) TargetDialog(stringResource(Res.string.pad_macro_add), directional = false, selected = null, onDismiss = { addingStep = false }) { target, _ -> onChange(c.copy(macro = c.macro + target)) }
}

private val SIZES = 5f..40f

@Composable
private fun PanelSwitch(title: String, on: Boolean, onChange: (Boolean) -> Unit) =
    SwitchRow(title, on, onChange, minHeight = 48.dp, padding = androidx.compose.foundation.layout.PaddingValues(vertical = 4.dp))

@Composable
private fun ValueRow(title: String, value: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(PmRadius.Key)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 46.dp).clip(shape).background(PmColors.Surface2).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, color = PmColors.TextMuted, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, color = PmColors.IrisSoft, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun TargetDialog(title: String, directional: Boolean, selected: PadTarget?, onDismiss: () -> Unit, onPick: (PadTarget, String) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PmColors.Surface,
        title = { Text(title, fontFamily = PmDisplay) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val groups: List<Pair<String?, List<PadTarget>>> = if (directional) {
                    listOf(null to PadTarget.directions)
                } else {
                    listOf(
                        stringResource(Res.string.pad_group_controller) to PadTarget.padButtons.map { it.second },
                        stringResource(Res.string.pad_group_mouse) to listOf(MouseButton.LEFT, MouseButton.RIGHT, MouseButton.MIDDLE).map(PadTarget::Mouse),
                        stringResource(Res.string.pad_group_keyboard) to PadTarget.keys.map { it.second },
                    )
                }
                groups.forEach { (name, targets) ->
                    if (name != null) SectionLabel(name)
                    ChipFlow {
                        targets.forEach { t ->
                            val label = t.title()
                            PadChip(label, t == selected) {
                                onPick(t, label)
                                onDismiss()
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { DialogButton(stringResource(Res.string.pad_cancel), PmColors.TextMuted, onDismiss) },
    )
}

@Composable
private fun PadKind.title(): String = stringResource(
    when (this) {
        PadKind.Button -> Res.string.pad_kind_button
        PadKind.Pill -> Res.string.pad_kind_pill
        PadKind.Trigger -> Res.string.pad_kind_trigger
        PadKind.Stick -> Res.string.pad_kind_stick
        PadKind.Dpad -> Res.string.pad_kind_dpad
        PadKind.Look -> Res.string.pad_kind_look
        PadKind.Wheel -> Res.string.pad_kind_wheel
    },
)

@Composable
private fun PadTarget.title(): String = when (this) {
    PadTarget.LeftStick -> stringResource(Res.string.pad_target_ls)
    PadTarget.RightStick -> stringResource(Res.string.pad_target_rs)
    PadTarget.Dpad -> stringResource(Res.string.pad_target_dpad)
    PadTarget.Wasd -> stringResource(Res.string.pad_target_wasd)
    PadTarget.Arrows -> stringResource(Res.string.pad_target_arrows)
    PadTarget.MouseMove -> stringResource(Res.string.pad_target_mouse)
    is PadTarget.Mouse -> stringResource(
        when (button) {
            MouseButton.LEFT -> Res.string.pad_mouse_left
            MouseButton.RIGHT -> Res.string.pad_mouse_right
            else -> Res.string.pad_mouse_middle
        },
    )
    is PadTarget.Button, is PadTarget.Trigger -> PadTarget.padButtons.first { it.second == this }.first
    is PadTarget.Key -> PadTarget.keys.firstOrNull { it.second == this }?.first ?: "?"
}
