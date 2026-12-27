package com.nexo.vivigpt.feature.chat.impl

import android.os.SystemClock
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DataUsage
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.rounded.AltRoute
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.theme.JetBrainsMonoFontFamily
import com.nexo.vivigpt.core.designsystem.theme.LocalViviGlass
import com.nexo.vivigpt.core.designsystem.theme.ViviIndigo
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet
import com.nexo.vivigpt.core.model.SteeringMode
import kotlinx.coroutines.delay
import kotlin.math.abs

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
internal fun VoiceRecorderCapsule(
    locked: Boolean,
    cancelArmed: Boolean,
    amplitude: Float,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val startMs = remember { SystemClock.elapsedRealtime() }
    var elapsedMs by remember { mutableLongStateOf(0L) }
    val bars = remember { mutableStateListOf<Float>().apply { repeat(26) { add(0.12f) } } }

    LaunchedEffect(Unit) {
        while (true) {
            elapsedMs = SystemClock.elapsedRealtime() - startMs
            bars.removeAt(0)
            bars.add(amplitude.coerceIn(0.08f, 1f))
            delay(80L)
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "voicePulse")
    val dotAlpha by pulseTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(550, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "voiceDotAlpha",
    )

    val totalSec = (elapsedMs / 1000L).toInt().coerceAtLeast(0)
    val timerText = String.format("%02d:%02d", totalSec / 60, totalSec % 60)

    Row(
        modifier = modifier
            .height(44.dp)
            .padding(horizontal = 8.dp)
            .testTag("voice_capture_bar"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .graphicsLayer { alpha = dotAlpha }
                .clip(CircleShape)
                .background(if (cancelArmed) scheme.error else ViviViolet),
        )
        Text(
            text = timerText,
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
            fontWeight = FontWeight.SemiBold,
            color = if (cancelArmed) scheme.error else scheme.onSurface,
        )
        Canvas(
            modifier = Modifier
                .weight(0.55f)
                .height(22.dp),
        ) {
            val count = bars.size.coerceAtLeast(1)
            val step = size.width / count
            val barWidth = (step * 0.52f).coerceAtLeast(2.dp.toPx())
            val barColor = if (cancelArmed) scheme.error else scheme.primary
            bars.forEachIndexed { idx, level ->
                val h = (size.height * (0.18f + 0.82f * level)).coerceAtLeast(3.dp.toPx())
                val x = idx * step + (step - barWidth) / 2f
                val top = (size.height - h) / 2f
                drawRoundRect(
                    color = barColor.copy(alpha = 0.35f + 0.65f * level),
                    topLeft = Offset(x, top),
                    size = Size(barWidth, h),
                    cornerRadius = CornerRadius(barWidth / 2f),
                )
            }
        }
        Text(
            text = stringResource(
                when {
                    cancelArmed -> R.string.composer_voice_cancel_armed
                    locked -> R.string.chat_voice_locked
                    else -> R.string.chat_voice_slide_cancel
                },
            ),
            style = MaterialTheme.typography.labelSmall,
            color = if (cancelArmed) scheme.error else scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(0.85f),
        )
    }
}

@Composable
internal fun VoiceLockRail(
    visible: Boolean,
    progress: Float,
) {
    val appear by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(160),
        label = "lockRailAppear",
    )
    if (appear <= 0.01f) return

    val fill = progress * progress * (3f - 2f * progress)
    val scheme = MaterialTheme.colorScheme
    val glyphColor = if (progress > 0.72f) scheme.onPrimary else scheme.onSurfaceVariant
    val chevronShift by animateFloatAsState(
        targetValue = -4f * progress,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "lockRailChevron",
    )

    Box(
        modifier = Modifier
            .offset(y = (-84).dp)
            .graphicsLayer {
                alpha = appear
                translationY = (1f - appear) * 24.dp.toPx()
                scaleX = 0.9f + 0.1f * appear + 0.08f * progress
                scaleY = scaleX
            }
            .requiredSize(width = 42.dp, height = 76.dp)
            .shadow(3.dp, RoundedCornerShape(21.dp), clip = false)
            .clip(RoundedCornerShape(21.dp))
            .background(scheme.surfaceContainerHighest),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(fraction = fill.coerceIn(0f, 1f))
                .background(scheme.primary),
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            LockGlyph(color = glyphColor, size = 18.dp, open = 1f - progress)
            UpGlyph(
                color = glyphColor.copy(alpha = 0.55f + 0.45f * progress),
                size = 16.dp,
                modifier = Modifier.graphicsLayer { translationY = chevronShift * (1f - progress) },
            )
        }
    }
}

@Composable
internal fun ComposerMicButton(
    recording: Boolean,
    cancelArmed: Boolean,
    dragX: Float,
    dragY: Float,
    onTapLock: () -> Unit,
    onStartHold: () -> Unit,
    onFinish: () -> Unit,
    onCancel: () -> Unit,
    onLock: () -> Unit,
    onCancelArmedChange: (Boolean) -> Unit,
    onDrag: (Float, Float) -> Unit,
    size: Dp = 48.dp,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    var windowPosition by remember { mutableStateOf(Offset.Zero) }

    val tapLockRef by rememberUpdatedState(onTapLock)
    val startHoldRef by rememberUpdatedState(onStartHold)
    val finishRef by rememberUpdatedState(onFinish)
    val cancelRef by rememberUpdatedState(onCancel)
    val lockRef by rememberUpdatedState(onLock)
    val armCancelRef by rememberUpdatedState(onCancelArmedChange)
    val dragRef by rememberUpdatedState(onDrag)

    val background by animateColorAsState(
        targetValue = when {
            cancelArmed -> scheme.error
            recording -> scheme.primary
            else -> Color.Transparent
        },
        animationSpec = tween(160),
        label = "micBg",
    )
    val glyphColor by animateColorAsState(
        targetValue = when {
            cancelArmed -> scheme.onError
            recording -> scheme.onPrimary
            else -> scheme.onSurfaceVariant
        },
        animationSpec = tween(160),
        label = "micTint",
    )
    val corner by animateDpAsState(
        targetValue = if (recording) 22.dp else 16.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "micCorner",
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed || recording) 1.05f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
        label = "micScale",
    )

    val density = LocalDensity.current
    val cancelPx = with(density) { ComposerCancelDistance.toPx() }
    val lockPx = with(density) { ComposerLockDistance.toPx() }
    val cdText = stringResource(
        if (recording) R.string.composer_stop_voice else R.string.composer_voice_input,
    )

    Box(
        modifier = Modifier
            .size(size)
            .onGloballyPositioned { windowPosition = it.positionInWindow() }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val press = PressInteraction.Press(down.position)
                    interactions.tryEmit(press)
                    val origin = down.position + windowPosition
                    val deadline = down.uptimeMillis + viewConfiguration.longPressTimeoutMillis
                    var armed = false
                    var locked = false
                    var started = false
                    try {
                        while (true) {
                            val event = if (started) {
                                awaitPointerEvent()
                            } else {
                                withTimeoutOrNull((deadline - SystemClock.uptimeMillis()).coerceAtLeast(1L)) {
                                    awaitPointerEvent()
                                }
                            }
                            if (event == null) {
                                started = true
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                startHoldRef()
                                continue
                            }
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            val delta = change.position + windowPosition - origin
                            if (!started && delta.getDistance() > viewConfiguration.touchSlop) {
                                started = true
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                startHoldRef()
                            }
                            if (!started) continue
                            change.consume()
                            dragRef(delta.x, delta.y)
                            val vertical = -delta.y > abs(delta.x)
                            if (vertical && -delta.y >= lockPx) {
                                locked = true
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                lockRef()
                                break
                            }
                            val away = !vertical && delta.x <= -cancelPx
                            if (away != armed) {
                                armed = away
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                armCancelRef(away)
                            }
                        }
                        if (!started) {
                            down.consume()
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            tapLockRef()
                        } else if (!locked) {
                            if (armed) cancelRef() else finishRef()
                        }
                    } finally {
                        interactions.tryEmit(PressInteraction.Release(press))
                        dragRef(0f, 0f)
                        armCancelRef(false)
                    }
                }
            }
            .semantics {
                contentDescription = cdText
                onClick {
                    tapLockRef()
                    true
                }
            }
            .testTag("composer_mic_button"),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = dragX.coerceIn(-cancelPx * 1.15f, 0f)
                    translationY = dragY.coerceIn(-lockPx, 0f)
                }
                .clip(RoundedCornerShape(corner))
                .background(background)
                .indication(interactions, ripple(color = glyphColor)),
            contentAlignment = Alignment.Center,
        ) {
            Crossfade(
                targetState = cancelArmed,
                animationSpec = tween(140),
                label = "micGlyphCrossfade",
            ) { cancelling ->
                if (cancelling) TrashGlyph(color = glyphColor, size = 19.dp)
                else MicGlyph(color = glyphColor, size = 20.dp)
            }
        }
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
