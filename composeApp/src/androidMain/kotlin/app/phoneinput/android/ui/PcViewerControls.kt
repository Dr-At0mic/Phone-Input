package app.phoneinput.android.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.phoneinput.android.AppSettings
import app.phoneinput.screen.Viewport
import app.phoneinput.ui.components.AccentButton
import app.phoneinput.ui.icons.PmIcons
import app.phoneinput.ui.theme.PmColors
import app.phoneinput.ui.theme.PmRadius
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private val PanelShape = RoundedCornerShape(16.dp)

/** A floating panel over the picture; touches on it never reach the computer. */
private fun Modifier.panel(): Modifier = clip(PanelShape).background(PmColors.Surface.copy(alpha = 0.92f)).border(1.dp, PmColors.BorderStrong, PanelShape)
    .pointerInput(Unit) { awaitEachGesture { awaitFirstDown() } }

@Composable
private fun PanelButton(icon: ImageVector, label: String, selected: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(RoundedCornerShape(PmRadius.Control)).background(if (selected) PmColors.Iris else Color.Transparent)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = if (!enabled) PmColors.TextFaint else if (selected) PmColors.OnIris else PmColors.Text, modifier = Modifier.size(22.dp))
    }
}

/** Zoom in and out, the zoom level (tap: the whole screen again), and zooming into a marked area. */
@Composable
internal fun ZoomPanel(input: ViewerInput, modifier: Modifier = Modifier) {
    val v = input.view
    Column(modifier.panel(), horizontalAlignment = Alignment.CenterHorizontally) {
        PanelButton(PmIcons.ZoomIn, "Zoom in", enabled = v.zoom < Viewport.MAX_ZOOM - 0.01f) { input.zoomBy(1.5f) }
        Box(
            Modifier.size(44.dp, 32.dp).clickable(enabled = v.zoomed, role = Role.Button, onClickLabel = "Show the whole screen") { input.resetZoom() },
            contentAlignment = Alignment.Center,
        ) {
            val tenths = (v.zoom * 10).roundToInt()
            Text(if (v.zoomed) "${tenths / 10}.${tenths % 10}×" else "1×", color = if (v.zoomed) PmColors.Iris else PmColors.TextMuted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        PanelButton(PmIcons.ZoomOut, "Zoom out", enabled = v.zoomed) { input.zoomBy(1 / 1.5f) }
        PanelButton(PmIcons.ZoomArea, "Zoom into an area", selected = input.selecting) { input.selecting = !input.selecting }
    }
}

/** The whole screen in small with the visible part marked; drag on it to look elsewhere. Hides after a while. */
@Composable
internal fun MiniMap(input: ViewerInput, modifier: Modifier = Modifier) {
    val v = input.view
    var recent by remember { mutableStateOf(false) }
    LaunchedEffect(v) {
        if (v.zoomed) {
            recent = true
            delay(3_500)
        }
        recent = false
    }
    AnimatedVisibility(v.zoomed && recent, modifier, enter = fadeIn(), exit = fadeOut()) {
        val w = 132.dp
        Canvas(
            Modifier.size(w, w * (v.videoH / v.videoW).coerceIn(0.2f, 1f)).clip(RoundedCornerShape(8.dp))
                .background(PmColors.Surface.copy(alpha = 0.8f)).border(1.dp, PmColors.BorderStrong, RoundedCornerShape(8.dp))
                .semantics { contentDescription = "Overview of the computer's screen" }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        var p = awaitFirstDown().position
                        while (true) {
                            input.centerOn(p.x / size.width * input.view.videoW, p.y / size.height * input.view.videoH)
                            val c = awaitPointerEvent().changes.first()
                            c.consume()
                            if (!c.pressed) break
                            p = c.position
                        }
                    }
                },
        ) {
            val kx = size.width / v.videoW
            val ky = size.height / v.videoH
            val topLeft = Offset((v.centerX - v.visibleW / 2) * kx, (v.centerY - v.visibleH / 2) * ky)
            val s = Size(v.visibleW * kx, v.visibleH * ky)
            drawRect(PmColors.Iris.copy(alpha = 0.3f), topLeft, s)
            drawRect(PmColors.Iris, topLeft, s, style = Stroke(2.dp.toPx()))
        }
    }
}

/**
 * The mouse wheel as a small panel: turn it with one finger to scroll, drag it by its grip to
 * wherever it's comfortable, close it when done. It scrolls at the ring ([ViewerInput.wheelTarget]).
 */
@Composable
internal fun FloatingWheel(input: ViewerInput, settings: AppSettings, boxW: Float, boxH: Float, onClose: () -> Unit) {
    val density = LocalDensity.current
    // Saved as fractions, so it stays in place when the buttons are hidden or the size changes.
    var fx by rememberSaveable { mutableStateOf(0.86f) }
    var fy by rememberSaveable { mutableStateOf(0.5f) }
    val roomX = (boxW - with(density) { 88.dp.toPx() }).coerceAtLeast(1f)
    val roomY = (boxH - with(density) { 236.dp.toPx() }).coerceAtLeast(1f)
    Column(
        Modifier.offset { IntOffset((fx * roomX).roundToInt(), (fy * roomY).roundToInt()) }.width(88.dp).panel(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row {
            Box(
                Modifier.size(44.dp).semantics { contentDescription = "Move the scroll wheel" }
                    .pointerInput(roomX, roomY) {
                        detectDragGestures { c, d ->
                            c.consume()
                            fx = (fx + d.x / roomX).coerceIn(0f, 1f)
                            fy = (fy + d.y / roomY).coerceIn(0f, 1f)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) { Icon(PmIcons.Move, contentDescription = null, tint = PmColors.TextMuted, modifier = Modifier.size(20.dp)) }
            PanelButton(PmIcons.Close, "Close the scroll wheel", onClick = onClose)
        }
        ScrollStrip(
            settings,
            Modifier.padding(start = 10.dp, end = 10.dp, bottom = 12.dp).size(68.dp, 180.dp),
            onScroll = { dy -> input.scroll(input.wheelTarget(), 0f, dy / WHEEL_NOTCH_DP, smooth = true) },
            onMiddleClick = {},
        )
    }
}

private data class Tip(val icon: ImageVector, val what: String, val how: String)

private fun tips(mode: ViewerMode): List<Tip> = buildList {
    if (mode == ViewerMode.Touch) {
        add(Tip(PmIcons.Crosshair, "Click", "Tap. Tap twice for a double click"))
        add(Tip(PmIcons.RightClick, "Right click", "Touch and hold"))
        add(Tip(PmIcons.Move, "Drag or select", "Move one finger"))
    } else {
        add(Tip(PmIcons.Mouse, "Move the pointer", "Slide one finger anywhere"))
        add(Tip(PmIcons.Crosshair, "Click", "Tap. Tap with two fingers for a right click"))
        add(Tip(PmIcons.Move, "Drag or select", "Tap, then touch again and move"))
    }
    add(Tip(PmIcons.Swap, "Scroll", "Slide two fingers, in any direction. Flick to keep going"))
    add(Tip(PmIcons.ScrollWheel, "Scroll with one finger", "Open the wheel, place it by its grip, close it with ×"))
    add(Tip(PmIcons.ZoomIn, "Zoom", "Pinch with two fingers, or use the + and − buttons"))
    add(Tip(PmIcons.ZoomArea, "Zoom into one part", "Tap the area button, then draw a box around it"))
    add(Tip(PmIcons.Expand, "Look around while zoomed", "Slide three fingers, or drag on the small map"))
}

/** How to use the computer from here; shown the first time and from the ? button. */
@Composable
internal fun GestureGuide(mode: ViewerMode, onClose: () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)).clickable(onClickLabel = "Close", onClick = onClose).padding(12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 640.dp).clip(RoundedCornerShape(PmRadius.Tile)).background(PmColors.Surface)
                .border(1.dp, PmColors.BorderStrong, RoundedCornerShape(PmRadius.Tile))
                .pointerInput(Unit) { awaitEachGesture { awaitFirstDown().consume() } }
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("How to use the computer here", color = PmColors.Text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (mode == ViewerMode.Touch) "Touch mode. For a pointer, switch to touchpad mode." else "Touchpad mode. To tap things directly, switch to touch mode.",
                        color = PmColors.TextMuted,
                        fontSize = 12.sp,
                    )
                }
                AccentButton("Got it", onClick = onClose, height = 40.dp, container = PmColors.Iris, content = PmColors.OnIris)
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                tips(mode).chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        row.forEach { t ->
                            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(t.icon, contentDescription = null, tint = PmColors.Iris, modifier = Modifier.padding(top = 2.dp).size(20.dp))
                                Column {
                                    Text(t.what, color = PmColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                    Text(t.how, color = PmColors.TextMuted, fontSize = 12.sp, lineHeight = 16.sp)
                                }
                            }
                        }
                        if (row.size == 1) Box(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
