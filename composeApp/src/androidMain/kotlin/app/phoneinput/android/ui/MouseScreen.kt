package app.phoneinput.android.ui

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.phoneinput.android.AppSettings
import app.phoneinput.android.stream.InputChannel
import app.phoneinput.android.stream.StreamUiState
import app.phoneinput.audio.Formats
import app.phoneinput.protocol.Keys
import app.phoneinput.protocol.Mods
import app.phoneinput.protocol.MouseButton
import app.phoneinput.protocol.InputAccess
import app.phoneinput.ui.icons.PmIcons
import app.phoneinput.ui.theme.PmColors
import app.phoneinput.ui.theme.PmMono
import app.phoneinput.ui.theme.PmDisplay
import app.phoneinput.ui.components.BarIconButton
import app.phoneinput.ui.components.SegmentedControl
import app.phoneinput.ui.components.rise
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay
import app.phoneinput.generated.resources.*
import org.jetbrains.compose.resources.stringResource

enum class MouseMode { Touchpad, Air, Presenter }

fun hasGyroscope(context: Context): Boolean =
    (context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager)?.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null

@Composable
fun MouseScreen(stream: StreamUiState, settings: AppSettings, wide: Boolean, onKeyboard: () -> Unit) {
    val context = LocalContext.current
    val gyro = remember { hasGyroscope(context) }
    val modes = if (gyro) MouseMode.entries else listOf(MouseMode.Touchpad, MouseMode.Presenter)
    var mode by rememberSaveable { mutableStateOf(MouseMode.Touchpad) }
    if (mode !in modes) mode = MouseMode.Touchpad
    // Full screen touchpad; only while this phone is allowed to control the computer.
    var fullscreen by rememberSaveable { mutableStateOf(false) }
    val canFull = mode == MouseMode.Touchpad && stream.inputAccess == InputAccess.Allowed
    if (!canFull) fullscreen = false

    BoxWithConstraints(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp)) {
        val compact = maxHeight < 560.dp
        val landscape = wide && maxWidth > maxHeight
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!compact) ScreenHeader(stringResource(Res.string.common_mouse)) {
                if (canFull) BarIconButton(PmIcons.Expand, stringResource(Res.string.input_fullscreen_touchpad), { fullscreen = true })
                if (!wide) BarIconButton(PmIcons.Keyboard, stringResource(Res.string.common_keyboard), onKeyboard)
            }
            Row(Modifier.rise(0), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ModeSwitch(modes, mode, { mode = it }, Modifier.weight(1f))
                if (compact && canFull) KeyChip("", { fullscreen = true }, icon = PmIcons.Expand, description = stringResource(Res.string.input_fullscreen_touchpad))
                if (!wide && compact) {
                    KeyChip("", onKeyboard, icon = PmIcons.Keyboard, description = stringResource(Res.string.common_keyboard))
                }
            }
            ControlGate(stream, Modifier.weight(1f).fillMaxWidth().rise(1)) {
                when (mode) {
                    MouseMode.Touchpad -> TouchpadMode(
                        settings, compact, landscape,
                        fullscreen = fullscreen,
                        onExitFullscreen = { fullscreen = false },
                        onKeyboard = {
                            fullscreen = false
                            onKeyboard()
                        },
                    )
                    MouseMode.Air -> AirMouseMode(settings, compact)
                    MouseMode.Presenter -> PresenterMode(settings, compact)
                }
            }
        }
    }
}

@Composable
fun ModeSwitch(modes: List<MouseMode>, current: MouseMode, onPick: (MouseMode) -> Unit, modifier: Modifier = Modifier) {
    SegmentedControl(modes.map { stringResource(when (it) { MouseMode.Touchpad -> Res.string.input_touchpad; MouseMode.Air -> Res.string.input_air_mouse; MouseMode.Presenter -> Res.string.input_presenter }) }, modes.indexOf(current), { onPick(modes[it]) }, modifier, iris = true, height = 40.dp)
}

/** Holds a mouse button while pressed (so it can be combined with the touchpad for dragging). */
@Composable
fun MouseButtonKey(label: String, button: Int, modifier: Modifier = Modifier, height: Dp = 56.dp, settings: AppSettings) {
    val view = LocalView.current
    val haptics by settings.clickHaptics.state.collectAsState()
    var pressed by remember { mutableStateOf(false) }
    val clickDescription = stringResource(Res.string.input_click, label)
    BoxWithConstraints(
        modifier
            .height(height)
            .graphicsLayer { val sc = if (pressed) 0.96f else 1f; scaleX = sc; scaleY = sc }
            .clip(RoundedCornerShape(20.dp))
            .background(if (pressed) PmColors.IrisBg else PmColors.Surface)
            .border(1.dp, if (pressed) PmColors.Iris else PmColors.BorderStrong, RoundedCornerShape(20.dp))
            .semantics { contentDescription = clickDescription }
            .pointerInput(button) {
                awaitEachGesture {
                    awaitFirstDown().consume()
                    pressed = true
                    InputChannel.button(button, true)
                    view.tick(haptics)
                    waitForUpOrCancellation()
                    InputChannel.button(button, false)
                    pressed = false
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val narrowKey = maxWidth < 64.dp
        Text(
            label, color = if (pressed) PmColors.IrisSoft else PmColors.Text, fontWeight = FontWeight.SemiBold,
            // Never wrap mid-word ("Middl/e"); on very narrow buttons the text gets a little smaller.
            fontSize = if (narrowKey) 12.sp else 14.sp, maxLines = 1, softWrap = false,
        )
    }
}

@Composable
private fun TouchpadMode(
    settings: AppSettings,
    compact: Boolean,
    sideKeys: Boolean,
    fullscreen: Boolean,
    onExitFullscreen: () -> Unit,
    onKeyboard: () -> Unit,
) {
    var dragLock by remember { mutableStateOf(false) }
    val view = LocalView.current
    val haptics by settings.clickHaptics.state.collectAsState()
    DisposableEffect(Unit) { onDispose { if (dragLock) InputChannel.button(MouseButton.LEFT, false) } }
    val buttons: @Composable (Modifier) -> Unit = { m ->
        Row(m, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MouseButtonKey(stringResource(Res.string.common_left), MouseButton.LEFT, Modifier.weight(1f), settings = settings)
            MouseButtonKey(stringResource(Res.string.common_middle), MouseButton.MIDDLE, Modifier.weight(0.85f), settings = settings)
            MouseButtonKey(stringResource(Res.string.common_right), MouseButton.RIGHT, Modifier.weight(1f), settings = settings)
        }
    }
    fun toggleDragLock() {
        dragLock = !dragLock
        InputChannel.button(MouseButton.LEFT, dragLock)
        view.feel(if (dragLock) Feel.Double else Feel.Light, haptics)
    }
    if (fullscreen) FullscreenPad(settings, dragLock, ::toggleDragLock, onExitFullscreen, onKeyboard)
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // The pad takes the full width; the metal wheel sits in its bottom-right corner.
            Box(Modifier.weight(1f).fillMaxWidth()) {
                TouchpadSurface(
                    settings,
                    Modifier.fillMaxSize(),
                    hint = if (compact) null else stringResource(Res.string.input_touchpad_drag_hint),
                    dragLock = dragLock,
                )
                ScrollStrip(
                    settings,
                    Modifier.align(Alignment.BottomEnd).padding(10.dp).size(if (compact) 60.dp else 72.dp, if (compact) 88.dp else 108.dp),
                )
            }
            // Narrow phones (under ~400 dp for this row) get an icon-only Drag lock so the three
            // mouse buttons keep room for their labels on one line.
            BoxWithConstraints(Modifier.fillMaxWidth()) {
            val narrow = maxWidth < 400.dp
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                buttons(Modifier.weight(1f))
                KeyChip(
                    if (compact || narrow) "" else stringResource(Res.string.input_drag_lock),
                    onClick = ::toggleDragLock,
                    modifier = if (compact || narrow) Modifier.widthIn(min = 56.dp) else Modifier,
                    active = dragLock,
                    icon = PmIcons.Move,
                    height = 56.dp,
                    description = stringResource(if (dragLock) Res.string.input_drag_lock_on else Res.string.input_drag_lock),
                )
            }
            }
        }
        if (sideKeys) PcKeysColumn(Modifier.width(200.dp).fillMaxHeight())
    }
}

/** Landscape: modifiers, arrows and Enter beside the touchpad. */
@Composable
private fun PcKeysColumn(modifier: Modifier) {
    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            KeyChip(stringResource(Res.string.mouse_escape), { InputChannel.tap(Keys.ESCAPE) }, Modifier.weight(1f), description = stringResource(Res.string.mouse_escape))
            KeyChip(stringResource(Res.string.mouse_tab), { InputChannel.tap(Keys.TAB) }, Modifier.weight(1f), description = stringResource(Res.string.mouse_tab))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            KeyChip("", { InputChannel.tap(Keys.UP) }, Modifier.weight(1f), icon = PmIcons.ChevronUp, description = stringResource(Res.string.common_up))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            KeyChip("", { InputChannel.tap(Keys.LEFT) }, Modifier.weight(1f), icon = PmIcons.ChevronLeft, description = stringResource(Res.string.kmf_left))
            KeyChip("", { InputChannel.tap(Keys.DOWN) }, Modifier.weight(1f), icon = PmIcons.ChevronDown, description = stringResource(Res.string.common_down))
            KeyChip("", { InputChannel.tap(Keys.RIGHT) }, Modifier.weight(1f), icon = PmIcons.Chevron, description = stringResource(Res.string.kmf_right))
        }
        KeyChip(stringResource(Res.string.mouse_enter), { InputChannel.tap(Keys.ENTER) }, Modifier.fillMaxWidth(), description = stringResource(Res.string.mouse_enter))
        KeyChip(stringResource(Res.string.common_backspace), { InputChannel.tap(Keys.BACKSPACE) }, Modifier.fillMaxWidth(), description = stringResource(Res.string.common_backspace))
    }
}

// --- Air mouse ---------------------------------------------------------------------------------

/**
 * Turns gyroscope rotation into pointer movement while running. Readings arrive on their own
 * high-priority thread at the sensor's fastest rate and go straight to [InputChannel].
 */
class AirPointer(context: Context) : SensorEventListener {
    private val sensors = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val gyro = sensors.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private var thread: HandlerThread? = null
    private var lastNs = 0L

    @Volatile var gain = 1200f

    fun start() {
        if (gyro == null || thread != null) return
        val t = HandlerThread("pm-air", Process.THREAD_PRIORITY_URGENT_DISPLAY).also { it.start() }
        thread = t
        lastNs = 0L
        sensors.registerListener(this, gyro, SensorManager.SENSOR_DELAY_FASTEST, Handler(t.looper))
    }

    fun stop() {
        sensors.unregisterListener(this)
        thread?.quitSafely()
        thread = null
    }

    override fun onSensorChanged(e: SensorEvent) {
        val dt = if (lastNs == 0L) 0f else (e.timestamp - lastNs) / 1e9f
        lastNs = e.timestamp
        if (dt <= 0f || dt > 0.1f) return
        // Held like a remote, screen up: turning left/right is rotation around z, tilting up/down around x.
        val yaw = e.values[2]
        val pitch = e.values[0]
        // Ignore the tiny drift of a still hand.
        val dead = 0.02f
        val x = if (kotlin.math.abs(yaw) < dead) 0f else -yaw * dt * gain
        val y = if (kotlin.math.abs(pitch) < dead) 0f else -pitch * dt * gain
        if (x != 0f || y != 0f) InputChannel.move(x, y)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}

@Composable
private fun rememberAirPointer(settings: AppSettings): AirPointer {
    val context = LocalContext.current
    val sens by settings.airSensitivity.state.collectAsState()
    val air = remember { AirPointer(context.applicationContext) }
    air.gain = sens * 200f
    DisposableEffect(air) { onDispose { air.stop() } }
    return air
}

/** Moves the pointer with the phone while held down. */
@Composable
private fun HoldToPoint(air: AirPointer, label: String, modifier: Modifier, onDown: () -> Unit = {}, onUp: () -> Unit = {}) {
    var held by remember { mutableStateOf(false) }
    Box(
        modifier
            .clip(RoundedCornerShape(32.dp))
            .background(if (held) PmColors.Iris else PmColors.IrisBg)
            .border(1.dp, PmColors.IrisLine, RoundedCornerShape(32.dp))
            .semantics { contentDescription = label }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown().consume()
                    held = true
                    onDown()
                    air.start()
                    waitForUpOrCancellation()
                    air.stop()
                    onUp()
                    held = false
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(PmIcons.Crosshair, contentDescription = null, tint = if (held) PmColors.OnIris else PmColors.Iris, modifier = Modifier.size(36.dp))
            Text(if (held) stringResource(Res.string.input_pointing) else label, color = if (held) PmColors.OnIris else PmColors.IrisSoft, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun AirMouseMode(settings: AppSettings, compact: Boolean) {
    val air = rememberAirPointer(settings)
    val sens by settings.airSensitivity.state.collectAsState()
    Column(
        Modifier.fillMaxSize().clip(RoundedCornerShape(28.dp)).background(PmColors.Surface).border(1.dp, PmColors.Border, RoundedCornerShape(28.dp)).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (!compact) {
            Text(stringResource(Res.string.input_air_instructions), color = PmColors.TextMuted, fontSize = 14.sp, textAlign = TextAlign.Center)
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val d = minOf(maxWidth, maxHeight, 240.dp)
            HoldToPoint(air, stringResource(Res.string.input_hold_to_move), Modifier.size(d))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MouseButtonKey(stringResource(Res.string.common_left), MouseButton.LEFT, Modifier.weight(1f), settings = settings)
            MouseButtonKey(stringResource(Res.string.common_right), MouseButton.RIGHT, Modifier.weight(1f), settings = settings)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(Res.string.input_sensitivity), color = PmColors.TextMuted, fontSize = 13.sp, modifier = Modifier.width(84.dp))
            Slider(
                value = sens,
                onValueChange = withEdgeFeel(sens, settings.airSensitivity.range, settings.airSensitivity::set),
                valueRange = settings.airSensitivity.range,
                colors = pmSliderColors(),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
fun pmSliderColors() = SliderDefaults.colors(
    thumbColor = PmColors.Iris,
    activeTrackColor = PmColors.Iris,
    inactiveTrackColor = PmColors.BorderStrong,
)

// --- Presenter ---------------------------------------------------------------------------------

@Composable
private fun PresenterMode(settings: AppSettings, compact: Boolean) {
    val context = LocalContext.current
    val gyro = remember { hasGyroscope(context) }
    val air = rememberAirPointer(settings)
    var startedAt by rememberSaveable { mutableLongStateOf(0L) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(startedAt) {
        while (startedAt != 0L) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.fillMaxWidth().height(if (compact) 96.dp else 150.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BigKey(stringResource(Res.string.input_previous), PmIcons.Prev, Modifier.weight(1f).fillMaxHeight()) { InputChannel.tap(Keys.PAGE_UP) }
            BigKey(stringResource(Res.string.input_next), PmIcons.Next, Modifier.weight(1.4f).fillMaxHeight(), accent = true) { InputChannel.tap(Keys.PAGE_DOWN) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KeyChip(
                stringResource(if (startedAt == 0L) Res.string.input_start_show else Res.string.input_end_show),
                onClick = {
                    if (startedAt == 0L) {
                        InputChannel.tap(Keys.function(5))
                        startedAt = System.currentTimeMillis()
                        now = startedAt
                    } else {
                        InputChannel.tap(Keys.ESCAPE)
                        startedAt = 0L
                    }
                },
                modifier = Modifier.weight(1f),
                icon = if (startedAt == 0L) PmIcons.Play else PmIcons.Stop,
                height = 52.dp,
            )
            KeyChip(stringResource(Res.string.input_black_screen), { InputChannel.tap(Keys.letter('b')) }, Modifier.weight(1f), icon = PmIcons.Screen, height = 52.dp)
        }
        if (startedAt != 0L) {
            Text(
                Formats.duration(now - startedAt),
                color = PmColors.Text,
                fontSize = 40.sp,
                fontFamily = PmMono,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (gyro) {
            // PowerPoint: Ctrl+L turns the pointer into a laser; the phone's motion moves it.
            HoldToPoint(
                air,
                stringResource(Res.string.input_hold_for_laser),
                Modifier.fillMaxWidth().heightIn(min = 88.dp).height(if (compact) 88.dp else 120.dp),
                onDown = { InputChannel.tap(Keys.letter('l'), Mods.CTRL) },
                onUp = { InputChannel.tap(Keys.letter('l'), Mods.CTRL) },
            )
        }
        Text(stringResource(Res.string.input_media), color = PmColors.TextMuted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KeyChip("", { InputChannel.tap(Keys.PREVIOUS_TRACK) }, Modifier.weight(1f), icon = PmIcons.Prev, description = stringResource(Res.string.input_previous_track), height = 52.dp)
            KeyChip("", { InputChannel.tap(Keys.PLAY_PAUSE) }, Modifier.weight(1f), icon = PmIcons.Play, description = stringResource(Res.string.input_play_pause), height = 52.dp)
            KeyChip("", { InputChannel.tap(Keys.NEXT_TRACK) }, Modifier.weight(1f), icon = PmIcons.Next, description = stringResource(Res.string.input_next_track), height = 52.dp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KeyChip("", { InputChannel.tap(Keys.VOLUME_DOWN) }, Modifier.weight(1f), icon = PmIcons.Minus, description = stringResource(Res.string.common_volume_down), height = 52.dp)
            KeyChip(stringResource(Res.string.common_mute), { InputChannel.tap(Keys.MUTE) }, Modifier.weight(1f), height = 52.dp)
            KeyChip("", { InputChannel.tap(Keys.VOLUME_UP) }, Modifier.weight(1f), icon = PmIcons.Plus, description = stringResource(Res.string.common_volume_up), height = 52.dp)
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun BigKey(label: String, icon: ImageVector, modifier: Modifier, accent: Boolean = false, onClick: () -> Unit) {
    val view = LocalView.current
    Column(
        modifier
            .clip(RoundedCornerShape(28.dp))
            .background(if (accent) PmColors.Iris else PmColors.Surface)
            .border(1.dp, if (accent) PmColors.Iris else PmColors.BorderStrong, RoundedCornerShape(28.dp))
            .pointerInput(Unit) {
                // Fires on touch down: a clicker shouldn't wait for the finger to lift.
                awaitEachGesture {
                    awaitFirstDown().consume()
                    onClick()
                    view.tick(true)
                    waitForUpOrCancellation()
                }
            }
            .semantics { contentDescription = label },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = if (accent) PmColors.OnIris else PmColors.Text, modifier = Modifier.size(40.dp))
        Text(label, color = if (accent) PmColors.OnIris else PmColors.Text, fontSize = if (accent) 20.sp else 16.sp, fontWeight = FontWeight.Bold, fontFamily = if (accent) PmDisplay else null)
    }
}


/**
 * Full screen touchpad: the pad fills the whole screen (system bars and the bottom bar hidden).
 * Top left, "Buttons" shows or hides a floating row of Left / Middle / Right / Drag lock; top
 * right opens the keyboard; the metal wheel sits bottom right. Back leaves full screen.
 */
@Composable
private fun FullscreenPad(
    settings: AppSettings,
    dragLock: Boolean,
    onDragLock: () -> Unit,
    onExit: () -> Unit,
    onKeyboard: () -> Unit,
) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onExit,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val view = LocalView.current
        DisposableEffect(view) {
            val window = (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
            if (window != null) {
                window.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
                window.setDimAmount(0f)
                if (android.os.Build.VERSION.SDK_INT >= 28) {
                    window.attributes = window.attributes.also {
                        it.layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }
                androidx.core.view.WindowCompat.getInsetsController(window, view).apply {
                    systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
                }
            }
            onDispose {}
        }
        var showButtons by rememberSaveable { mutableStateOf(false) }
        UnbufferedTouches()
        Box(Modifier.fillMaxSize().background(PmColors.Bg).padding(8.dp)) {
            TouchpadSurface(
                settings,
                Modifier.fillMaxSize(),
                hint = stringResource(Res.string.input_back_fullscreen),
                dragLock = dragLock,
            )
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    KeyChip(
                        stringResource(Res.string.input_buttons), { showButtons = !showButtons }, active = showButtons, icon = PmIcons.Mouse,
                        description = stringResource(if (showButtons) Res.string.input_hide_mouse_buttons else Res.string.input_show_mouse_buttons),
                    )
                    Spacer(Modifier.weight(1f))
                    KeyChip(stringResource(Res.string.common_keyboard), onKeyboard, icon = PmIcons.Keyboard)
                }
                androidx.compose.animation.AnimatedVisibility(
                    showButtons,
                    enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.expandVertically(),
                    exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.shrinkVertically(),
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MouseButtonKey(stringResource(Res.string.common_left), MouseButton.LEFT, Modifier.weight(1f), height = 52.dp, settings = settings)
                        MouseButtonKey(stringResource(Res.string.common_middle), MouseButton.MIDDLE, Modifier.weight(0.85f), height = 52.dp, settings = settings)
                        MouseButtonKey(stringResource(Res.string.common_right), MouseButton.RIGHT, Modifier.weight(1f), height = 52.dp, settings = settings)
                        KeyChip(
                            "", onDragLock, Modifier.widthIn(min = 56.dp), active = dragLock, icon = PmIcons.Move, height = 52.dp,
                            description = stringResource(if (dragLock) Res.string.input_drag_lock_on else Res.string.input_drag_lock),
                        )
                    }
                }
            }
            ScrollStrip(settings, Modifier.align(Alignment.BottomEnd).padding(14.dp).size(84.dp, 124.dp))
        }
    }
}