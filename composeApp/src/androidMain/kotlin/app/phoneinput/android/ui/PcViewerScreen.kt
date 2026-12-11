package app.phoneinput.android.ui

import android.app.Activity
import android.content.pm.ActivityInfo
import android.os.Build
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import app.phoneinput.android.Host
import app.phoneinput.android.screen.PcScreenClient
import app.phoneinput.android.stream.StreamController
import app.phoneinput.android.stream.StreamUiState
import app.phoneinput.protocol.ControlMsg
import app.phoneinput.protocol.Keys
import app.phoneinput.protocol.MouseButton
import app.phoneinput.protocol.ScreenWire
import app.phoneinput.ui.components.OutlineButton
import app.phoneinput.ui.icons.PmIcons
import app.phoneinput.ui.theme.PmColors
import app.phoneinput.ui.theme.PmMono
import app.phoneinput.ui.theme.PmRadius
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * The computer's screen on the phone, full screen in landscape. Touch mode: tap where you want to
 * click, drag to drag, hold for a right click, two fingers to scroll. Touchpad mode: move a pointer
 * like on a laptop's touchpad.
 */
@Composable
fun PcViewerScreen(host: Host, deviceName: String, stream: StreamUiState, onSpeaker: (Boolean) -> Unit, onClose: () -> Unit) {
    val client = remember(host) { PcScreenClient(host, deviceName) }
    DisposableEffect(client) {
        client.start()
        onDispose { client.close() }
    }
    val st by client.state.collectAsState()
    BackHandler(onBack = onClose)
    Immersive()

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        when (st.stage) {
            PcScreenClient.Stage.Connecting, PcScreenClient.Stage.Waiting -> Waiting(st, host, onClose)
            PcScreenClient.Stage.Ended -> Ended(st.message, onClose)
            PcScreenClient.Stage.Live -> Live(client, st, stream, onSpeaker, onClose)
        }
    }
}

/** Landscape, no status or navigation bars, while the viewer is open. */
@Composable
private fun Immersive() {
    val activity = LocalContext.current as? Activity ?: return
    DisposableEffect(activity) {
        val before = activity.requestedOrientation
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            controller.show(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation = before
        }
    }
}

@Composable
private fun Waiting(st: PcScreenClient.UiState, host: Host, onClose: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
    ) {
        CircularProgressIndicator(color = PmColors.Iris, strokeWidth = 3.dp, modifier = Modifier.size(36.dp))
        if (st.stage == PcScreenClient.Stage.Connecting) {
            Text("Connecting to the computer…", color = PmColors.Text, fontSize = 18.sp)
        } else {
            Text("Allow on the computer", color = PmColors.Text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Text(
                "PhoneInput on the computer asks whether this phone may see its screen. Allow only if it shows this code:",
                color = PmColors.TextMuted,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 460.dp),
            )
            Text(
                st.code.chunked(3).joinToString(" "),
                color = PmColors.Text,
                fontFamily = PmMono,
                fontSize = 34.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(PmRadius.Tile)).background(PmColors.IrisBg)
                    .border(1.dp, PmColors.IrisLine, RoundedCornerShape(PmRadius.Tile)).padding(horizontal = 20.dp, vertical = 10.dp),
            )
        }
        OutlineButton("Cancel", onClick = onClose, height = 44.dp)
    }
}

@Composable
private fun Ended(message: String, onClose: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
    ) {
        Icon(PmIcons.Monitor, contentDescription = null, tint = PmColors.TextMuted, modifier = Modifier.size(36.dp))
        Text(message, color = PmColors.Text, fontSize = 16.sp, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 480.dp))
        OutlineButton("Close", onClick = onClose, height = 44.dp)
    }
}

private enum class Mode { Touch, Touchpad }

@Composable
private fun Live(client: PcScreenClient, st: PcScreenClient.UiState, stream: StreamUiState, onSpeaker: (Boolean) -> Unit, onClose: () -> Unit) {
    var mode by remember { mutableStateOf(Mode.Touch) }
    var railOpen by remember { mutableStateOf(true) }
    var keyboard by remember { mutableStateOf(false) }
    var rightNext by remember { mutableStateOf(false) }
    // Touchpad pointer, in video pixels.
    var cursor by remember { mutableStateOf(Offset(st.videoWidth / 2f, st.videoHeight / 2f)) }

    Row(Modifier.fillMaxSize()) {
        AnimatedVisibility(railOpen) {
            Column(
                Modifier.fillMaxHeight().width(64.dp).background(PmColors.Surface).padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                RailButton(PmIcons.Close, "Close", onClick = onClose)
                RailButton(if (mode == Mode.Touch) PmIcons.Crosshair else PmIcons.Mouse, if (mode == Mode.Touch) "Touchpad mode" else "Touch mode", enabled = st.control) {
                    mode = if (mode == Mode.Touch) Mode.Touchpad else Mode.Touch
                }
                RailButton(PmIcons.Keyboard, "Keyboard", selected = keyboard, enabled = st.control) { keyboard = !keyboard }
                RailButton(PmIcons.Mouse, "Right click next tap", selected = rightNext, enabled = st.control) { rightNext = !rightNext }
                if (st.displays.size > 1) {
                    RailButton(PmIcons.Monitor, "Next display") { client.send(ControlMsg.SelectDisplay((st.display + 1) % st.displays.size)) }
                }
                RailButton(PmIcons.Speaker, if (stream.speaker) "Computer sound off" else "Computer sound on", selected = stream.speaker) { onSpeaker(!stream.speaker) }
                androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                RailButton(PmIcons.ChevronLeft, "Hide buttons") { railOpen = false }
            }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
            val vw = st.videoWidth.coerceAtLeast(1)
            val vh = st.videoHeight.coerceAtLeast(1)
            val density = LocalDensity.current
            val boxW = with(density) { maxWidth.toPx() }
            val boxH = with(density) { maxHeight.toPx() }
            val scale = minOf(boxW / vw, boxH / vh)
            val picW = vw * scale
            val picH = vh * scale
            Box(
                Modifier.size(with(density) { picW.toDp() }, with(density) { picH.toDp() })
                    .pointerInput(mode, st.control, vw, vh, scale, rightNext) {
                        if (!st.control) return@pointerInput
                        if (mode == Mode.Touch) {
                            touchGestures(client, vw, vh, scale, rightNext) { rightNext = false }
                        } else {
                            touchpadGestures(client, vw, vh, { cursor }, { cursor = it }, rightNext) { rightNext = false }
                        }
                    },
            ) {
                AndroidView(
                    factory = { ctx ->
                        SurfaceView(ctx).apply {
                            holder.addCallback(object : SurfaceHolder.Callback {
                                override fun surfaceCreated(h: SurfaceHolder) = client.setSurface(h.surface)
                                override fun surfaceChanged(h: SurfaceHolder, f: Int, w: Int, hh: Int) = Unit
                                override fun surfaceDestroyed(h: SurfaceHolder) = client.setSurface(null)
                            })
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
                if (mode == Mode.Touchpad) {
                    Box(
                        Modifier.offset { IntOffset((cursor.x * scale).roundToInt() - 6, (cursor.y * scale).roundToInt() - 6) }
                            .size(12.dp).clip(CircleShape).background(PmColors.Iris).border(2.dp, Color.White, CircleShape),
                    )
                }
            }
            if (!railOpen) {
                Box(
                    Modifier.align(Alignment.CenterStart).size(28.dp, 64.dp).clip(RoundedCornerShape(topEnd = 14.dp, bottomEnd = 14.dp))
                        .background(PmColors.Surface.copy(alpha = 0.85f)).clickable(role = Role.Button, onClickLabel = "Show buttons") { railOpen = true },
                    contentAlignment = Alignment.Center,
                ) { Icon(PmIcons.Next, contentDescription = "Show buttons", tint = PmColors.Text, modifier = Modifier.size(16.dp)) }
            }
            if (st.paused || !st.control) {
                Text(
                    if (st.paused) "Paused on the computer" else "View only",
                    color = PmColors.Text,
                    fontSize = 12.sp,
                    modifier = Modifier.align(Alignment.TopCenter).padding(8.dp).clip(CircleShape)
                        .background(PmColors.Surface.copy(alpha = 0.85f)).padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
            if (keyboard) HiddenKeyboard(client) { keyboard = false }
        }
    }
}

/** Touch mode: tap = click, drag = drag, hold = right click, two fingers = scroll. */
private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.touchGestures(
    client: PcScreenClient,
    vw: Int,
    vh: Int,
    scale: Float,
    rightNext: Boolean,
    onRightUsed: () -> Unit,
) {
    fun vx(p: Offset) = (p.x / scale).roundToInt().coerceIn(0, vw - 1)
    fun vy(p: Offset) = (p.y / scale).roundToInt().coerceIn(0, vh - 1)
    awaitEachGesture {
        val down = awaitFirstDown()
        val start = down.position
        val startTime = down.uptimeMillis
        var dragging = false
        var scrolled = false
        var last = start
        var twoLast: Float? = null
        while (true) {
            val e = awaitPointerEvent()
            val pressed = e.changes.filter { it.pressed }
            if (pressed.size >= 2) {
                // Two fingers: scroll by the average vertical movement.
                val y = pressed.map { it.position.y }.average().toFloat()
                twoLast?.let { prev ->
                    val dy = y - prev
                    if (abs(dy) > 1f) {
                        scrolled = true
                        client.send(ControlMsg.Scroll(vx(pressed[0].position), vy(pressed[0].position), vw, vh, 0f, dy / (40f * density)))
                    }
                }
                twoLast = y
                if (dragging) {
                    client.send(ControlMsg.Touch(ScreenWire.TOUCH_UP, vx(last), vy(last), vw, vh))
                    dragging = false
                }
                e.changes.forEach { it.consume() }
                continue
            }
            val c = e.changes.firstOrNull { it.id == down.id } ?: e.changes.first()
            if (!c.pressed) {
                if (dragging) {
                    client.send(ControlMsg.Touch(ScreenWire.TOUCH_UP, vx(c.position), vy(c.position), vw, vh))
                } else if (!scrolled) {
                    val held = c.uptimeMillis - startTime >= 500
                    val button = if (held || rightNext) MouseButton.RIGHT else MouseButton.LEFT
                    if (rightNext) onRightUsed()
                    client.send(ControlMsg.Click(vx(start), vy(start), vw, vh, button))
                }
                break
            }
            if (!dragging && !scrolled && hypot(c.position.x - start.x, c.position.y - start.y) > viewConfiguration.touchSlop) {
                dragging = true
                client.send(ControlMsg.Touch(ScreenWire.TOUCH_DOWN, vx(start), vy(start), vw, vh))
            }
            if (dragging && c.positionChange() != Offset.Zero) {
                client.send(ControlMsg.Touch(ScreenWire.TOUCH_MOVE, vx(c.position), vy(c.position), vw, vh))
            }
            last = c.position
            c.consume()
        }
    }
}

/** Touchpad mode: drag moves the pointer, tap clicks where it is, two fingers scroll. */
private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.touchpadGestures(
    client: PcScreenClient,
    vw: Int,
    vh: Int,
    cursor: () -> Offset,
    setCursor: (Offset) -> Unit,
    rightNext: Boolean,
    onRightUsed: () -> Unit,
) {
    awaitEachGesture {
        val down = awaitFirstDown()
        val startTime = down.uptimeMillis
        var moved = 0f
        var fingers = 1
        var twoLast: Float? = null
        while (true) {
            val e = awaitPointerEvent()
            val pressed = e.changes.filter { it.pressed }
            fingers = maxOf(fingers, pressed.size)
            if (pressed.size >= 2) {
                val y = pressed.map { it.position.y }.average().toFloat()
                twoLast?.let { prev ->
                    val dy = y - prev
                    if (abs(dy) > 1f) {
                        moved += abs(dy)
                        val c = cursor()
                        client.send(ControlMsg.Scroll(c.x.roundToInt(), c.y.roundToInt(), vw, vh, 0f, dy / (40f * density)))
                    }
                }
                twoLast = y
                e.changes.forEach { it.consume() }
                continue
            }
            val ch = e.changes.firstOrNull() ?: continue
            if (pressed.isEmpty()) {
                if (moved < viewConfiguration.touchSlop && ch.uptimeMillis - startTime < 300) {
                    val c = cursor()
                    val button = if (fingers >= 2 || rightNext) MouseButton.RIGHT else MouseButton.LEFT
                    if (rightNext) onRightUsed()
                    client.send(ControlMsg.Click(c.x.roundToInt(), c.y.roundToInt(), vw, vh, button))
                }
                break
            }
            val d = ch.positionChange()
            if (d != Offset.Zero && fingers == 1) {
                moved += abs(d.x) + abs(d.y)
                val speed = 1.6f
                val n = Offset((cursor().x + d.x * speed).coerceIn(0f, vw - 1f), (cursor().y + d.y * speed).coerceIn(0f, vh - 1f))
                setCursor(n)
                client.send(ControlMsg.Touch(ScreenWire.TOUCH_HOVER, n.x.roundToInt(), n.y.roundToInt(), vw, vh))
            }
            ch.consume()
        }
    }
}

/** The phone's keyboard, typing on the computer. Backspace and Enter go as keys. */
@Composable
private fun HiddenKeyboard(client: PcScreenClient, onDone: () -> Unit) {
    val sentinel = "  "
    var value by remember { mutableStateOf(TextFieldValue(sentinel, TextRange(sentinel.length))) }
    val focus = remember { FocusRequester() }
    val ime = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        focus.requestFocus()
        ime?.show()
    }
    BasicTextField(
        value = value,
        onValueChange = { v ->
            val t = v.text
            when {
                t.length < sentinel.length -> repeat(sentinel.length - t.length) { client.send(ControlMsg.Tap(Keys.BACKSPACE, 0)) }
                t.startsWith(sentinel) && t.length > sentinel.length -> {
                    val typed = t.substring(sentinel.length)
                    typed.split('\n').forEachIndexed { i, part ->
                        if (i > 0) client.send(ControlMsg.Tap(Keys.ENTER, 0))
                        if (part.isNotEmpty()) client.send(ControlMsg.Text(part))
                    }
                }
            }
            value = TextFieldValue(sentinel, TextRange(sentinel.length))
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Send, autoCorrectEnabled = false),
        keyboardActions = KeyboardActions(onSend = { client.send(ControlMsg.Tap(Keys.ENTER, 0)) }),
        textStyle = TextStyle(color = Color.Transparent, fontSize = 1.sp),
        modifier = Modifier.size(1.dp).focusRequester(focus),
    )
    DisposableEffect(Unit) { onDispose { ime?.hide() } }
}

@Composable
private fun RailButton(icon: ImageVector, label: String, selected: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(RoundedCornerShape(PmRadius.Control))
            .background(if (selected) PmColors.IrisBg else Color.Transparent)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = if (!enabled) PmColors.TextFaint else if (selected) PmColors.Iris else PmColors.Text, modifier = Modifier.size(22.dp))
    }
}
