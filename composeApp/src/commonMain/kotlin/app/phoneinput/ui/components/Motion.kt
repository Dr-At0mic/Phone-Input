package app.phoneinput.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.phoneinput.ui.theme.PmColors
import app.phoneinput.ui.theme.PmMotion
import app.phoneinput.ui.theme.PmRadius
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Scales the element to 0.96 while [source] is pressed, springing back on release. */
fun Modifier.pressScale(source: InteractionSource, pressed: Float = PmMotion.PRESS_SCALE): Modifier = composed {
    val isPressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (isPressed) pressed else 1f, PmMotion.press(), label = "press")
    graphicsLayer { scaleX = scale; scaleY = scale }
}

/**
 * Rise-in on first composition: 18 dp up + fade, staggered by [index] (50 ms each, capped at 6).
 * Only transform and alpha change, so layout never moves.
 */
fun Modifier.rise(index: Int = 0): Modifier = composed {
    val progress = remember { Animatable(0f) }
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay((index.coerceIn(0, PmMotion.STAGGER_MAX) * PmMotion.STAGGER_MS).toLong())
        launch { alpha.animateTo(1f, PmMotion.fade()) }
        progress.animateTo(1f, PmMotion.enter())
    }
    graphicsLayer {
        this.alpha = alpha.value
        translationY = (1f - progress.value) * 18.dp.toPx()
        val s = 0.98f + 0.02f * progress.value
        scaleX = s; scaleY = s
    }
}

/** A status dot; while [pulsing] a ring grows out of it (live connection, searching). */
@Composable
fun PulseDot(color: Color, pulsing: Boolean, modifier: Modifier = Modifier, size: Dp = 10.dp) {
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        if (pulsing) {
            val t = rememberInfiniteTransition(label = "pulse")
            val p by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart), label = "p")
            Box(
                Modifier.size(size).graphicsLayer {
                    val s = 0.4f + p * 2f
                    scaleX = s; scaleY = s; alpha = (1f - p) * 0.9f
                }.clip(CircleShape).background(color),
            )
        }
        Box(Modifier.size(size).clip(CircleShape).background(color))
    }
}

/** Expanding rings around a hero element (connecting orb, live mic). [color] carries the meaning. */
@Composable
fun PulseRings(color: Color, modifier: Modifier = Modifier, rings: Int = 2, periodMs: Int = 2400, maxScale: Float = 1.9f) {
    val t = rememberInfiniteTransition(label = "rings")
    val p by t.animateFloat(0f, 1f, infiniteRepeatable(tween(periodMs, easing = LinearEasing), RepeatMode.Restart), label = "p")
    Box(
        modifier.drawBehind {
            val r0 = size.minDimension / 2
            for (i in 0 until rings) {
                val q = (p + i.toFloat() / rings) % 1f
                drawCircle(
                    color = color.copy(alpha = (1f - q) * 0.55f),
                    radius = r0 * (0.6f + q * (maxScale - 0.6f)),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5.dp.toPx()),
                )
            }
        },
    )
}

/**
 * Segmented control whose selection pill slides between options (transport, mouse mode).
 * [accent] colors the pill: neutral for transport, iris for control.
 */
@Composable
fun SegmentedControl(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    iris: Boolean = false,
    height: Dp = 44.dp,
) {
    val haptic = rememberPmHaptic()
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(PmRadius.Control))
            .background(PmColors.Surface)
            .border(1.dp, PmColors.Border, RoundedCornerShape(PmRadius.Control))
            .padding(4.dp),
    ) {
        val w = maxWidth / options.size
        val x by androidx.compose.animation.core.animateDpAsState(w * selected, PmMotion.slide(), label = "seg")
        Box(
            Modifier
                .offset(x = x)
                .width(w)
                .height(height)
                .clip(RoundedCornerShape(12.dp))
                .background(if (iris) PmColors.IrisBg else PmColors.Surface3)
                .border(1.dp, if (iris) PmColors.IrisLine else PmColors.BorderStrong, RoundedCornerShape(12.dp)),
        )
        Row(Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, label ->
                val on = i == selected
                val fg by animateColorAsState(
                    if (on) (if (iris) PmColors.IrisSoft else PmColors.Text) else PmColors.TextMuted, PmMotion.color(), label = "segFg",
                )
                Box(
                    Modifier
                        .weight(1f)
                        .height(height)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Tab) {
                            if (i != selected) haptic(HapticFeedbackType.SegmentTick)
                            onSelect(i)
                        }
                        .semantics { this.selected = on },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, color = fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** A tappable card (tile, list item) with the Halo border and press-scale. */
@Composable
fun PmTile(
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    background: Color = PmColors.Surface,
    border: Color = PmColors.Border,
    radius: Dp = PmRadius.Tile,
    padding: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val src = remember { MutableInteractionSource() }
    val bg by animateColorAsState(background, tween(350), label = "tileBg")
    val line by animateColorAsState(border, tween(350), label = "tileLine")
    Column(
        modifier
            .then(if (onClick != null) Modifier.pressScale(src) else Modifier)
            .clip(RoundedCornerShape(radius))
            .background(bg)
            .border(1.dp, line, RoundedCornerShape(radius))
            .then(if (onClick != null) Modifier.clickable(src, ripple(), role = Role.Button, onClick = onClick) else Modifier)
            .padding(padding),
        content = content,
    )
}

/** Fills the remaining height behind content with a faint dot grid (touch surfaces). */
fun Modifier.dotGrid(spacing: Dp = 22.dp, color: Color = PmColors.Surface3): Modifier = drawBehind {
    val step = spacing.toPx()
    val r = 1.dp.toPx()
    var y = step / 2
    while (y < size.height) {
        var x = step / 2
        while (x < size.width) {
            drawCircle(color, r, androidx.compose.ui.geometry.Offset(x, y))
            x += step
        }
        y += step
    }
}

