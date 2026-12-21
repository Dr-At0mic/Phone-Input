package app.phoneinput.android.ui

import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.os.Build
import android.view.Surface
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import app.phoneinput.android.AppSettings
import app.phoneinput.android.Host
import app.phoneinput.android.screen.PcScreenClient
import app.phoneinput.android.stream.StreamController
import app.phoneinput.android.stream.StreamUiState
import app.phoneinput.protocol.ControlMsg
import app.phoneinput.protocol.Keys
import app.phoneinput.ui.components.OutlineButton
import app.phoneinput.ui.icons.PmIcons
import app.phoneinput.ui.theme.PmColors
import app.phoneinput.ui.theme.PmMono
import app.phoneinput.ui.theme.PmRadius
import app.phoneinput.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * The computer's screen on the phone, full screen in landscape. Touch mode: tap where you want to
 * click; touchpad mode: move a pointer like on a laptop's touchpad. Both can zoom ([ViewerInput]);
 * [GestureGuide] lists the gestures.
 */
@Composable
fun PcViewerScreen(host: Host, deviceName: String, stream: StreamUiState, onSpeaker: (Boolean) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val client = remember(host) { PcScreenClient(host, deviceName, context) }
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
internal fun Immersive() {
    val activity = LocalActivity.current ?: return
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
            Text(stringResource(Res.string.viewer_connecting), color = PmColors.Text, fontSize = 18.sp)
        } else {
            Text(stringResource(Res.string.viewer_allow_on_computer), color = PmColors.Text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Text(
                stringResource(Res.string.viewer_approval_explanation),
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
        OutlineButton(stringResource(Res.string.common_cancel), onClick = onClose, height = 44.dp)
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
        OutlineButton(stringResource(Res.string.common_close), onClick = onClose, height = 44.dp)
    }
}

@Composable
private fun Live(client: PcScreenClient, st: PcScreenClient.UiState, stream: StreamUiState, onSpeaker: (Boolean) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val settings = remember { AppSettings.get(context) }
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val input = remember(client) { ViewerInput(client, settings, scope, density.density) }
    var railOpen by remember { mutableStateOf(true) }
    var keyboard by remember { mutableStateOf(false) }
    var wheel by remember { mutableStateOf(false) }
    var guide by remember { mutableStateOf(!settings.pcGuideSeen.value) }
    val control = rememberUpdatedState(st.control)
    LaunchedEffect(st.display) { input.resetZoom() }
    UnbufferedTouches()

    Row(Modifier.fillMaxSize()) {
        AnimatedVisibility(railOpen) {
            Column(
                Modifier.fillMaxHeight().width(60.dp).background(PmColors.Surface).padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                    RailButton(PmIcons.Close, stringResource(Res.string.common_close), onClick = onClose)
                    val touch = input.mode == ViewerMode.Touch
                    RailButton(if (touch) PmIcons.Mouse else PmIcons.Crosshair, if (touch) stringResource(Res.string.viewer_touchpad_mode) else stringResource(Res.string.viewer_touch_mode), enabled = st.control) {
                        input.mode = if (touch) ViewerMode.Touchpad else ViewerMode.Touch
                    }
                    RailButton(PmIcons.Keyboard, stringResource(Res.string.common_keyboard), selected = keyboard, enabled = st.control) { keyboard = !keyboard }
                    RailButton(PmIcons.ScrollWheel, stringResource(Res.string.common_scroll_wheel), selected = wheel, enabled = st.control) { wheel = !wheel }
                    RailButton(PmIcons.RightClick, stringResource(Res.string.viewer_right_click_next_tap), selected = input.rightNext, enabled = st.control) { input.rightNext = !input.rightNext }
                    RailButton(PmIcons.Help, stringResource(Res.string.viewer_how_to_use)) { guide = true }
                    RailButton(PmIcons.Speaker, if (stream.speaker) stringResource(Res.string.viewer_computer_sound_off) else stringResource(Res.string.viewer_computer_sound_on), selected = stream.speaker) { onSpeaker(!stream.speaker) }
                    if (st.displays.size > 1) {
                        RailButton(PmIcons.Monitor, stringResource(Res.string.viewer_next_display)) { client.send(ControlMsg.SelectDisplay((st.display + 1) % st.displays.size)) }
                    }
                }
                RailButton(PmIcons.ChevronLeft, stringResource(Res.string.viewer_hide_buttons)) { railOpen = false }
            }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight().clipToBounds()) {
            val boxW = with(density) { maxWidth.toPx() }
            val boxH = with(density) { maxHeight.toPx() }
            LaunchedEffect(boxW, boxH, st.videoWidth, st.videoHeight) {
                if (st.videoWidth > 0) input.resize(boxW, boxH, st.videoWidth, st.videoHeight)
            }
            Box(Modifier.fillMaxSize().pointerInput(input) { input.gestures(this) { control.value } }) {
                val view = input.view
                AndroidView(
                    factory = { ctx ->
                        // A TextureView, so zooming only changes its transform and stays smooth.
                        TextureView(ctx).apply {
                            isOpaque = false
                            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                private var surface: Surface? = null
                                override fun onSurfaceTextureAvailable(t: SurfaceTexture, w: Int, h: Int) {
                                    surface = Surface(t).also(client::setSurface)
                                }
                                override fun onSurfaceTextureSizeChanged(t: SurfaceTexture, w: Int, h: Int) = Unit
                                override fun onSurfaceTextureUpdated(t: SurfaceTexture) = Unit
                                override fun onSurfaceTextureDestroyed(t: SurfaceTexture): Boolean {
                                    client.setSurface(null)
                                    surface?.release()
                                    surface = null
                                    return true
                                }
                            }
                        }
                    },
                    update = { tv ->
                        // The picture is stretched over the whole view; scale it back and move the visible part into place.
                        tv.setTransform(
                            Matrix().apply {
                                setScale(view.videoW * view.scale / view.boxW, view.videoH * view.scale / view.boxH)
                                postTranslate(view.toBoxX(0f), view.toBoxY(0f))
                            },
                        )
                        tv.invalidate()
                    },
                    modifier = Modifier.fillMaxSize(),
                )
                Canvas(Modifier.fillMaxSize()) {
                    val v = input.view
                    if (wheel && st.control) {
                        val t = input.wheelTarget()
                        val c = Offset(v.toBoxX(t.x), v.toBoxY(t.y))
                        drawCircle(Color.Black.copy(alpha = 0.5f), 15.dp.toPx(), c, style = Stroke(4.dp.toPx()))
                        drawCircle(PmColors.Iris, 15.dp.toPx(), c, style = Stroke(2.dp.toPx()))
                    }
                    if (input.mode == ViewerMode.Touchpad) {
                        val c = Offset(v.toBoxX(input.cursor.x), v.toBoxY(input.cursor.y))
                        drawCircle(PmColors.Iris, 6.dp.toPx(), c)
                        drawCircle(Color.White, 6.dp.toPx(), c, style = Stroke(2.dp.toPx()))
                    }
                    if (input.selecting) drawRect(Color.Black.copy(alpha = 0.35f))
                    input.selection?.let { r ->
                        drawRect(PmColors.Iris.copy(alpha = 0.25f), r.topLeft, r.size)
                        drawRect(PmColors.Iris, r.topLeft, r.size, style = Stroke(2.dp.toPx()))
                    }
                }
            }
            if (!railOpen) {
                Box(
                    Modifier.align(Alignment.CenterStart).size(28.dp, 64.dp).clip(RoundedCornerShape(topEnd = 14.dp, bottomEnd = 14.dp))
                        .background(PmColors.Surface.copy(alpha = 0.85f)).clickable(role = Role.Button, onClickLabel = stringResource(Res.string.viewer_show_buttons)) { railOpen = true },
                    contentAlignment = Alignment.Center,
                ) { Icon(PmIcons.Chevron, contentDescription = stringResource(Res.string.viewer_show_buttons), tint = PmColors.Text, modifier = Modifier.size(18.dp)) }
            }
            val hint = when {
                input.selecting -> stringResource(Res.string.viewer_hint_draw_zoom_box)
                input.rightNext -> stringResource(Res.string.viewer_hint_next_right_click)
                st.paused -> stringResource(Res.string.viewer_hint_paused)
                !st.control -> stringResource(Res.string.common_view_only)
                else -> null
            }
            if (hint != null) {
                Text(
                    hint,
                    color = PmColors.Text,
                    fontSize = 12.sp,
                    modifier = Modifier.align(Alignment.TopCenter).padding(8.dp).clip(CircleShape)
                        .background(PmColors.Surface.copy(alpha = 0.92f)).padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
            MiniMap(input, Modifier.align(Alignment.BottomStart).padding(12.dp))
            ZoomPanel(input, Modifier.align(Alignment.CenterEnd).padding(end = 4.dp))
            if (wheel && st.control) FloatingWheel(input, settings, boxW, boxH) { wheel = false }
            if (keyboard) HiddenKeyboard(client) { keyboard = false }
        }
    }
    if (guide) {
        GestureGuide(input.mode) {
            guide = false
            settings.pcGuideSeen.set(true)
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
        Modifier.size(52.dp, 43.dp).clip(RoundedCornerShape(PmRadius.Control))
            .background(if (selected) PmColors.IrisBg else Color.Transparent)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = if (!enabled) PmColors.TextFaint else if (selected) PmColors.Iris else PmColors.Text, modifier = Modifier.size(22.dp))
    }
}
