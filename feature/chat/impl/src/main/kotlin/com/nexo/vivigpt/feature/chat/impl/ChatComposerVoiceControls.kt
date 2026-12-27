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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.theme.JetBrainsMonoFontFamily
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet
import kotlinx.coroutines.delay
import kotlin.math.abs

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
