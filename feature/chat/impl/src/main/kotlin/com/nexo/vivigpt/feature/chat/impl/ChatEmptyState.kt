package com.nexo.vivigpt.feature.chat.impl

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.components.ViviBrandLogo
import com.nexo.vivigpt.core.designsystem.theme.LocalViviGlass
import com.nexo.vivigpt.core.designsystem.theme.ViviCyan
import com.nexo.vivigpt.core.designsystem.theme.ViviIndigo
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet
import com.nexo.vivigpt.core.model.AiProviderKind
import java.util.Calendar

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ViviChatEmptyState(
    state: ChatUiState,
    onEvent: (ChatUiEvent) -> Unit,
    onNavigateToProviders: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val glass = LocalViviGlass.current
    val imeVisible = WindowInsets.isImeVisible
    var personaMenuOpen by remember { mutableStateOf(false) }

    val draftPrompt = stringResource(R.string.chat_starter_draft_prompt)
    val analyzePrompt = stringResource(R.string.chat_starter_deep_analyze_prompt)
    val codePrompt = stringResource(R.string.chat_starter_code_prompt)
    val planPrompt = stringResource(R.string.chat_starter_plan_prompt)

    val defaultStarters = listOf(
        Triple(Icons.Outlined.EditNote, stringResource(R.string.chat_starter_draft), draftPrompt),
        Triple(Icons.Outlined.Analytics, stringResource(R.string.chat_starter_deep_analyze), analyzePrompt),
        Triple(Icons.Outlined.Code, stringResource(R.string.chat_starter_code), codePrompt),
        Triple(Icons.Outlined.AutoAwesome, stringResource(R.string.chat_starter_plan), planPrompt),
    )
    val agentStarters = state.activeAgent?.starterPrompts
        ?.map { it.trim() }
        ?.filter { it.isNotEmpty() }
        ?.take(4)
        .orEmpty()
    val starters = if (agentStarters.isNotEmpty()) {
        agentStarters.mapIndexed { idx, promptText ->
            val icon = defaultStarters.getOrElse(idx) { defaultStarters.first() }.first
            Triple(icon, promptText.take(28), promptText)
        }
    } else {
        defaultStarters
    }
    val missingCredentials = when (state.settings.activeProvider) {
        AiProviderKind.GEMINI_BYOK -> state.settings.geminiByokKey.isBlank()
        AiProviderKind.OPENAI_COMPAT, AiProviderKind.ANTHROPIC_COMPAT -> state.settings.customEndpoints.isEmpty()
        else -> false
    }

    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val greetingText = when {
        state.activeAgent != null -> state.activeAgent!!.name
        hour in 5..11 -> stringResource(R.string.chat_greeting_morning)
        hour in 12..17 -> stringResource(R.string.chat_greeting_afternoon)
        else -> stringResource(R.string.chat_greeting_evening)
    }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        val wideLayout = maxWidth >= 720.dp && maxWidth > maxHeight * 1.15f
        val heroBlock: @Composable () -> Unit = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth(),
            ) {
                ViviBrandLogo(size = 52.dp, showOrbit = true)
                Spacer(Modifier.height(12.dp))
                Text(
                    text = greetingText,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onBackground,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
                val subtitle = state.activeAgent?.description?.takeIf { it.isNotBlank() }
                if (subtitle != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 28.dp),
                    )
                }
            }
        }

        val startersBlock: @Composable () -> Unit = {
            AnimatedVisibility(
                visible = state.composerText.isBlank(),
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                AnimatedContent(
                    targetState = imeVisible,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "starterMode",
                ) { compact ->
                    if (compact) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            starters.forEachIndexed { idx, (icon, label, prompt) ->
                                val accent = starterTintColor(idx)
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = scheme.surfaceContainerLow,
                                    border = BorderStroke(0.5.dp, glass.glassBorder),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(50))
                                        .clickable { onEvent(ChatUiEvent.PrefillPrompt(prompt)) },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                                        Text(label, style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 520.dp)
                                .padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            starters.chunked(2).forEachIndexed { rowIdx, pair ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(IntrinsicSize.Min),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    pair.forEachIndexed { colIdx, (icon, label, prompt) ->
                                        val idx = rowIdx * 2 + colIdx
                                        val accent = starterTintColor(idx)
                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = scheme.surfaceContainerLow,
                                            border = BorderStroke(0.5.dp, glass.glassBorder),
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                                .heightIn(min = 76.dp)
                                                .clip(RoundedCornerShape(16.dp))
                                                .clickable { onEvent(ChatUiEvent.PrefillPrompt(prompt)) }
                                                .testTag("starter_card_$idx"),
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Icon(
                                                    imageVector = icon,
                                                    contentDescription = null,
                                                    tint = accent,
                                                    modifier = Modifier.size(20.dp),
                                                )
                                                Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Medium,
                                                    color = scheme.onSurface,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        val quickContextPills: @Composable () -> Unit = {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 16.dp),
            ) {
                val activeAgent = state.activeAgent
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (activeAgent != null) scheme.primaryContainer.copy(alpha = 0.55f) else scheme.surfaceContainerLow,
                    border = BorderStroke(0.5.dp, if (activeAgent != null) scheme.primary.copy(alpha = 0.5f) else glass.glassBorder),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable { onEvent(ChatUiEvent.SetAgentsSheetOpen(true)) }
                        .testTag("empty_agent_chip"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SmartToy,
                            contentDescription = null,
                            tint = if (activeAgent != null) scheme.primary else ViviCyan,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = activeAgent?.name ?: stringResource(R.string.chat_agents_title),
                            style = MaterialTheme.typography.labelLarge,
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Box {
                    val activePreset = PersonalizationPresets.all
                        .firstOrNull { it.id == state.settings.personalizationId }
                        ?: PersonalizationPresets.all.first()
                    val chevronRotation by animateFloatAsState(
                        targetValue = if (personaMenuOpen) 180f else 0f,
                        label = "personaChevron",
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = scheme.surfaceContainerLow,
                        border = BorderStroke(0.5.dp, glass.glassBorder),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable { personaMenuOpen = true }
                            .testTag("personalization_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PersonOutline,
                                contentDescription = null,
                                tint = scheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = if (activePreset.id == "default") {
                                    stringResource(R.string.chat_personalize)
                                } else {
                                    localizedPersonalizeName(activePreset.id)
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = scheme.onSurface,
                            )
                            Icon(
                                imageVector = Icons.Filled.KeyboardArrowDown,
                                contentDescription = null,
                                tint = scheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(15.dp)
                                    .graphicsLayer { rotationZ = chevronRotation },
                            )
                        }
                    }
                    DropdownMenu(
                        expanded = personaMenuOpen,
                        onDismissRequest = { personaMenuOpen = false },
                        shape = RoundedCornerShape(20.dp),
                        containerColor = scheme.surfaceContainerHigh,
                    ) {
                        PersonalizationPresets.all.forEach { preset ->
                            val selected = state.settings.personalizationId == preset.id
                            DropdownMenuItem(
                                text = {
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = localizedPersonalizeName(preset.id),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (selected) scheme.onSecondaryContainer else scheme.onSurface,
                                        )
                                        Text(
                                            text = localizedPersonalizeDesc(preset.id),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (selected) {
                                                scheme.onSecondaryContainer.copy(alpha = 0.8f)
                                            } else {
                                                scheme.onSurfaceVariant
                                            },
                                        )
                                    }
                                },
                                trailingIcon = {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            tint = scheme.onSecondaryContainer,
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .then(
                                        if (selected) {
                                            Modifier.background(scheme.secondaryContainer.copy(alpha = 0.72f))
                                        } else {
                                            Modifier
                                        },
                                    ),
                                onClick = {
                                    personaMenuOpen = false
                                    onEvent(ChatUiEvent.SetPersonalization(preset.id))
                                },
                            )
                        }
                    }
                }

                if (missingCredentials) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = scheme.errorContainer.copy(alpha = 0.72f),
                        border = BorderStroke(0.5.dp, scheme.error.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onNavigateToProviders)
                            .testTag("empty_configure_key_cta"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Key,
                                contentDescription = null,
                                tint = scheme.onErrorContainer,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = stringResource(R.string.chat_configure_provider_cta),
                                style = MaterialTheme.typography.labelLarge,
                                color = scheme.onErrorContainer,
                            )
                        }
                    }
                }
            }
        }

        if (wideLayout) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 1000.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 32.dp, vertical = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(32.dp),
            ) {
                Column(
                    modifier = Modifier.weight(0.95f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    heroBlock()
                    quickContextPills()
                }
                Box(Modifier.weight(1.05f)) { startersBlock() }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                heroBlock()
                Spacer(Modifier.height(22.dp))
                startersBlock()
                Spacer(Modifier.height(16.dp))
                quickContextPills()
            }
        }
    }
}

private fun starterTintColor(index: Int): Color = when (index % 4) {
    0 -> ViviIndigo
    1 -> ViviCyan
    2 -> Color(0xFF22C55E)
    else -> ViviViolet
}
