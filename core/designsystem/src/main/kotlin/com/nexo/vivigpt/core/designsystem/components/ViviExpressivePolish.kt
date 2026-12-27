package com.nexo.vivigpt.core.designsystem.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.designsystem.theme.ViviCyan
import com.nexo.vivigpt.core.designsystem.theme.ViviIndigo
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Keeps technical strings (code, URLs, tokens, diffs) strictly left-to-right regardless of locale. */
@Composable
fun LeftToRightContent(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr, content = content)
}

/** Pointer cursor feedback for tablet/desktop mouse and trackpad users (ported from DesktopPointer.kt). */
fun Modifier.viviHoverCursor(icon: PointerIcon = PointerIcon.Hand): Modifier =
    this.pointerHoverIcon(icon)

/** Animated gradient shimmer border for active streaming or thinking cards (ported from ShimmerOutline.kt). */
fun Modifier.shimmerOutline(
    enabled: Boolean,
    cornerRadius: Dp = 20.dp,
    strokeWidth: Dp = 1.5.dp,
): Modifier = composed {
    if (!enabled) return@composed this
    val transition = rememberInfiniteTransition(label = "viviShimmerOutline")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmerPhase",
    )
    drawWithCache {
        val radiusPx = cornerRadius.toPx()
        val strokePx = strokeWidth.toPx()
        onDrawWithContent {
            drawContent()
            val travel = size.width * 1.4f
            val startX = (phase * travel) - size.width * 0.2f
            val brush = Brush.linearGradient(
                colors = listOf(
                    ViviCyan.copy(alpha = 0.15f),
                    ViviCyan.copy(alpha = 0.85f),
                    ViviViolet.copy(alpha = 0.9f),
                    ViviIndigo.copy(alpha = 0.15f),
                ),
                start = Offset(startX - size.width * 0.35f, 0f),
                end = Offset(startX + size.width * 0.35f, size.height),
            )
            drawRoundRect(
                brush = brush,
                topLeft = Offset(strokePx / 2f, strokePx / 2f),
                size = Size(size.width - strokePx, size.height - strokePx),
                cornerRadius = CornerRadius(radiusPx, radiusPx),
                style = Stroke(width = strokePx),
            )
        }
    }
}

/** Expressive orbiting/breathing agent glyph (ported from AnimatedAgentIcon.kt). */
@Composable
fun AnimatedAgentIcon(
    active: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
    tint: Color = MaterialTheme.colorScheme.primary,
) {
    val transition = rememberInfiniteTransition(label = "agentOrb")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "agentAngle",
    )
    Canvas(modifier = modifier.size(size)) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val r = this.size.minDimension * 0.34f
        drawCircle(
            color = tint.copy(alpha = if (active) 0.22f else 0.14f),
            radius = this.size.minDimension * 0.44f,
            center = Offset(cx, cy),
        )
        drawCircle(
            color = tint,
            radius = this.size.minDimension * 0.16f,
            center = Offset(cx, cy),
        )
        if (active) {
            for (i in 0 until 2) {
                val theta = angle + (i * PI).toFloat()
                val px = cx + cos(theta) * r
                val py = cy + sin(theta) * r
                drawCircle(
                    color = if (i == 0) ViviCyan else ViviViolet,
                    radius = this.size.minDimension * 0.085f,
                    center = Offset(px, py),
                )
            }
        }
    }
}

/** Subtle animated wave bars indicating active model reasoning (ported from ModelReasoningIcon.kt). */
@Composable
fun ModelReasoningIcon(
    active: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
    tint: Color = ViviCyan,
) {
    val transition = rememberInfiniteTransition(label = "reasoningBars")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1300, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "reasoningPhase",
    )
    Canvas(modifier = modifier.size(size)) {
        val count = 3
        val spacing = this.size.width / (count + 1)
        val stroke = this.size.minDimension * 0.14f
        val cy = this.size.height / 2f
        for (i in 0 until count) {
            val x = spacing * (i + 1)
            val amp = if (active) {
                0.28f + 0.45f * ((sin(phase + i * 1.15f) + 1f) / 2f)
            } else {
                0.35f + if (i == 1) 0.25f else 0f
            }
            val halfH = (this.size.height * amp) / 2f
            drawLine(
                color = if (i == 1 && active) ViviViolet else tint,
                start = Offset(x, cy - halfH),
                end = Offset(x, cy + halfH),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
        }
    }
}

/** Material SnackbarHost with horizontal or downward swipe-to-dismiss (ported from SwipeDismissibleSnackbarHost.kt). */
@Composable
fun SwipeDismissibleSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier,
    snackbar: @Composable (SnackbarData) -> Unit = { Snackbar(it) },
) {
    val dismissDistance = with(LocalDensity.current) { 48.dp.toPx() }
    SnackbarHost(hostState, modifier) { data ->
        key(data) {
            var drag by remember { mutableStateOf(Offset.Zero) }
            var dragging by remember { mutableStateOf(false) }
            val offset by animateOffsetAsState(
                targetValue = drag,
                animationSpec = if (dragging) snap() else spring(),
                label = "snackbarSwipe",
            )
            Box(
                Modifier
                    .pointerInput(data, dismissDistance) {
                        detectDragGestures(
                            onDragStart = { dragging = true },
                            onDragCancel = {
                                dragging = false
                                drag = Offset.Zero
                            },
                            onDragEnd = {
                                dragging = false
                                if (abs(drag.x) >= dismissDistance || drag.y >= dismissDistance) {
                                    data.dismiss()
                                } else {
                                    drag = Offset.Zero
                                }
                            },
                        ) { change, amount ->
                            change.consume()
                            drag = Offset(
                                drag.x + amount.x,
                                (drag.y + amount.y).coerceAtLeast(0f),
                            )
                        }
                    }
                    .graphicsLayer {
                        translationX = offset.x
                        translationY = offset.y
                    },
            ) {
                snackbar(data)
            }
        }
    }
}
