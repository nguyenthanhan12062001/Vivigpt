package com.nexo.vivigpt.feature.chat.impl

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DataUsage
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.theme.LocalViviGlass
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet

internal val ComposerCancelDistance = 92.dp
internal val ComposerLockDistance = 68.dp

internal enum class ComposerSlot { LEADING, FIELD, IMPROVE, VOICE, SEND }

/**
 * Places composer controls either in one horizontal row or, when [stacked] is true on multi-line
 * drafts, gives [ComposerSlot.FIELD] the full width above a bottom action row without changing
 * child order so BasicTextField preserves focus and keyboard state.
 */
@Composable
internal fun ComposerInputLayout(
    stacked: Boolean,
    bottomAligned: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        fun slot(id: ComposerSlot) = measurables.firstOrNull { it.layoutId == id }
        val start = listOfNotNull(slot(ComposerSlot.LEADING)).map { it.measure(loose) }
        val end = listOfNotNull(
            slot(ComposerSlot.IMPROVE),
            slot(ComposerSlot.VOICE),
            slot(ComposerSlot.SEND),
        ).map { it.measure(loose) }

        val width = constraints.maxWidth
        val startWidth = start.sumOf { it.width }
        val endWidth = end.sumOf { it.width }
        val fieldWidth = if (stacked) width else (width - startWidth - endWidth).coerceAtLeast(0)
        val field = slot(ComposerSlot.FIELD)?.measure(
            loose.copy(minWidth = fieldWidth, maxWidth = fieldWidth),
        )
        val buttonsHeight = (start + end).maxOfOrNull { it.height } ?: 0
        val fieldHeight = field?.height ?: 0
        val height = (if (stacked) fieldHeight + buttonsHeight else maxOf(fieldHeight, buttonsHeight))
            .coerceIn(constraints.minHeight, constraints.maxHeight)

        layout(width, height) {
            if (stacked) {
                field?.place(0, 0)
                val rowTop = height - buttonsHeight
                var x = 0
                start.forEach {
                    it.place(x, rowTop + (buttonsHeight - it.height) / 2)
                    x += it.width
                }
                x = width - endWidth
                end.forEach {
                    it.place(x, rowTop + (buttonsHeight - it.height) / 2)
                    x += it.width
                }
            } else {
                fun y(h: Int) = if (bottomAligned) height - h else (height - h) / 2
                var x = 0
                start.forEach {
                    it.place(x, y(it.height))
                    x += it.width
                }
                field?.let {
                    it.place(x, y(it.height))
                    x += it.width
                }
                end.forEach {
                    it.place(x, y(it.height))
                    x += it.width
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ComposerContextPlusButton(
    contextFill: Float,
    showVoiceInMenu: Boolean,
    onPickImage: () -> Unit,
    onPickDocument: () -> Unit,
    onOpenSideQuestion: () -> Unit,
    onOpenContextDialog: () -> Unit,
    onVoiceFromMenu: () -> Unit,
    onOpenRealtimeVoice: () -> Unit = {},
    size: Dp = 48.dp,
) {
    val scheme = MaterialTheme.colorScheme
    val glass = LocalViviGlass.current
    val haptics = LocalHapticFeedback.current
    var expanded by remember { mutableStateOf(false) }

    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium),
        label = "plusRingScale",
    )
    val animatedFill by animateFloatAsState(
        targetValue = contextFill.coerceIn(0f, 1f),
        animationSpec = tween(260),
        label = "plusRingFill",
    )
    val ringColor = when {
        contextFill >= 0.85f -> scheme.error
        contextFill >= 0.65f -> glass.warning
        else -> ViviViolet
    }
    val container by animateColorAsState(
        targetValue = if (expanded) scheme.secondaryContainer else scheme.surfaceContainerHigh.copy(alpha = 0.62f),
        animationSpec = tween(180),
        label = "plusContainer",
    )
    val glyphTint by animateColorAsState(
        targetValue = if (expanded) scheme.onSecondaryContainer else scheme.onSurface,
        animationSpec = tween(180),
        label = "plusGlyph",
    )

    val actionsLabel = stringResource(R.string.composer_add_attachment)
    val contextLabel = stringResource(R.string.chat_context_title)
    val contextPercent = (contextFill.coerceIn(0f, 1f) * 100f).toInt()
    val contextSummary = stringResource(R.string.composer_context_usage_summary, contextPercent)

    Box {
        Box(
            modifier = Modifier
                .size(size)
                .combinedClickable(
                    interactionSource = interactions,
                    indication = null,
                    role = Role.Button,
                    onClickLabel = actionsLabel,
                    onLongClickLabel = contextLabel,
                    onLongClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onOpenContextDialog()
                    },
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        expanded = true
                    },
                )
                .semantics {
                    contentDescription = actionsLabel
                    stateDescription = contextSummary
                }
                .testTag("composer_plus_button"),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .clip(CircleShape)
                    .background(container)
                    .indication(interactions, ripple())
                    .drawWithContent {
                        drawContent()
                        val stroke = 2.2.dp.toPx()
                        val inset = stroke / 2f
                        val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
                        drawArc(
                            color = ringColor.copy(alpha = 0.18f),
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = stroke),
                        )
                        if (animatedFill > 0.01f) {
                            drawArc(
                                color = ringColor,
                                startAngle = -90f,
                                sweepAngle = animatedFill.coerceIn(0.03f, 1f) * 360f,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = stroke, cap = StrokeCap.Round),
                            )
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                PlusGlyph(color = glyphTint, size = 18.dp)
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            DropdownMenuItem(
                text = {
                    Column {
                        Text(contextLabel, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            contextSummary,
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.DataUsage,
                        contentDescription = null,
                        tint = ringColor,
                        modifier = Modifier.size(18.dp),
                    )
                },
                onClick = {
                    expanded = false
                    onOpenContextDialog()
                },
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
            DropdownMenuItem(
                text = { Text(stringResource(R.string.composer_attach_image)) },
                leadingIcon = { Icon(Icons.Outlined.Image, contentDescription = null) },
                onClick = {
                    expanded = false
                    onPickImage()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.composer_attach_file)) },
                leadingIcon = { Icon(Icons.Outlined.Description, contentDescription = null) },
                onClick = {
                    expanded = false
                    onPickDocument()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.composer_slash_btw)) },
                leadingIcon = { Icon(Icons.Outlined.Forum, contentDescription = null) },
                onClick = {
                    expanded = false
                    onOpenSideQuestion()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.chat_voice_live_menu)) },
                leadingIcon = { Icon(Icons.Outlined.GraphicEq, contentDescription = null) },
                onClick = {
                    expanded = false
                    onOpenRealtimeVoice()
                },
            )
            if (showVoiceInMenu) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.composer_voice_input)) },
                    leadingIcon = { Icon(Icons.Outlined.Mic, contentDescription = null) },
                    onClick = {
                        expanded = false
                        onVoiceFromMenu()
                    },
                )
            }
        }
    }
}

@Composable
internal fun ComposerImproveButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val label = stringResource(R.string.composer_improve_prompt)
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClickLabel = label) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .testTag("composer_improve_button"),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Outlined.AutoAwesome,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
internal fun DiscardRecordingButton(
    onClick: () -> Unit,
    size: Dp = 48.dp,
) {
    val label = stringResource(R.string.composer_discard_recording)
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(size)
            .testTag("composer_discard_voice"),
        colors = IconButtonDefaults.iconButtonColors(
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
    ) {
        Icon(Icons.Filled.Close, contentDescription = label, modifier = Modifier.size(20.dp))
    }
}
