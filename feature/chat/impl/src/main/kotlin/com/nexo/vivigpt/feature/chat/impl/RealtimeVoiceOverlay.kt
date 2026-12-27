package com.nexo.vivigpt.feature.chat.impl

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.theme.ViviCyan
import com.nexo.vivigpt.core.designsystem.theme.ViviIndigo
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun RealtimeVoiceOverlay(
    voiceState: RealtimeVoiceState,
    onInterruptOrToggleMute: () -> Unit,
    onEndSession: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val smoothedAmp by animateFloatAsState(
        targetValue = voiceState.amplitude.coerceIn(0f, 1f),
        animationSpec = tween(110),
        label = "voiceAmp",
    )
    val infiniteTransition = rememberInfiniteTransition(label = "voiceOrbit")
    val phaseAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "orbPhase",
    )

    Dialog(
        onDismissRequest = onEndSession,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BackHandler(onBack = onEndSession)
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .testTag("realtime_voice_overlay"),
            color = scheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .systemBarsPadding()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = when (voiceState.phase) {
                        RealtimeVoicePhase.IDLE -> stringResource(R.string.voice_live_start_hint)
                        RealtimeVoicePhase.LISTENING -> stringResource(R.string.voice_live_listening)
                        RealtimeVoicePhase.THINKING -> stringResource(R.string.voice_live_thinking)
                        RealtimeVoicePhase.SPEAKING -> stringResource(R.string.voice_live_speaking)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = when (voiceState.phase) {
                        RealtimeVoicePhase.LISTENING -> ViviCyan
                        RealtimeVoicePhase.SPEAKING -> ViviViolet
                        else -> scheme.onSurfaceVariant
                    },
                )

                Box(
                    modifier = Modifier
                        .size(240.dp)
                        .clip(CircleShape)
                        .clickable { onInterruptOrToggleMute() }
                        .testTag("voice_orb_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val baseR = size.minDimension * 0.28f
                        val pulseR = baseR * (1f + smoothedAmp * 0.45f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(
                                    ViviViolet.copy(alpha = 0.55f),
                                    ViviCyan.copy(alpha = 0.24f),
                                    Color.Transparent,
                                ),
                                center = center,
                                radius = pulseR * 1.45f,
                            ),
                            radius = pulseR * 1.45f,
                            center = center,
                        )
                        for (ring in 1..3) {
                            val r = baseR + ring * 18f + smoothedAmp * ring * 14f
                            drawCircle(
                                color = if (ring % 2 == 0) ViviCyan.copy(alpha = 0.35f) else ViviIndigo.copy(alpha = 0.35f),
                                radius = r,
                                center = center,
                                style = Stroke(width = 2.5f),
                            )
                        }
                        val waveBars = 24
                        for (i in 0 until waveBars) {
                            val theta = (i.toFloat() / waveBars) * 2f * PI.toFloat() + phaseAngle
                            val waveBoost = (0.35f + smoothedAmp * 0.65f) * (0.6f + 0.4f * sin(theta * 3f))
                            val inner = baseR * 0.85f
                            val outer = baseR + waveBoost * 36f
                            drawLine(
                                color = ViviCyan.copy(alpha = 0.78f),
                                start = Offset(center.x + cos(theta) * inner, center.y + sin(theta) * inner),
                                end = Offset(center.x + cos(theta) * outer, center.y + sin(theta) * outer),
                                strokeWidth = 4f,
                            )
                        }
                        drawCircle(
                            brush = Brush.linearGradient(listOf(ViviIndigo, ViviViolet, ViviCyan)),
                            radius = baseR * (0.88f + smoothedAmp * 0.14f),
                            center = center,
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (voiceState.liveTranscript.isNotBlank()) {
                        Text(
                            text = voiceState.liveTranscript,
                            style = MaterialTheme.typography.titleSmall,
                            color = scheme.onSurface,
                            textAlign = TextAlign.Center,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (voiceState.assistantReply.isNotBlank()) {
                        Text(
                            text = voiceState.assistantReply,
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilledTonalIconButton(
                        onClick = onInterruptOrToggleMute,
                        modifier = Modifier
                            .size(60.dp)
                            .testTag("voice_mute_interrupt_btn"),
                    ) {
                        Icon(
                            imageVector = if (voiceState.isMuted) Icons.Outlined.MicOff else Icons.Outlined.Mic,
                            contentDescription = stringResource(R.string.voice_live_listening),
                            modifier = Modifier.size(26.dp),
                        )
                    }
                    FilledTonalIconButton(
                        onClick = onEndSession,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = scheme.errorContainer,
                            contentColor = scheme.onErrorContainer,
                        ),
                        modifier = Modifier
                            .size(60.dp)
                            .testTag("voice_end_btn"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.voice_live_end),
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}
