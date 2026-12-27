package com.nexo.vivigpt.feature.chat.impl

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.components.ViviDotLoading
import com.nexo.vivigpt.core.designsystem.theme.LocalViviGlass
import com.nexo.vivigpt.core.designsystem.theme.ViviCyan
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PromptImproveSheet(
    state: ChatUiState,
    onEvent: (ChatUiEvent) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val glass = LocalViviGlass.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val sparkleTransition = rememberInfiniteTransition(label = "improveSparkle")
    val pulse by sparkleTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            tween(850, easing = FastOutSlowInEasing),
            RepeatMode.Reverse,
        ),
        label = "pulse",
    )

    ModalBottomSheet(
        onDismissRequest = { onEvent(ChatUiEvent.DismissImprovedPrompt) },
        sheetState = sheetState,
        containerColor = scheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 22.dp)
                .testTag("prompt_improve_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    tint = ViviCyan,
                    modifier = Modifier
                        .size(22.dp)
                        .graphicsLayer {
                            if (state.isPromptImproving) {
                                scaleX = 0.85f + 0.25f * pulse
                                scaleY = 0.85f + 0.25f * pulse
                                rotationZ = -12f + 24f * pulse
                            }
                        },
                )
                Text(
                    text = stringResource(R.string.improve_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { onEvent(ChatUiEvent.DismissImprovedPrompt) }) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.improve_cancel))
                }
            }

            Text(
                text = stringResource(R.string.improve_note),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )

            val stage = if (state.isPromptImproving && state.improvedPromptDraft.isBlank()) 0 else 1
            AnimatedContent(
                targetState = stage,
                transitionSpec = {
                    (fadeIn(tween(220)) + scaleIn(
                        spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
                        initialScale = 0.96f,
                    ))
                        .togetherWith(fadeOut(tween(120)))
                        .using(SizeTransform(clip = false))
                },
                label = "improveStage",
            ) { shown ->
                if (shown == 0) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ViviDotLoading(color = ViviCyan)
                            Text(
                                text = stringResource(R.string.msg_thinking_live),
                                style = MaterialTheme.typography.labelLarge,
                                color = ViviCyan,
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = glass.glassSurface,
                            border = BorderStroke(1.5.dp, ViviCyan.copy(alpha = 0.3f + 0.5f * pulse)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = state.composerText.trim(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurfaceVariant,
                                maxLines = 8,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(14.dp),
                            )
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.improve_result_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onSurfaceVariant,
                        )
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = glass.glassSurfaceElevated,
                            border = BorderStroke(1.dp, ViviViolet.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = state.improvedPromptDraft,
                                style = MaterialTheme.typography.bodyLarge,
                                color = scheme.onSurface,
                                modifier = Modifier
                                    .heightIn(max = 260.dp)
                                    .verticalScroll(rememberScrollState())
                                    .padding(14.dp)
                                    .testTag("prompt_improve_result"),
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = { onEvent(ChatUiEvent.RequestImprovePrompt) },
                    enabled = !state.isPromptImproving && state.composerText.isNotBlank(),
                ) {
                    Text(stringResource(R.string.improve_retry))
                }
                TextButton(onClick = { onEvent(ChatUiEvent.DismissImprovedPrompt) }) {
                    Text(stringResource(R.string.improve_cancel))
                }
                Button(
                    onClick = { onEvent(ChatUiEvent.ApplyImprovedPrompt) },
                    enabled = state.improvedPromptDraft.isNotBlank() && !state.isPromptImproving,
                    modifier = Modifier.testTag("prompt_improve_accept"),
                ) {
                    Text(stringResource(R.string.improve_apply))
                }
            }
        }
    }
}
