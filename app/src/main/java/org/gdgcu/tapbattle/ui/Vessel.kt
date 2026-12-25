package org.gdgcu.tapbattle.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.gdgcu.tapbattle.Stage
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

/**
 * The surface of the red. [level] is 1 when full and 0 when empty. The surface moves only when the
 * server accepts a point, so the slosh is the confirmation. All values are read while drawing.
 */
@Stable
class RedLevel(initial: Float = 1f) {
    var level by mutableFloatStateOf(initial)
    var wave by mutableFloatStateOf(0f)
        private set
    var phase by mutableFloatStateOf(0f)
        private set
    private var energy = 0f

    fun kick() {
        energy = (energy + 0.45f).coerceAtMost(1f)
    }

    fun advance(seconds: Float) {
        energy *= exp(-2.6f * seconds)
        if (energy < 0.01f) energy = 0f
        wave = energy
        phase += seconds * 7.5f
    }
}

/** Runs [level] from the shared server clock on every frame while a round is active. */
@Composable
fun DriveLevel(red: RedLevel, stage: Stage, accepted: Int, level: () -> Float) {
    val current by rememberUpdatedState(level)
    val seen = remember { mutableIntStateOf(accepted) }
    LaunchedEffect(accepted) {
        if (accepted > seen.intValue) red.kick()
        seen.intValue = accepted
    }
    LaunchedEffect(stage) {
        if (stage == Stage.Active) {
            var last = withFrameNanos { it }
            while (true) withFrameNanos { frame ->
                red.advance(((frame - last) / 1e9f).coerceAtMost(0.05f))
                last = frame
                red.level = current()
            }
        } else {
            // Refill (or settle) smoothly when the room resets.
            val from = red.level
            Animatable(0f).animateTo(1f, spring(stiffness = Spring.StiffnessLow)) {
                red.level = from + (current() - from) * value
            }
        }
    }
}

private fun Path.trace(size: Size, y: Float, amplitude: Float, phase: Float) {
    reset()
    moveTo(0f, y + amplitude * sin(phase))
    val steps = 28
    for (i in 1..steps) {
        val x = size.width * i / steps
        lineTo(x, y + amplitude * sin(phase + i * 2.4f * PI.toFloat() / steps))
    }
    lineTo(size.width, size.height)
    lineTo(0f, size.height)
    close()
}

private fun DrawScope.surface(path: Path, red: RedLevel) {
    // Leave room above the surface so a wave at full level is not cut off.
    val top = 10.dp.toPx()
    path.trace(size, top + (size.height - top) * (1f - red.level), red.wave * 9.dp.toPx(), red.phase)
}

/** A black field partly filled with red. White text stays readable on both. */
@Composable
fun Vessel(red: RedLevel, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val fill = remember { Path() }
    // Children take the vessel's own size, whether that is fixed or set by the content.
    Box(modifier.background(Ink), propagateMinConstraints = true) {
        Canvas(Modifier.matchParentSize()) {
            surface(fill, red)
            drawPath(fill, Red)
        }
        Box { content() }
    }
}

/**
 * The tap button: a solid white dome in a thick glass ring. The ring redraws the red surface bent
 * through the glass, while the dome keeps the label black on white at every moment of the round.
 */
@Composable
fun TapDome(
    red: RedLevel,
    diameter: Dp,
    vesselHeight: () -> Float,
    modifier: Modifier = Modifier,
    press: () -> Float = { 0f },
    lit: Boolean = true,
    face: @Composable () -> Unit = {},
) {
    var top by remember { mutableFloatStateOf(0f) }
    val refracted = remember { Path() }

    fun DrawScope.bend(path: Path) {
        val inset = 10.dp.toPx()
        val surface = inset + (vesselHeight() - inset) * (1f - red.level) - top
        val center = size.height / 2
        val offset = (surface - center) * 0.74f
        val sag = offset * 0.42f + sin(red.phase) * red.wave * 10.dp.toPx()
        val tilt = sin(red.phase * 0.7f) * red.wave * 7.dp.toPx()
        path.reset()
        path.moveTo(0f, center + offset - sag + tilt)
        path.quadraticTo(size.width / 2, center + offset + sag, size.width, center + offset - sag - tilt)
        path.lineTo(size.width, size.height * 2)
        path.lineTo(0f, size.height * 2)
        path.close()
    }

    Box(modifier.size(diameter).onPlaced { top = it.positionInParent().y }, Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2
            val pressed = press()
            val shadow = center + Offset(0f, 14.dp.toPx())
            drawCircle(
                Brush.radialGradient(0.82f to Color.Black.copy(alpha = 0.45f), 1f to Color.Transparent, center = shadow, radius = r * 1.1f),
                radius = r * 1.1f, center = shadow,
            )
            clipPath(Path().apply { addOval(Rect(center, r)) }) {
                drawRect(Color(0xFF1C1C1C))
                bend(refracted)
                drawPath(refracted, Red)
                drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.42f), Color.White.copy(alpha = 0.10f))))
            }
            drawCircle(Color.White, r - 1.dp.toPx(), style = Stroke(2.dp.toPx()))
            val edge = r * 0.90f
            drawArc(
                Color.White, 212f, 52f, false, center - Offset(edge, edge), Size(edge * 2, edge * 2),
                style = Stroke(3.dp.toPx(), cap = StrokeCap.Round),
            )
            // The dome sinks into the ring when pressed: its shadow closes and it shrinks a little.
            val dome = r * (0.79f - 0.035f * pressed)
            val drop = center + Offset(0f, 7.dp.toPx() * (1f - pressed))
            drawCircle(
                Brush.radialGradient(0.90f to Color.Black.copy(alpha = 0.55f), 1f to Color.Transparent, center = drop, radius = dome * 1.08f),
                radius = dome * 1.08f, center = drop,
            )
            val low = if (lit) Color(0xFFDCDCDC) else Color(0xFFB4B4B4)
            val high = if (lit) Color.White else Color(0xFFCFCFCF)
            drawCircle(Brush.verticalGradient(listOf(high, low), center.y - dome, center.y + dome), dome)
        }
        face()
    }
}

@Composable
fun TapButton(red: RedLevel, enabled: Boolean, diameter: Dp, vesselHeight: () -> Float, onTap: () -> Unit, modifier: Modifier = Modifier) {
    val tap by rememberUpdatedState(onTap)
    val active by rememberUpdatedState(enabled)
    var fingers by remember { mutableIntStateOf(0) }
    val press by animateFloatAsState(
        if (fingers > 0 && enabled) 1f else 0f,
        spring(dampingRatio = 0.62f, stiffness = 1_600f),
        label = "press",
    )
    TapDome(
        red, diameter, vesselHeight,
        modifier
            .semantics(enabled) { tap(); true }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        // Every finger that lands is one tap, so two thumbs can alternate or overlap.
                        event.changes.forEach { change ->
                            if (change.changedToDown() && insideCircle(change.position, size.width.toFloat())) {
                                change.consume()
                                if (active) tap()
                            }
                        }
                        fingers = event.changes.count { it.pressed }
                    }
                }
            },
        press = { press },
        lit = enabled,
    ) {
        Text(
            if (enabled) "Tap" else "Wait",
            Modifier.clearAndSetSemantics { },
            color = Ink,
            style = MaterialTheme.typography.displayMedium.copy(fontSize = (diameter * 0.165f).asSp(), lineHeight = (diameter * 0.2f).asSp()),
        )
    }
}

private fun insideCircle(at: Offset, width: Float): Boolean {
    val r = width / 2
    return abs(at.x - r) <= r && (at - Offset(r, r)).getDistance() <= r
}

private fun Modifier.semantics(enabled: Boolean, action: () -> Boolean) =
    this.then(
        Modifier.clearAndSetSemantics {
            role = Role.Button
            contentDescription = "Tap to score a point"
            if (enabled) onClick(label = "score", action = action) else disabled()
        },
    )
