@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package app.phoneinput.desktop.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.ApplicationScope
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import app.phoneinput.desktop.DesktopController
import org.jetbrains.compose.resources.StringResource
import app.phoneinput.desktop.DesktopState
import app.phoneinput.desktop.net.UsbDevice
import app.phoneinput.desktop.screen.ScreenPhase
import app.phoneinput.desktop.screen.ScreenUi
import app.phoneinput.protocol.ControlMsg
import app.phoneinput.protocol.PhoneButton
import app.phoneinput.protocol.ScreenWire
import app.phoneinput.ui.components.AccentButton
import app.phoneinput.ui.components.Banner
import app.phoneinput.ui.components.OutlineButton
import app.phoneinput.ui.components.PulseDot
import app.phoneinput.ui.components.SwitchRow
import app.phoneinput.ui.icons.PmIcons
import app.phoneinput.ui.theme.PhoneInputTheme
import app.phoneinput.ui.theme.PmColors
import app.phoneinput.ui.theme.PmRadius
import java.awt.Dimension
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import kotlin.math.min
import kotlin.math.roundToInt
import app.phoneinput.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/** The phone window: a connected phone's screen on this computer, with its buttons. */
@Composable
fun ApplicationScope.PhoneWindow(ui: ScreenUi, state: DesktopState, controller: DesktopController) {
    val windowState = rememberWindowState(width = 560.dp, height = 900.dp, position = WindowPosition(Alignment.CenterEnd))
    Window(
        onCloseRequest = controller::closeScreen,
        title = stringResource(Res.string.phone_title, ui.phoneName),
        icon = rememberVectorPainter(PmIcons.AppMark),
        state = windowState,
        undecorated = true,
    ) {
        window.minimumSize = Dimension(420, 420)
        val chrome = remember { WindowChrome(this) }
        // Turn the window with the phone: swap its sides when the picture flips between portrait and landscape.
        var landscape by remember { mutableStateOf<Boolean?>(null) }
        LaunchedEffect(landscape) {
            val wide = landscape ?: return@LaunchedEffect
            val size = windowState.size
            if ((size.width > size.height) == wide) return@LaunchedEffect
            val gc = window.graphicsConfiguration
            val insets = Toolkit.getDefaultToolkit().getScreenInsets(gc)
            val area = gc.bounds.apply {
                x += insets.left; y += insets.top
                width -= insets.left + insets.right; height -= insets.top + insets.bottom
            }
            val w = min(size.height.value, area.width.toFloat())
            val h = min(size.width.value, area.height.toFloat())
            windowState.size = DpSize(w.dp, h.dp)
            // Keep it on the screen it is on.
            val x = window.x.coerceIn(area.x, area.x + area.width - w.roundToInt())
            val y = window.y.coerceIn(area.y, area.y + area.height - h.roundToInt())
            windowState.position = WindowPosition(x.dp, y.dp)
        }
        PhoneInputTheme {
            WindowFrame(
                chrome = chrome,
                onHideToTray = null,
                onClose = controller::closeScreen,
                titleContent = {
                    Icon(PmIcons.Phone, contentDescription = null, tint = PmColors.Iris, modifier = Modifier.size(18.dp))
                    TitleText(ui.phoneName)
                    Spacer(Modifier.size(6.dp))
                    PhaseChip(ui)
                },
            ) {
                // Setting up full control while the picture runs in Basic mode.
                var setup by remember { mutableStateOf(false) }
                val ready = state.usb.devices.any { it.state == UsbDevice.State.Ready }
                when (ui.phase) {
                    ScreenPhase.Live, ScreenPhase.Starting -> if (setup && ui.basic) {
                        SetupView(ui, state, controller, onBack = { setup = false })
                    } else {
                        LiveView(ui, controller, fullReady = remember(state.usb, ui.basic, ui.model) { controller.screen.fullControlAvailable() }, onSetup = { setup = true }, onShape = { landscape = it })
                    }
                    ScreenPhase.Asking -> Waiting(
                        title = stringResource(Res.string.phone_allow_on, ui.phoneName),
                        body = stringResource(Res.string.phone_allow_screen),
                        onCancel = controller::closeScreen,
                    )
                    ScreenPhase.Denied -> Message(
                        title = stringResource(Res.string.phone_denied_title, ui.phoneName),
                        body = stringResource(Res.string.phone_denied_body),
                        primary = stringResource(Res.string.phone_ask_again) to controller::retryScreen,
                        onClose = controller::closeScreen,
                    )
                    ScreenPhase.NeedsSetup -> SetupView(ui, state, controller)
                    ScreenPhase.Failed -> SetupView(ui, state, controller, error = ui.message)
                }
                // The phone was just connected from the setup page: carry on without another click.
                var wasReady by remember { mutableStateOf(ready) }
                LaunchedEffect(ready) {
                    if (ready && !wasReady) {
                        if (ui.phase == ScreenPhase.NeedsSetup) controller.retryScreen()
                        else if (setup && ui.basic) {
                            setup = false
                            controller.useFullControl()
                        }
                    }
                    wasReady = ready
                }
            }
        }
    }
}

@Composable
private fun PhaseChip(ui: ScreenUi) {
    val (text, color) = when (ui.phase) {
        ScreenPhase.Live -> (if (ui.paused) stringResource(Res.string.phone_status_paused)
            else stringResource(if (ui.control) Res.string.phone_status_live else Res.string.phone_status_view_fps, ui.fps))
            .let { if (ui.basic) stringResource(Res.string.phone_basic, it) else it } to
            (if (ui.paused) PmColors.Warn else PmColors.Iris)
        ScreenPhase.Starting -> stringResource(Res.string.common_starting) to PmColors.IrisSoft
        ScreenPhase.Asking -> stringResource(Res.string.phone_waiting_phone) to PmColors.Warn
        ScreenPhase.Denied -> stringResource(Res.string.common_not_allowed) to PmColors.Danger
        ScreenPhase.NeedsSetup -> stringResource(Res.string.phone_setup_needed) to PmColors.Warn
        ScreenPhase.Failed -> stringResource(Res.string.phone_stopped) to PmColors.Danger
    }
    Row(
        Modifier.clip(CircleShape).background(color.copy(alpha = 0.13f)).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        PulseDot(color, pulsing = ui.phase == ScreenPhase.Live && !ui.paused, size = 7.dp)
        Text(text, color = color, fontSize = 12.sp, maxLines = 1, softWrap = false)
    }
}

private data class RailButton(val button: PhoneButton, val label: StringResource, val shortcut: String, val icon: ImageVector)

private val railButtons = listOf(
    RailButton(PhoneButton.Back, Res.string.common_back, "Esc", PmIcons.Back),
    RailButton(PhoneButton.Home, Res.string.phone_home, "Ctrl+H", PmIcons.Home),
    RailButton(PhoneButton.Recents, Res.string.phone_recent_apps, "Ctrl+R", PmIcons.Recents),
    RailButton(PhoneButton.VolumeUp, Res.string.common_volume_up, "Ctrl+↑", PmIcons.VolumeUp),
    RailButton(PhoneButton.VolumeDown, Res.string.common_volume_down, "Ctrl+↓", PmIcons.VolumeDown),
    RailButton(PhoneButton.Rotate, Res.string.phone_rotate, "Ctrl+←", PmIcons.Rotate),
    RailButton(PhoneButton.Screenshot, Res.string.common_screenshot, "Ctrl+S", PmIcons.Screenshot),
    RailButton(PhoneButton.Notifications, Res.string.phone_notifications, "Ctrl+N", PmIcons.Bell),
    RailButton(PhoneButton.Power, Res.string.phone_lock_screen, "Ctrl+L", PmIcons.Lock),
)

/** Picture sizes offered (longest side in pixels). */
private val qualities = listOf(Res.string.phone_sharp to 1920, Res.string.phone_balanced to 1280, Res.string.phone_fast to 960)

@Composable
private fun LiveView(ui: ScreenUi, controller: DesktopController, fullReady: Boolean, onSetup: () -> Unit, onShape: (landscape: Boolean) -> Unit) {
    // The session is replaced when the picture restarts (new size): look it up again then.
    val session = remember(ui.phase, ui.maxSize, ui.basic) { controller.screen.session }
    val image by (session?.frames?.image ?: remember { kotlinx.coroutines.flow.MutableStateFlow<ImageBitmap?>(null) }).collectAsState()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val shape = image?.let { it.width > it.height }
    LaunchedEffect(shape) { shape?.let(onShape) }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.weight(1f).fillMaxWidth().padding(start = 16.dp, top = 16.dp, end = 8.dp)) {
            Box(
                Modifier.weight(1f).fillMaxHeight()
                    .focusRequester(focus)
                    .focusable()
                    .onPreviewKeyEvent { e -> handleKey(e, controller) },
                contentAlignment = Alignment.Center,
            ) {
                val img = image
                if (img == null || session == null) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(color = PmColors.Iris, strokeWidth = 3.dp, modifier = Modifier.size(32.dp))
                        Text(stringResource(Res.string.phone_starting_phone_screen), color = PmColors.TextMuted, fontSize = 13.sp)
                    }
                } else {
                    PhonePicture(img, ui, controller, onFocus = { runCatching { focus.requestFocus() } }, videoSize = { session.videoWidth to session.videoHeight })
                }
            }
            Column(
                Modifier.width(56.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(start = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                railButtons.forEach { b ->
                    RailIcon(b.icon, stringResource(Res.string.phone_shortcut, stringResource(b.label), b.shortcut), enabled = ui.control) {
                        controller.screenInput(ControlMsg.Button(b.button))
                        runCatching { focus.requestFocus() }
                    }
                }
            }
        }
        if (ui.paused) {
            Banner(stringResource(Res.string.phone_paused_banner), PmColors.Warn, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        }
        if (ui.phase == ScreenPhase.Live && ui.control && !ui.controlReady) ControlBlocked(ui, controller, fullReady, onSetup)
        BottomBar(ui, controller, fullReady, onSetup)
    }
}

/** The picture is there but the phone ignores clicks: what to turn on, and the quickest way round it. */
@Composable
private fun ControlBlocked(ui: ScreenUi, controller: DesktopController, fullReady: Boolean, onSetup: () -> Unit) {
    Column(
        Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(PmRadius.Control))
            .background(PmColors.Warn.copy(alpha = 0.08f)).border(1.dp, PmColors.Warn.copy(alpha = 0.45f), RoundedCornerShape(PmRadius.Control))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(Res.string.phone_control_blocked_title), color = PmColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Text(
            when {
                    !ui.basic -> stringResource(Res.string.phone_blocked_usb)
                fullReady -> stringResource(Res.string.phone_control_connected, ui.phoneName)
                else -> stringResource(Res.string.phone_control_setup)
            },
            color = PmColors.TextMuted,
            fontSize = 12.sp,
            lineHeight = 18.sp,
        )
        if (ui.basic) FullControlButton(controller, fullReady, onSetup)
    }
}

@Composable
private fun FullControlButton(controller: DesktopController, fullReady: Boolean, onSetup: () -> Unit) {
    AccentButton(
        stringResource(if (fullReady) Res.string.phone_use_full_control else Res.string.phone_setup_full_control),
        onClick = { if (fullReady) controller.useFullControl() else onSetup() },
        height = 36.dp,
        container = PmColors.Iris,
        content = PmColors.OnIris,
    )
}

/** Draws the phone's screen and turns the mouse into touches on it. */
@Composable
private fun PhonePicture(img: ImageBitmap, ui: ScreenUi, controller: DesktopController, onFocus: () -> Unit, videoSize: () -> Pair<Int, Int>) {
    val screenDescription = stringResource(Res.string.phone_phone_screen, ui.phoneName)
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    val control = ui.control

    // Where the picture sits inside the box (fit, centred).
    fun layout(): Triple<Float, Float, Float> {
        val scale = min(boxSize.width / img.width.toFloat(), boxSize.height / img.height.toFloat())
        val ox = (boxSize.width - img.width * scale) / 2
        val oy = (boxSize.height - img.height * scale) / 2
        return Triple(scale, ox, oy)
    }

    /** Mouse position to video pixels; null outside the picture. */
    fun toVideo(p: Offset, clamp: Boolean): Triple<Int, Int, Pair<Int, Int>>? {
        val (vw, vh) = videoSize()
        if (vw <= 0 || vh <= 0) return null
        val (scale, ox, oy) = layout()
        var x = (p.x - ox) / scale * vw / img.width
        var y = (p.y - oy) / scale * vh / img.height
        if (!clamp && (x < 0 || y < 0 || x >= vw || y >= vh)) return null
        x = x.coerceIn(0f, vw - 1f)
        y = y.coerceIn(0f, vh - 1f)
        return Triple(x.roundToInt(), y.roundToInt(), vw to vh)
    }

    Canvas(
        Modifier.fillMaxSize()
            .onSizeChanged { boxSize = it }
            .semantics { contentDescription = screenDescription }
            .pointerInput(control, img.width, img.height) {
                var down = false
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent()
                        val pos = e.changes.firstOrNull()?.position ?: continue
                        when (e.type) {
                            PointerEventType.Press -> {
                                onFocus()
                                if (!control) continue
                                when (e.button) {
                                    PointerButton.Secondary -> controller.screenInput(ControlMsg.Button(PhoneButton.Back))
                                    PointerButton.Tertiary -> controller.screenInput(ControlMsg.Button(PhoneButton.Home))
                                    else -> toVideo(pos, clamp = false)?.let { (x, y, s) ->
                                        down = true
                                        controller.screenInput(ControlMsg.Touch(ScreenWire.TOUCH_DOWN, x, y, s.first, s.second))
                                    }
                                }
                            }
                            PointerEventType.Move -> if (down) {
                                toVideo(pos, clamp = true)?.let { (x, y, s) ->
                                    controller.screenInput(ControlMsg.Touch(ScreenWire.TOUCH_MOVE, x, y, s.first, s.second))
                                }
                            }
                            PointerEventType.Release -> if (down) {
                                down = false
                                toVideo(pos, clamp = true)?.let { (x, y, s) ->
                                    controller.screenInput(ControlMsg.Touch(ScreenWire.TOUCH_UP, x, y, s.first, s.second))
                                }
                            }
                            PointerEventType.Scroll -> if (control) {
                                val d = e.changes.first().scrollDelta
                                toVideo(pos, clamp = false)?.let { (x, y, s) ->
                                    // Wheel down scrolls content up, as on a phone.
                                    controller.screenInput(ControlMsg.Scroll(x, y, s.first, s.second, -d.x, -d.y))
                                }
                            }
                            PointerEventType.Exit -> if (down) {
                                down = false
                                toVideo(pos, clamp = true)?.let { (x, y, s) ->
                                    controller.screenInput(ControlMsg.Touch(ScreenWire.TOUCH_UP, x, y, s.first, s.second))
                                }
                            }
                        }
                    }
                }
            },
    ) {
        val (scale, ox, oy) = layout()
        val w = (img.width * scale).roundToInt()
        val h = (img.height * scale).roundToInt()
        if (w > 0 && h > 0) {
            drawImage(img, dstOffset = IntOffset(ox.roundToInt(), oy.roundToInt()), dstSize = IntSize(w, h))
        }
    }
}

/** Keyboard on the phone: typing, editing keys and the window's shortcuts. */
private fun handleKey(e: KeyEvent, controller: DesktopController): Boolean {
    val ctrl = e.isCtrlPressed
    if (e.type == KeyEventType.KeyDown && ctrl && !e.isAltPressed) {
        val button = when (e.key) {
            Key.H -> PhoneButton.Home
            Key.R -> PhoneButton.Recents
            Key.DirectionUp -> PhoneButton.VolumeUp
            Key.DirectionDown -> PhoneButton.VolumeDown
            Key.DirectionLeft -> PhoneButton.Rotate
            Key.S -> PhoneButton.Screenshot
            Key.N -> PhoneButton.Notifications
            Key.L -> PhoneButton.Power
            else -> null
        }
        if (button != null) {
            controller.screenInput(ControlMsg.Button(button))
            return true
        }
        if (e.key == Key.V) {
            val text = runCatching { Toolkit.getDefaultToolkit().systemClipboard.getData(DataFlavor.stringFlavor) as String }.getOrNull()
            if (!text.isNullOrEmpty()) controller.screenInput(ControlMsg.Text(text))
            return true
        }
    }
    if (e.type == KeyEventType.KeyDown && e.key == Key.Escape) {
        controller.screenInput(ControlMsg.Button(PhoneButton.Back))
        return true
    }
    // Plain characters are typed as text (keeps the computer's keyboard layout).
    if (e.type == KeyEventType.KeyDown && !ctrl && !e.isAltPressed) {
        val cp = e.utf16CodePoint
        if (cp >= 0x20 && cp != 0x7f && e.key !in editingKeys) {
            controller.screenInput(ControlMsg.Text(String(Character.toChars(cp))))
            return true
        }
    }
    val code = androidKeyCode(e.key) ?: return false
    if (e.type != KeyEventType.KeyDown && e.type != KeyEventType.KeyUp) return false
    var meta = 0
    if (e.isShiftPressed) meta = meta or META_SHIFT
    if (ctrl) meta = meta or META_CTRL
    if (e.isAltPressed) meta = meta or META_ALT
    controller.screenInput(ControlMsg.Key(e.type == KeyEventType.KeyDown, code, meta))
    return true
}

private val editingKeys = setOf(Key.Enter, Key.NumPadEnter, Key.Backspace, Key.Delete, Key.Tab)

private const val META_SHIFT = 0x1
private const val META_ALT = 0x2
private const val META_CTRL = 0x1000

/** Compose key to Android KeyEvent code, for keys that aren't plain text. */
private fun androidKeyCode(k: Key): Int? = when (k) {
    Key.Enter, Key.NumPadEnter -> 66
    Key.Backspace -> 67
    Key.Delete -> 112
    Key.Tab -> 61
    Key.Spacebar -> 62
    Key.DirectionUp -> 19
    Key.DirectionDown -> 20
    Key.DirectionLeft -> 21
    Key.DirectionRight -> 22
    Key.MoveHome -> 122
    Key.MoveEnd -> 123
    Key.PageUp -> 92
    Key.PageDown -> 93
    else -> {
        // Letters and digits, for Ctrl+A / Ctrl+C / Ctrl+Z and the like in phone apps.
        val vk = k.nativeKeyCode
        when (vk) {
            in 65..90 -> 29 + (vk - 65)
            in 48..57 -> 7 + (vk - 48)
            else -> null
        }
    }
}

@Composable
private fun RailIcon(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp, 40.dp).clip(RoundedCornerShape(PmRadius.Control))
            .background(PmColors.Surface)
            .border(1.dp, PmColors.Border, RoundedCornerShape(PmRadius.Control))
            .clickable(enabled = enabled, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = if (enabled) PmColors.Text else PmColors.TextFaint, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun BottomBar(ui: ScreenUi, controller: DesktopController, fullReady: Boolean, onSetup: () -> Unit) {
    Box(Modifier.fillMaxWidth().background(PmColors.Surface), contentAlignment = Alignment.Center) {
    // Kept together in a wide window instead of spread to its far ends.
    Row(
        Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SwitchRow(
            title = stringResource(Res.string.phone_control),
            checked = ui.control,
            onCheckedChange = controller::setScreenControl,
            modifier = Modifier.weight(1f),
            // The encrypted link's code (Basic mode) sits here: the title bar has no room for it.
            subtitle = stringResource(when {
                !ui.control -> Res.string.common_view_only
                ui.controlReady -> Res.string.phone_mouse_keyboard
                else -> Res.string.phone_not_working
            }).let { mode ->
                if (ui.code.isEmpty()) mode else stringResource(Res.string.phone_code, mode, ui.code.chunked(3).joinToString("\u00A0"))
            },
            minHeight = 44.dp,
            padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 0.dp),
        )
        // The picture size is the phone's choice in Basic mode.
        if (ui.basic && ui.controlReady) FullControlButton(controller, fullReady, onSetup)
        if (!ui.basic) qualities.forEach { (name, size) ->
            val selected = ui.maxSize == size
            Text(
                stringResource(name),
                color = if (selected) PmColors.OnIris else PmColors.TextMuted,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                modifier = Modifier.clip(CircleShape)
                    .background(if (selected) PmColors.Iris else PmColors.Bg)
                    .clickable { controller.setScreenSize(size) }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
        OutlineButton(stringResource(Res.string.phone_stop), onClick = controller::closeScreen, height = 36.dp, icon = PmIcons.Stop, contentColor = PmColors.Danger, borderColor = PmColors.DangerLine)
    }
    }
}

@Composable
private fun Waiting(title: String, body: String, onCancel: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
        CircularProgressIndicator(color = PmColors.Iris, strokeWidth = 3.dp, modifier = Modifier.size(40.dp))
        Text(title, color = PmColors.Text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Text(body, color = PmColors.TextMuted, fontSize = 13.sp, textAlign = TextAlign.Center)
        OutlineButton(stringResource(Res.string.common_cancel), onClick = onCancel, height = 40.dp)
    }
}

@Composable
private fun Message(title: String, body: String, primary: Pair<String, () -> Unit>, onClose: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
        Text(title, color = PmColors.Text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Text(body, color = PmColors.TextMuted, fontSize = 13.sp, textAlign = TextAlign.Center)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlineButton(stringResource(Res.string.common_close), onClick = onClose, height = 40.dp)
            AccentButton(primary.first, onClick = primary.second, height = 40.dp, container = PmColors.Iris, content = PmColors.OnIris)
        }
    }
}

/** How to turn on USB or Wireless debugging, the one-time step that full control needs. */
@Composable
private fun SetupView(ui: ScreenUi, state: DesktopState, controller: DesktopController, error: String? = null, onBack: (() -> Unit)? = null) {
    val usb = state.usb
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(stringResource(Res.string.phone_setup_phone_control), color = PmColors.Text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        Text(
            stringResource(Res.string.phone_setup_intro, ui.phoneName),
            color = PmColors.TextMuted,
            fontSize = 13.sp,
        )
        error?.let { Banner(it, PmColors.Danger) }
        if (!usb.adbFound) {
            SetupCard(stringResource(Res.string.phone_install_android_tools), stringResource(Res.string.phone_adb_needed)) {
                AccentButton(if (usb.installing) stringResource(Res.string.phone_installing) else stringResource(Res.string.common_install), onClick = controller::installAdb, enabled = !usb.installing, height = 38.dp)
                usb.error?.let { Text(it, color = PmColors.Danger, fontSize = 12.sp) }
            }
        }
        SetupCard(
            stringResource(Res.string.phone_usb_cable),
            stringResource(Res.string.phone_usb_steps),
        ) {
            val devices = usb.devices
            if (devices.isEmpty()) {
                Text(stringResource(Res.string.phone_no_usb_phone), color = PmColors.TextFaint, fontSize = 12.sp)
            } else {
                devices.forEach { d ->
                    val (text, color) = when (d.state) {
                        UsbDevice.State.Ready -> stringResource(Res.string.common_ready) to PmColors.Accent
                        UsbDevice.State.Unauthorized -> stringResource(Res.string.phone_tap_allow) to PmColors.Warn
                        UsbDevice.State.Offline -> stringResource(Res.string.phone_offline) to PmColors.TextFaint
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(if (d.wireless) PmIcons.Wifi else PmIcons.Usb, contentDescription = null, tint = PmColors.TextMuted, modifier = Modifier.size(16.dp))
                        Text(d.model.ifEmpty { d.serial }, color = PmColors.Text, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Text(text, color = color, fontSize = 12.sp)
                    }
                }
            }
        }
        WirelessSetup(state, controller)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlineButton(if (onBack != null) stringResource(Res.string.common_back) else stringResource(Res.string.common_close), onClick = onBack ?: controller::closeScreen, height = 40.dp)
            if (onBack == null) AccentButton(stringResource(Res.string.phone_try_again), onClick = controller::retryScreen, height = 40.dp, container = PmColors.Iris, content = PmColors.OnIris)
        }
    }
}

/** Wireless debugging: pair by QR code, or with the address and code the phone shows. No cable at any point. */
@Composable
internal fun WirelessSetup(state: DesktopState, controller: DesktopController) {
    val usb = state.usb
    var typed by remember { mutableStateOf(false) }
    var pairAddress by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    val wireless = usb.devices.firstOrNull { it.wireless && it.state == UsbDevice.State.Ready }
    if (usb.adbFound && !typed && wireless == null) {
        DisposableEffect(Unit) {
            controller.startQrPairing()
            onDispose { controller.stopQrPairing() }
        }
    }
    SetupCard(
        stringResource(Res.string.phone_wifi_setup_title),
        stringResource(if (typed) Res.string.phone_wifi_steps_code else Res.string.phone_wifi_steps_qr),
    ) {
        when {
            wireless != null -> Text(stringResource(Res.string.phone_wifi_connected, wireless.model.ifEmpty { stringResource(Res.string.desktop_android_device) }), color = PmColors.Accent, fontSize = 13.sp)
            !usb.adbFound -> Text(stringResource(Res.string.phone_install_tools_first), color = PmColors.TextFaint, fontSize = 12.sp)
            typed -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Field(pairAddress, { pairAddress = it }, stringResource(Res.string.phone_address_example), Modifier.weight(1.6f))
                Field(code, { code = it.filter(Char::isDigit).take(6) }, stringResource(Res.string.phone_code_placeholder), Modifier.weight(1f))
                AccentButton(
                    if (state.pairing) stringResource(Res.string.phone_pairing) else stringResource(Res.string.phone_pair),
                    onClick = { controller.pairWireless(pairAddress, code, "") },
                    enabled = !state.pairing && ':' in pairAddress && code.length == 6,
                    height = 38.dp,
                )
            }
            state.pairingQr != null -> Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                QrCode(state.pairingQr, 190.dp, label = stringResource(Res.string.phone_qr_label))
            }
            state.paired -> Text(stringResource(Res.string.phone_paired_waiting), color = PmColors.Accent, fontSize = 13.sp)
        }
        state.pairingError?.let { Text(it, color = PmColors.Danger, fontSize = 12.sp) }
        if (usb.adbFound && wireless == null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlineButton(if (typed) stringResource(Res.string.phone_use_qr) else stringResource(Res.string.phone_type_code), onClick = { typed = !typed }, height = 34.dp)
                if (!typed && state.pairingQr == null) OutlineButton(stringResource(Res.string.phone_new_qr), onClick = controller::startQrPairing, height = 34.dp)
            }
        }
    }
}

@Composable
private fun SetupCard(title: String, body: String, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(PmRadius.Tile)).background(PmColors.Surface)
            .border(1.dp, PmColors.Border, RoundedCornerShape(PmRadius.Tile)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, color = PmColors.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text(body, color = PmColors.TextMuted, fontSize = 12.sp, lineHeight = 18.sp)
        content()
    }
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier) {
    Box(
        modifier.height(38.dp).clip(RoundedCornerShape(PmRadius.Control)).background(PmColors.Bg)
            .border(1.dp, PmColors.BorderStrong, RoundedCornerShape(PmRadius.Control)).padding(horizontal = 10.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) Text(placeholder, color = PmColors.TextFaint, fontSize = 13.sp)
        BasicTextField(
            value,
            onChange,
            singleLine = true,
            textStyle = TextStyle(color = PmColors.Text, fontSize = 13.sp),
            cursorBrush = SolidColor(PmColors.Iris),
            modifier = Modifier.fillMaxWidth().widthIn(min = 40.dp),
        )
    }
}
