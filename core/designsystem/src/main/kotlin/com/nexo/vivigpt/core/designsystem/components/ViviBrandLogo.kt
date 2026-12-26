package com.nexo.vivigpt.core.designsystem.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.designsystem.theme.LocalViviGlass
import com.nexo.vivigpt.core.designsystem.theme.ViviCyan
import com.nexo.vivigpt.core.designsystem.theme.ViviIndigo
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet

/**
 * Renders the ambient Neo-Glass background waves inspired by the approved ViviGpt mockups
 * for both Dark Obsidian and Light Pearl palettes.
 */
@Composable
fun ViviAmbientBackground(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val glass = LocalViviGlass.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(glass.canvasBackground),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(glass.ambientGlowStart, Color.Transparent),
                    center = Offset(w * 0.14f, h * 0.08f),
                    radius = w * 0.72f,
                ),
                center = Offset(w * 0.14f, h * 0.08f),
                radius = w * 0.72f,
            )

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(glass.ambientGlowEnd, Color.Transparent),
                    center = Offset(w * 0.88f, h * 0.86f),
                    radius = w * 0.68f,
                ),
                center = Offset(w * 0.88f, h * 0.86f),
                radius = w * 0.68f,
            )

            val waveAlpha = if (glass.isDark) 0.14f else 0.10f
            val topWave = Path().apply {
                moveTo(0f, 0f)
                lineTo(w * 0.58f, 0f)
                cubicTo(w * 0.34f, h * 0.16f, w * 0.16f, h * 0.24f, 0f, h * 0.34f)
                close()
            }
            drawPath(
                path = topWave,
                brush = Brush.linearGradient(
                    colors = listOf(ViviIndigo.copy(alpha = waveAlpha), ViviViolet.copy(alpha = waveAlpha * 0.4f)),
                ),
            )

            val bottomWave = Path().apply {
                moveTo(w, h)
                lineTo(w * 0.38f, h)
                cubicTo(w * 0.64f, h * 0.86f, w * 0.82f, h * 0.76f, w, h * 0.62f)
                close()
            }
            drawPath(
                path = bottomWave,
                brush = Brush.linearGradient(
                    colors = listOf(ViviCyan.copy(alpha = waveAlpha), ViviIndigo.copy(alpha = waveAlpha * 0.5f)),
                ),
            )
        }
        content()
    }
}

/**
 * Custom geometric glowing V ribbon mark + optional orbital arc.
 */
@Composable
fun ViviBrandLogo(
    size: Dp = 64.dp,
    showOrbit: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val accentGlow = MaterialTheme.colorScheme.secondary
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height

        if (showOrbit) {
            drawArc(
                brush = Brush.linearGradient(
                    colors = listOf(ViviViolet.copy(alpha = 0.55f), ViviCyan.copy(alpha = 0.75f)),
                ),
                startAngle = 155f,
                sweepAngle = 215f,
                useCenter = false,
                topLeft = Offset(w * 0.04f, h * 0.24f),
                size = androidx.compose.ui.geometry.Size(w * 0.92f, h * 0.52f),
                style = Stroke(width = w * 0.025f, cap = StrokeCap.Round),
            )

            // Small 4-point AI star at upper right of orbit
            val sx = w * 0.86f
            val sy = h * 0.16f
            val sr = w * 0.07f
            val star = Path().apply {
                moveTo(sx, sy - sr)
                quadraticTo(sx, sy, sx + sr, sy)
                quadraticTo(sx, sy, sx, sy + sr)
                quadraticTo(sx, sy, sx - sr, sy)
                quadraticTo(sx, sy, sx, sy - sr)
                close()
            }
            drawPath(star, color = accentGlow)
        }

        // Left Indigo-Violet wing of the V
        val leftWing = Path().apply {
            moveTo(w * 0.16f, h * 0.20f)
            lineTo(w * 0.36f, h * 0.20f)
            lineTo(w * 0.54f, h * 0.78f)
            lineTo(w * 0.42f, h * 0.82f)
            close()
        }
        drawPath(
            path = leftWing,
            brush = Brush.linearGradient(
                colors = listOf(ViviViolet, ViviIndigo),
                start = Offset(w * 0.16f, h * 0.20f),
                end = Offset(w * 0.50f, h * 0.82f),
            ),
        )

        // Right Cyan-Blue wing overlapping cleanly
        val rightWing = Path().apply {
            moveTo(w * 0.64f, h * 0.20f)
            lineTo(w * 0.84f, h * 0.20f)
            lineTo(w * 0.58f, h * 0.82f)
            lineTo(w * 0.42f, h * 0.82f)
            close()
        }
        drawPath(
            path = rightWing,
            brush = Brush.linearGradient(
                colors = listOf(ViviCyan, Color(0xFF3B82F6)),
                start = Offset(w * 0.84f, h * 0.20f),
                end = Offset(w * 0.42f, h * 0.82f),
            ),
        )
    }
}
