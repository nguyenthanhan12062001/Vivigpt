package com.nexo.vivigpt.feature.chat.impl

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AltRoute
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.theme.ViviIndigo
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet
import com.nexo.vivigpt.core.model.SteeringMode

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ComposerPrimaryActionButton(
    canSend: Boolean,
    showStopOnly: Boolean,
    showQueueSend: Boolean,
    isVoiceLocked: Boolean,
    onSend: () -> Unit,
    onSendWithSteering: (SteeringMode) -> Unit,
    onStopGeneration: () -> Unit,
    onStopVoice: () -> Unit,
    size: Dp = 48.dp,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    var steerMenuOpen by remember { mutableStateOf(false) }
    var confirmInterruptOpen by remember { mutableStateOf(false) }

    val active = canSend || showStopOnly || isVoiceLocked
    val corner by animateDpAsState(
        targetValue = if (active) 22.dp else 16.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "sendCorner",
    )
    val bgBrush = when {
        showStopOnly -> Brush.linearGradient(listOf(scheme.error, scheme.error))
        active -> Brush.linearGradient(listOf(ViviViolet, ViviIndigo))
        else -> Brush.linearGradient(listOf(scheme.surfaceContainerHighest, scheme.surfaceContainerHighest))
    }
    val glyphColor by animateColorAsState(
        targetValue = if (active) Color.White else scheme.onSurfaceVariant,
        animationSpec = tween(160),
        label = "sendGlyphColor",
    )

    val cdLabel = stringResource(
        when {
            isVoiceLocked -> R.string.composer_stop_voice
            showStopOnly -> R.string.composer_stop_generation
            showQueueSend -> R.string.composer_queue_message
            else -> R.string.composer_send
        },
    )
    val steerTitle = stringResource(R.string.composer_steer_menu_label)
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && active) 0.91f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
        label = "sendScale",
    )

    Box {
        Box(
            modifier = Modifier
                .size(size)
                .combinedClickable(
                    interactionSource = interactions,
                    indication = null,
                    enabled = active,
                    role = Role.Button,
                    onClickLabel = cdLabel,
                    onLongClickLabel = if (showQueueSend) steerTitle else null,
                    onLongClick = if (showQueueSend) {
                        {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            steerMenuOpen = true
                        }
                    } else {
                        null
                    },
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        when {
                            isVoiceLocked -> onStopVoice()
                            showStopOnly -> onStopGeneration()
                            else -> onSend()
                        }
                    },
                )
                .semantics { contentDescription = cdLabel }
                .testTag("composer_send_button"),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .clip(RoundedCornerShape(corner))
                    .background(bgBrush)
                    .indication(interactions, ripple(color = glyphColor)),
                contentAlignment = Alignment.Center,
            ) {
                if (showStopOnly || isVoiceLocked) {
                    StopGlyph(color = glyphColor, size = 20.dp)
                } else {
                    SendGlyph(color = glyphColor, size = 20.dp)
                }
            }
        }

        DropdownMenu(
            expanded = steerMenuOpen,
            onDismissRequest = { steerMenuOpen = false },
        ) {
            Text(
                text = steerTitle,
                style = MaterialTheme.typography.labelLarge,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
            )
            DropdownMenuItem(
                text = {
                    Column(Modifier.padding(vertical = 4.dp)) {
                        Text(stringResource(R.string.chat_steering_auto), style = MaterialTheme.typography.titleSmall)
                        Text(
                            stringResource(R.string.composer_steer_next_desc_warn),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                },
                leadingIcon = {
                    Box(
                        Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(scheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.AltRoute, null, Modifier.size(18.dp), tint = scheme.onPrimaryContainer)
                    }
                },
                onClick = {
                    steerMenuOpen = false
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    confirmInterruptOpen = true
                },
            )
            DropdownMenuItem(
                text = {
                    Column(Modifier.padding(vertical = 4.dp)) {
                        Text(stringResource(R.string.chat_steering_after), style = MaterialTheme.typography.titleSmall)
                        Text(
                            stringResource(R.string.composer_steer_after_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                },
                leadingIcon = {
                    Box(
                        Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(scheme.tertiaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.HourglassTop, null, Modifier.size(18.dp), tint = scheme.onTertiaryContainer)
                    }
                },
                onClick = {
                    steerMenuOpen = false
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSendWithSteering(SteeringMode.AFTER_TASK)
                },
            )
        }
    }

    if (confirmInterruptOpen) {
        AlertDialog(
            onDismissRequest = { confirmInterruptOpen = false },
            title = { Text(stringResource(R.string.composer_steer_interrupt_confirm_title)) },
            text = {
                Text(
                    text = stringResource(R.string.composer_steer_interrupt_confirm_msg),
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmInterruptOpen = false
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSendWithSteering(SteeringMode.AH_AUTO)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = scheme.error,
                        contentColor = scheme.onError,
                    ),
                    modifier = Modifier.testTag("confirm_steer_interrupt_button"),
                ) {
                    Text(stringResource(R.string.composer_steer_interrupt_btn))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmInterruptOpen = false }) {
                    Text(stringResource(R.string.providers_custom_cancel))
                }
            },
        )
    }
}

@Composable
internal fun SendGlyph(color: Color, modifier: Modifier = Modifier, size: Dp = 20.dp) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val weight = w * 0.12f
        val tip = Offset(w / 2f, h * 0.16f)
        drawLine(color, Offset(w / 2f, h * 0.84f), tip, weight, StrokeCap.Round)
        drawLine(color, Offset(w * 0.22f, h * 0.48f), tip, weight, StrokeCap.Round)
        drawLine(color, Offset(w * 0.78f, h * 0.48f), tip, weight, StrokeCap.Round)
    }
}

@Composable
internal fun StopGlyph(color: Color, modifier: Modifier = Modifier, size: Dp = 20.dp) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val weight = w * 0.12f
        val inset = w * 0.24f
        drawRoundRect(
            color = color,
            topLeft = Offset(inset, inset),
            size = Size(w - inset * 2f, h - inset * 2f),
            cornerRadius = CornerRadius(w * 0.16f),
            style = Stroke(width = weight, join = StrokeJoin.Round),
        )
    }
}

@Composable
internal fun MicGlyph(color: Color, modifier: Modifier = Modifier, size: Dp = 20.dp) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val weight = w * 0.115f
        val stroke = Stroke(width = weight, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawLine(
            color,
            Offset(w * 0.5f, h * 0.22f),
            Offset(w * 0.5f, h * 0.50f),
            w * 0.24f,
            StrokeCap.Round,
        )
        val cradle = Path().apply {
            moveTo(w * 0.24f, h * 0.48f)
            cubicTo(w * 0.24f, h * 0.74f, w * 0.76f, h * 0.74f, w * 0.76f, h * 0.48f)
        }
        drawPath(cradle, color, style = stroke)
        drawLine(color, Offset(w * 0.5f, h * 0.72f), Offset(w * 0.5f, h * 0.86f), weight, StrokeCap.Round)
    }
}

@Composable
internal fun PlusGlyph(color: Color, modifier: Modifier = Modifier, size: Dp = 18.dp) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val weight = w * 0.12f
        drawLine(color, Offset(w * 0.5f, h * 0.20f), Offset(w * 0.5f, h * 0.80f), weight, StrokeCap.Round)
        drawLine(color, Offset(w * 0.20f, h * 0.5f), Offset(w * 0.80f, h * 0.5f), weight, StrokeCap.Round)
    }
}

@Composable
internal fun TrashGlyph(color: Color, modifier: Modifier = Modifier, size: Dp = 20.dp) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val weight = w * 0.11f
        drawLine(color, Offset(w * 0.20f, h * 0.28f), Offset(w * 0.80f, h * 0.28f), weight, StrokeCap.Round)
        drawLine(color, Offset(w * 0.40f, h * 0.16f), Offset(w * 0.60f, h * 0.16f), weight, StrokeCap.Round)
        drawLine(color, Offset(w * 0.30f, h * 0.40f), Offset(w * 0.35f, h * 0.82f), weight, StrokeCap.Round)
        drawLine(color, Offset(w * 0.70f, h * 0.40f), Offset(w * 0.65f, h * 0.82f), weight, StrokeCap.Round)
        drawLine(color, Offset(w * 0.35f, h * 0.82f), Offset(w * 0.65f, h * 0.82f), weight, StrokeCap.Round)
    }
}

@Composable
internal fun UpGlyph(color: Color, modifier: Modifier = Modifier, size: Dp = 16.dp) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val weight = w * 0.12f
        val tip = Offset(w / 2f, h * 0.36f)
        drawLine(color, Offset(w * 0.24f, h * 0.60f), tip, weight, StrokeCap.Round)
        drawLine(color, tip, Offset(w * 0.76f, h * 0.60f), weight, StrokeCap.Round)
    }
}

@Composable
internal fun LockGlyph(color: Color, modifier: Modifier = Modifier, size: Dp = 18.dp, open: Float = 0f) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val weight = w * 0.11f
        val lift = h * 0.10f * open.coerceIn(0f, 1f)
        drawArc(
            color = color,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.30f, h * 0.16f - lift),
            size = Size(w * 0.40f, h * 0.36f),
            style = Stroke(width = weight, cap = StrokeCap.Round),
        )
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.20f, h * 0.46f),
            size = Size(w * 0.60f, h * 0.38f),
            cornerRadius = CornerRadius(w * 0.13f),
        )
    }
}
