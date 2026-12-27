package com.nexo.vivigpt.feature.chat.impl

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.components.AnimatedAgentIcon
import com.nexo.vivigpt.core.designsystem.components.LeftToRightContent
import com.nexo.vivigpt.core.designsystem.components.shimmerOutline
import com.nexo.vivigpt.core.designsystem.theme.JetBrainsMonoFontFamily
import com.nexo.vivigpt.core.designsystem.theme.LocalViviGlass
import com.nexo.vivigpt.core.designsystem.theme.ViviCyan
import com.nexo.vivigpt.core.designsystem.theme.ViviIndigo
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet
import com.nexo.vivigpt.core.model.AgentQuestionPrompt
import com.nexo.vivigpt.core.model.TodoItem
import com.nexo.vivigpt.core.model.TodoStatus
import com.nexo.vivigpt.core.model.ToolCallRecord
import com.nexo.vivigpt.core.model.ToolCallStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Animated bookmark toggle with spring pop and expanding ring
 * (ported from SaveAnswerButton.kt).
 */
@Composable
internal fun AnimatedSaveAnswerButton(
    saved: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    var tapped by remember { mutableStateOf(false) }
    val fill = remember { Animatable(if (saved) 1f else 0f) }
    val scale = remember { Animatable(1f) }
    val ring = remember { Animatable(1f) }

    LaunchedEffect(saved) {
        val animate = tapped
        tapped = false
        val target = if (saved) 1f else 0f
        if (!animate) {
            fill.snapTo(target)
            return@LaunchedEffect
        }
        launch { fill.animateTo(target, tween(200)) }
        if (saved) {
            scale.snapTo(0.55f)
            ring.snapTo(0f)
            launch { ring.animateTo(1f, tween(480)) }
            scale.animateTo(1f, spring(Spring.DampingRatioHighBouncy, Spring.StiffnessMediumLow))
        } else {
            scale.snapTo(0.8f)
            scale.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium))
        }
    }

    val ringColor = scheme.tertiary
    IconToggleButton(
        checked = saved,
        onCheckedChange = {
            tapped = true
            haptics.performHapticFeedback(
                if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff,
            )
            onToggle()
        },
        modifier = modifier
            .testTag("save_answer_button")
            .drawBehind {
                val t = ring.value
                if (t < 1f) {
                    drawCircle(
                        color = ringColor.copy(alpha = (1f - t) * 0.45f),
                        radius = size.minDimension / 2f * (0.35f + 0.65f * t),
                        center = Offset(size.width / 2f, size.height / 2f),
                        style = Stroke(width = 2.dp.toPx() * (1f - t * 0.6f)),
                    )
                }
            },
    ) {
        Icon(
            imageVector = if (saved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
            contentDescription = stringResource(R.string.msg_save_answer),
            tint = lerp(scheme.onSurfaceVariant, scheme.tertiary, fill.value),
            modifier = Modifier
                .size(18.dp)
                .graphicsLayer {
                    scaleX = scale.value
                    scaleY = scale.value
                },
        )
    }
}

/**
 * Compact Neo-Glass floating task pill above the composer (ported from FloatingTaskPill.kt).
 * Auto-peeks briefly when a new list appears, collapses cleanly into a tappable pill,
 * and lets the user expand/pin or toggle steps inline.
 */
@Composable
internal fun FloatingTaskDock(
    sessionKey: String?,
    todos: List<TodoItem>,
    onToggleTodo: (String) -> Unit,
    onDismissAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (sessionKey == null || todos.isEmpty()) return
    val glass = LocalViviGlass.current
    val completedCount = todos.count { it.status == TodoStatus.COMPLETED }
    val allDone = completedCount == todos.size
    var expanded by rememberSaveable(sessionKey) { mutableStateOf(false) }
    var previousCount by remember(sessionKey) { mutableStateOf(todos.size) }

    LaunchedEffect(todos.size) {
        if (previousCount == 0 && todos.isNotEmpty()) {
            expanded = true
            delay(4_500L)
            expanded = false
        }
        previousCount = todos.size
    }

    val radius by animateDpAsState(
        targetValue = if (expanded) 20.dp else 28.dp,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 420f),
        label = "taskPillRadius",
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            shape = RoundedCornerShape(radius),
            color = glass.glassSurfaceElevated,
            border = BorderStroke(
                width = 1.dp,
                color = if (allDone) ViviCyan.copy(alpha = 0.55f) else glass.glassBorder,
            ),
            modifier = Modifier
                .widthIn(max = 520.dp)
                .shimmerOutline(enabled = !allDone && expanded, cornerRadius = radius)
                .testTag("floating_task_dock"),
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 36.dp)
                        .clickable { expanded = !expanded },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = if (allDone) Icons.Filled.CheckCircle else Icons.Outlined.Checklist,
                        contentDescription = null,
                        tint = if (allDone) ViviCyan else ViviViolet,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = if (allDone) {
                            stringResource(R.string.task_pill_done)
                        } else {
                            stringResource(R.string.task_pill_label, completedCount, todos.size)
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = todos.firstOrNull { it.status != TodoStatus.COMPLETED }?.content.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 160.dp),
                    )
                    Icon(
                        imageVector = if (expanded) Icons.Filled.ExpandMore else Icons.Filled.ExpandLess,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
                PreviewReveal(visible = expanded) {
                    Column(
                        modifier = Modifier.padding(top = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        todos.forEach { todo ->
                            val isDone = todo.status == TodoStatus.COMPLETED
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onToggleTodo(todo.id) }
                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(if (isDone) ViviCyan else Color.Transparent),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (isDone) {
                                        Icon(
                                            Icons.Filled.Check,
                                            contentDescription = null,
                                            tint = Color.Black,
                                            modifier = Modifier.size(12.dp),
                                        )
                                    } else {
                                        Surface(
                                            shape = CircleShape,
                                            border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.outline),
                                            color = Color.Transparent,
                                            modifier = Modifier.size(16.dp),
                                        ) {}
                                    }
                                }
                                Text(
                                    text = todo.content,
                                    style = MaterialTheme.typography.bodySmall,
                                    textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None,
                                    color = if (isDone) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        if (allDone) {
                            OutlinedButton(
                                onClick = onDismissAll,
                                modifier = Modifier.align(Alignment.End),
                            ) {
                                Text(stringResource(R.string.rich_popover_close))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Smooth animated expand/fade container (ported from PreviewReveal.kt). */
@Composable
internal fun PreviewReveal(
    visible: Boolean,
    content: @Composable () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)) + expandVertically(tween(220)),
        exit = fadeOut(tween(150)) + shrinkVertically(tween(180)),
    ) {
        content()
    }
}

