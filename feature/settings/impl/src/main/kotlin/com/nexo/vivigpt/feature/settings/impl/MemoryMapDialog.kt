package com.nexo.vivigpt.feature.settings.impl

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.components.ViviGlassIconButton
import com.nexo.vivigpt.core.designsystem.theme.LocalViviGlass
import com.nexo.vivigpt.core.designsystem.theme.ViviCyan
import com.nexo.vivigpt.core.designsystem.theme.ViviIndigo
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet
import com.nexo.vivigpt.core.model.MemoryCategory
import com.nexo.vivigpt.core.model.MemoryEntry
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private data class MapHubNode(
    val category: MemoryCategory,
    val center: Offset,
    val color: Color,
    val count: Int,
)

private data class MapMemoryNode(
    val entry: MemoryEntry,
    val position: Offset,
    val color: Color,
)

private data class MapEdge(
    val from: Offset,
    val to: Offset,
    val color: Color,
    val isCrossLink: Boolean,
)

private data class ConstellationData(
    val hubs: List<MapHubNode>,
    val nodes: List<MapMemoryNode>,
    val edges: List<MapEdge>,
    val crossLinkCount: Int,
)

@Composable
internal fun MemoryConstellationDialog(
    memories: List<MemoryEntry>,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val scheme = MaterialTheme.colorScheme
        val glass = LocalViviGlass.current
        val textMeasurer = rememberTextMeasurer()
        val labelTextStyle = MaterialTheme.typography.labelSmall.copy(
            color = scheme.onBackground,
            fontWeight = FontWeight.Bold,
        )
        val data = remember(memories) { buildConstellation(memories) }

        var panX by remember { mutableFloatStateOf(0f) }
        var panY by remember { mutableFloatStateOf(0f) }
        var zoom by remember { mutableFloatStateOf(1f) }
        var selected by remember { mutableStateOf<MemoryEntry?>(null) }

        val pulseTransition = rememberInfiniteTransition(label = "memPulse")
        val pulseT by pulseTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "signalOffset",
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            ViviIndigo.copy(alpha = 0.22f),
                            glass.canvasBackground,
                        ),
                    ),
                )
                .testTag("memory_map_dialog"),
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, scaleChange, _ ->
                            zoom = (zoom * scaleChange).coerceIn(0.6f, 2.4f)
                            panX += pan.x
                            panY += pan.y
                        }
                    }
                    .pointerInput(data) {
                        detectTapGestures { tap ->
                            val cx = size.width / 2f + panX
                            val cy = size.height / 2f + panY
                            val hit = data.nodes.minByOrNull { node ->
                                val sx = cx + node.position.x * zoom
                                val sy = cy + node.position.y * zoom
                                hypot(tap.x - sx, tap.y - sy)
                            }
                            selected = if (hit != null) {
                                val sx = cx + hit.position.x * zoom
                                val sy = cy + hit.position.y * zoom
                                if (hypot(tap.x - sx, tap.y - sy) <= 44.dp.toPx()) hit.entry else null
                            } else {
                                null
                            }
                        }
                    },
            ) {
                val origin = Offset(size.width / 2f + panX, size.height / 2f + panY)
                fun mapPt(pt: Offset): Offset = Offset(origin.x + pt.x * zoom, origin.y + pt.y * zoom)

                data.edges.forEachIndexed { idx, edge ->
                    val p1 = mapPt(edge.from)
                    val p2 = mapPt(edge.to)
                    drawLine(
                        color = edge.color.copy(alpha = if (edge.isCrossLink) 0.42f else 0.24f),
                        start = p1,
                        end = p2,
                        strokeWidth = if (edge.isCrossLink) 2.dp.toPx() else 1.2.dp.toPx(),
                    )
                    if (edge.isCrossLink || idx % 2 == 0) {
                        val t = (pulseT + (idx * 0.17f)) % 1f
                        val px = p1.x + (p2.x - p1.x) * t
                        val py = p1.y + (p2.y - p1.y) * t
                        drawCircle(
                            color = edge.color.copy(alpha = 0.9f),
                            radius = 2.8.dp.toPx(),
                            center = Offset(px, py),
                        )
                    }
                }

                data.hubs.forEach { hub ->
                    val c = mapPt(hub.center)
                    val hubR = (22.dp.toPx() * zoom).coerceIn(14.dp.toPx(), 38.dp.toPx())
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(hub.color.copy(alpha = 0.45f), Color.Transparent),
                            center = c,
                            radius = hubR * 2.2f,
                        ),
                        radius = hubR * 2.2f,
                        center = c,
                    )
                    drawCircle(color = hub.color, radius = hubR, center = c)
                    val labelLayout = textMeasurer.measure(
                        text = hub.category.name,
                        style = labelTextStyle,
                    )
                    drawText(
                        textLayoutResult = labelLayout,
                        topLeft = Offset(c.x - labelLayout.size.width / 2f, c.y + hubR + 6.dp.toPx()),
                    )
                }

                data.nodes.forEach { node ->
                    val pt = mapPt(node.position)
                    val isSel = selected?.id == node.entry.id
                    val r = (if (node.entry.isPinned || isSel) 11.dp.toPx() else 8.dp.toPx()) * zoom.coerceIn(0.8f, 1.4f)
                    if (isSel) {
                        drawCircle(color = scheme.primary.copy(alpha = 0.35f), radius = r * 1.9f, center = pt)
                    }
                    drawCircle(color = node.color, radius = r, center = pt)
                    drawCircle(color = Color.White.copy(alpha = 0.75f), radius = r * 0.38f, center = pt)
                }
            }

            // Header bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.memory_map_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onBackground,
                    )
                    Text(
                        text = "${stringResource(R.string.memory_map_links_count, data.crossLinkCount)} • ${stringResource(R.string.memory_map_hint)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                ViviGlassIconButton(
                    onClick = {
                        panX = 0f
                        panY = 0f
                        zoom = 1f
                    },
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CenterFocusStrong,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
                ViviGlassIconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.nav_back),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            // Tapped memory detail card
            AnimatedVisibility(
                visible = selected != null,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(16.dp),
            ) {
                selected?.let { entry ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        color = glass.glassSurfaceElevated,
                        border = BorderStroke(1.dp, glass.glassBorder),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = categoryColor(entry.category).copy(alpha = 0.2f),
                                ) {
                                    Text(
                                        text = entry.category.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = categoryColor(entry.category),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    )
                                }
                                if (entry.isPinned) {
                                    Icon(
                                        imageVector = Icons.Filled.PushPin,
                                        contentDescription = null,
                                        tint = scheme.primary,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                            Text(
                                text = entry.content,
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun buildConstellation(memories: List<MemoryEntry>): ConstellationData {
    val grouped = memories.groupBy { it.category }.entries.toList()
    val hubs = mutableListOf<MapHubNode>()
    val nodes = mutableListOf<MapMemoryNode>()
    val edges = mutableListOf<MapEdge>()
    val hubRadius = if (grouped.size <= 1) 0f else 220f

    grouped.forEachIndexed { hIdx, (category, items) ->
        val angle = (2.0 * PI * hIdx) / grouped.size.coerceAtLeast(1) - PI / 2.0
        val center = Offset((cos(angle) * hubRadius).toFloat(), (sin(angle) * hubRadius).toFloat())
        val color = categoryColor(category)
        hubs += MapHubNode(category, center, color, items.size)

        val orbitR = (105f + items.size * 10f).coerceAtMost(190f)
        items.forEachIndexed { mIdx, entry ->
            val mAngle = (2.0 * PI * mIdx) / items.size.coerceAtLeast(1) + hIdx * 0.4
            val pos = Offset(
                center.x + (cos(mAngle) * orbitR).toFloat(),
                center.y + (sin(mAngle) * orbitR).toFloat(),
            )
            nodes += MapMemoryNode(entry, pos, color)
            edges += MapEdge(center, pos, color, isCrossLink = false)
        }
    }

    var crossCount = 0
    val tokenCache = nodes.map { node ->
        node.entry.content.lowercase()
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length >= 4 }
            .toSet()
    }
    for (i in nodes.indices) {
        for (j in i + 1 until nodes.size) {
            if (nodes[i].entry.category == nodes[j].entry.category) continue
            if (tokenCache[i].intersect(tokenCache[j]).isNotEmpty()) {
                edges += MapEdge(nodes[i].position, nodes[j].position, ViviCyan, isCrossLink = true)
                crossCount++
            }
        }
    }
    return ConstellationData(hubs, nodes, edges, crossCount)
}

private fun categoryColor(category: MemoryCategory): Color = when (category) {
    MemoryCategory.PREFERENCE -> ViviViolet
    MemoryCategory.FACT -> ViviCyan
    MemoryCategory.PROJECT -> ViviIndigo
    MemoryCategory.STYLE -> Color(0xFF4CE0B3)
}
