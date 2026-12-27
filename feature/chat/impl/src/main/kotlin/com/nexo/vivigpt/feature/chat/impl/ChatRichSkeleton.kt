package com.nexo.vivigpt.feature.chat.impl

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.designsystem.R

@Composable
internal fun RichSkeletonCard(
    typeHint: String,
    titleHint: String,
    inkColor: Color,
) {
    val transition = rememberInfiniteTransition(label = "genui_skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.20f,
        animationSpec = infiniteRepeatable(animation = tween(750), repeatMode = RepeatMode.Reverse),
        label = "skeleton_alpha",
    )
    val kind = typeHint.trim().lowercase().replace('-', '_')
    val shimmer = inkColor.copy(alpha = alpha)
    val shimmerSoft = inkColor.copy(alpha = alpha * 0.72f)
    val label = titleHint.ifBlank { typeHint.ifBlank { "view" } }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("rich_skeleton_card"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.rich_skeleton_building, label),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Medium,
            )
            when (kind) {
                "heading", "title" -> {
                    Box(Modifier.fillMaxWidth(0.68f).height(24.dp).clip(RoundedCornerShape(6.dp)).background(shimmer))
                }
                "metrics", "stats", "kpi" -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        repeat(2) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(74.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(shimmerSoft),
                            )
                        }
                    }
                }
                "table" -> {
                    Box(Modifier.fillMaxWidth().height(28.dp).clip(RoundedCornerShape(6.dp)).background(shimmer))
                    repeat(3) {
                        Box(Modifier.fillMaxWidth().height(18.dp).clip(RoundedCornerShape(5.dp)).background(shimmerSoft))
                    }
                }
                "chart", "graph", "bar_chart", "horizontal_bar", "line_chart", "area_chart", "stacked_bar" -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(88.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        listOf(0.45f, 0.78f, 0.6f, 0.95f, 0.72f).forEach { frac ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height((84f * frac).dp)
                                    .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                    .background(shimmer),
                            )
                        }
                    }
                }
                "pie_chart", "pie", "donut" -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(92.dp).clip(CircleShape).background(shimmer))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            repeat(3) { idx ->
                                Box(
                                    Modifier
                                        .fillMaxWidth(0.95f - idx * 0.14f)
                                        .height(14.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(shimmerSoft),
                                )
                            }
                        }
                    }
                }
                "image_gallery", "gallery", "image", "img" -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        repeat(2) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(104.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(shimmerSoft),
                            )
                        }
                    }
                }
                else -> {
                    Box(Modifier.fillMaxWidth(0.55f).height(14.dp).clip(RoundedCornerShape(6.dp)).background(shimmer))
                    Box(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(12.dp)).background(shimmerSoft))
                }
            }
        }
    }
}

@Composable
internal fun MetricSparkline(
    values: List<Double>,
    color: Color,
    modifier: Modifier = Modifier,
) {
    if (values.size < 2) return
    val minV = values.minOrNull() ?: 0.0
    val maxV = values.maxOrNull() ?: 1.0
    val span = (maxV - minV).takeIf { it > 0.0 } ?: 1.0
    Canvas(modifier = modifier) {
        val stepX = size.width / (values.size - 1).coerceAtLeast(1)
        val pad = 2.dp.toPx()
        val usableH = (size.height - pad * 2).coerceAtLeast(1f)
        val linePath = Path()
        values.forEachIndexed { idx, v ->
            val x = stepX * idx
            val y = pad + usableH * (1f - ((v - minV) / span).toFloat())
            if (idx == 0) linePath.moveTo(x, y) else linePath.lineTo(x, y)
        }
        drawPath(linePath, color = color, style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round))
    }
}
