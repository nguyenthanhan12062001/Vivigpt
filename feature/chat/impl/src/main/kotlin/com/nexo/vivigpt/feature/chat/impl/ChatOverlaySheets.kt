package com.nexo.vivigpt.feature.chat.impl

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.components.ViviDotLoading
import com.nexo.vivigpt.core.designsystem.components.ViviScallopShape
import com.nexo.vivigpt.core.designsystem.theme.LocalViviGlass
import com.nexo.vivigpt.core.designsystem.theme.ViviCyan
import com.nexo.vivigpt.core.designsystem.theme.ViviIndigo
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet
import com.nexo.vivigpt.core.model.MessageRole

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SideQuestionSheet(
    state: ChatUiState,
    onEvent: (ChatUiEvent) -> Unit,
    onCopied: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val glass = LocalViviGlass.current
    val clipboard = LocalClipboardManager.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scrollState = rememberScrollState()

    val spinTransition = rememberInfiniteTransition(label = "btwSpin")
    val spinAngle by spinTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(5500, easing = LinearEasing), RepeatMode.Restart),
        label = "btwAngle",
    )
    val spinFactor by animateFloatAsState(
        targetValue = if (state.isSideQuestionLoading) 1f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "btwFactor",
    )

    LaunchedEffect(state.sideQuestionTurns.size, state.sideQuestionTurns.lastOrNull()?.text?.length) {
        if (state.sideQuestionTurns.isNotEmpty()) {
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }

    ModalBottomSheet(
        onDismissRequest = { onEvent(ChatUiEvent.SetSideQuestionOpen(false)) },
        sheetState = sheetState,
        containerColor = scheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
                .padding(horizontal = 18.dp)
                .padding(bottom = 16.dp)
                .testTag("side_question_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(modifier = Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .graphicsLayer { rotationZ = spinAngle * spinFactor }
                            .clip(ViviScallopShape())
                            .background(ViviViolet.copy(alpha = 0.18f)),
                    )
                    Icon(
                        imageVector = Icons.Outlined.Forum,
                        contentDescription = null,
                        tint = ViviViolet,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.btw_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "${state.activeModelLabel} · ${stringResource(R.string.btw_private_badge)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (state.messages.isNotEmpty()) {
                            Icon(Icons.Outlined.Bolt, contentDescription = null, tint = ViviCyan, modifier = Modifier.size(14.dp))
                            Text(
                                text = stringResource(R.string.chat_btw_warm_prefix),
                                style = MaterialTheme.typography.labelSmall,
                                color = ViviCyan,
                                maxLines = 1,
                            )
                        }
                    }
                }
                if (state.sideQuestionTurns.isNotEmpty()) {
                    IconButton(onClick = { onEvent(ChatUiEvent.ClearSideQuestionHistory) }) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = stringResource(R.string.btw_clear),
                        )
                    }
                }
                IconButton(onClick = { onEvent(ChatUiEvent.SetSideQuestionOpen(false)) }) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.nav_back))
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth()
                    .heightIn(max = 340.dp)
                    .verticalScroll(scrollState)
                    .animateContentSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (state.sideQuestionTurns.isEmpty() && !state.isSideQuestionLoading) {
                    Text(
                        text = stringResource(R.string.btw_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                    )
                }
                state.sideQuestionTurns.forEach { turn ->
                    if (turn.role == MessageRole.USER) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = glass.userBubbleContainer,
                            ) {
                                Text(
                                    text = turn.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = glass.userBubbleContent,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                )
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (turn.isError) scheme.errorContainer else glass.glassSurfaceElevated,
                            border = BorderStroke(1.dp, glass.glassBorder),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (turn.isStreaming && turn.text.isBlank()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        ViviDotLoading(color = ViviViolet)
                                        Text(
                                            text = stringResource(R.string.msg_thinking_live),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = scheme.onSurfaceVariant,
                                        )
                                    }
                                } else {
                                    Text(
                                        text = turn.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (turn.isError) scheme.onErrorContainer else scheme.onSurface,
                                    )
                                }
                                if (!turn.isStreaming && turn.text.isNotBlank()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End,
                                    ) {
                                        FilledTonalButton(
                                            onClick = {
                                                clipboard.setText(AnnotatedString(turn.text))
                                                onCopied()
                                            },
                                        ) {
                                            Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(stringResource(R.string.msg_copy))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = state.sideQuestionInput,
                    onValueChange = { onEvent(ChatUiEvent.SideQuestionInputChanged(it)) },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.btw_input_hint),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    shape = RoundedCornerShape(26.dp),
                    maxLines = 3,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Send,
                    ),
                    keyboardActions = KeyboardActions(
                        onSend = { onEvent(ChatUiEvent.SubmitSideQuestion) },
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedBorderColor = glass.glassBorder,
                        unfocusedContainerColor = glass.glassSurfaceElevated,
                        focusedContainerColor = glass.glassSurfaceElevated,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("side_question_input"),
                )
                if (state.isSideQuestionLoading) {
                    IconButton(
                        onClick = { onEvent(ChatUiEvent.StopSideQuestion) },
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = scheme.error,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .testTag("side_question_stop"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Stop,
                            contentDescription = stringResource(R.string.chat_btw_stop),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                } else {
                    val canAsk = state.sideQuestionInput.isNotBlank()
                    IconButton(
                        onClick = { onEvent(ChatUiEvent.SubmitSideQuestion) },
                        enabled = canAsk,
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = ViviIndigo,
                            contentColor = Color.White,
                            disabledContainerColor = scheme.surfaceContainerHighest,
                            disabledContentColor = scheme.onSurfaceVariant,
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .testTag("side_question_send"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = stringResource(R.string.btw_ask),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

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
