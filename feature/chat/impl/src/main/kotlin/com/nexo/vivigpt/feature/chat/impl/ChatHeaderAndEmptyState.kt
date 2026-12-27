package com.nexo.vivigpt.feature.chat.impl

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.automirrored.outlined.CallSplit
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DataUsage
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.components.ViviBrandLogo
import com.nexo.vivigpt.core.designsystem.components.ViviGlassCard
import com.nexo.vivigpt.core.designsystem.components.ViviGlassIconButton
import com.nexo.vivigpt.core.designsystem.components.ViviScallopShape
import com.nexo.vivigpt.core.designsystem.theme.LocalViviGlass
import com.nexo.vivigpt.core.designsystem.theme.ViviCyan
import com.nexo.vivigpt.core.designsystem.theme.ViviIndigo
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet
import com.nexo.vivigpt.core.model.AiProviderKind
import com.nexo.vivigpt.core.model.SearchDepth
import com.nexo.vivigpt.core.model.ThinkingLevelOption

@Composable
internal fun ViviChatHeader(
    state: ChatUiState,
    onOpenDrawer: () -> Unit,
    onEvent: (ChatUiEvent) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val glass = LocalViviGlass.current
    var searchMenuOpen by remember { mutableStateOf(false) }
    var moreMenuOpen by remember { mutableStateOf(false) }
    var thinkingMenuOpen by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ViviGlassIconButton(
            onClick = onOpenDrawer,
            modifier = Modifier.testTag("drawer_toggle_button"),
        ) {
            Icon(
                imageVector = Icons.Filled.Menu,
                contentDescription = stringResource(R.string.nav_open_drawer),
                modifier = Modifier.size(20.dp),
            )
        }

        // Center Model Picker + Thinking Badge capsule
        Surface(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(50))
                .clickable { onEvent(ChatUiEvent.SetModelPickerOpen(true)) }
                .testTag("model_picker_button"),
            shape = RoundedCornerShape(50),
            color = glass.glassSurfaceElevated,
            border = BorderStroke(1.dp, glass.glassBorder),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (state.messages.isNotEmpty()) {
                    ViviBrandLogo(size = 20.dp, showOrbit = false)
                } else {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = ViviCyan,
                        modifier = Modifier.size(17.dp),
                    )
                }
                Text(
                    text = "${state.activeModelLabel} • ${state.activeBadgeLabel}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (state.settings.activeProvider != AiProviderKind.KILO_GATEWAY || state.activeModelSupportsThinking) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = scheme.primaryContainer.copy(alpha = 0.85f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { thinkingMenuOpen = true },
                    ) {
                        Text(
                            text = state.settings.thinkingLevel.name,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = scheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        )
                    }
                } else {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.chat_switch_model),
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            DropdownMenu(
                expanded = thinkingMenuOpen,
                onDismissRequest = { thinkingMenuOpen = false },
            ) {
                Text(
                    text = stringResource(R.string.chat_thinking_level),
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
                val options = if (state.settings.activeProvider == AiProviderKind.GEMINI_FREE_FIREBASE) {
                    listOf(ThinkingLevelOption.LOW, ThinkingLevelOption.MEDIUM, ThinkingLevelOption.HIGH)
                } else {
                    ThinkingLevelOption.entries
                }
                options.forEach { level ->
                    DropdownMenuItem(
                        text = { Text(localizedThinkingLabel(level)) },
                        trailingIcon = {
                            if (state.settings.thinkingLevel == level) {
                                Icon(Icons.Filled.Check, contentDescription = null, tint = scheme.primary)
                            }
                        },
                        onClick = {
                            thinkingMenuOpen = false
                            onEvent(ChatUiEvent.SetThinkingLevel(level))
                        },
                    )
                }
            }
        }

        // Globe Search Depth button
        Box {
            val depthActive = state.settings.searchDepth != SearchDepth.OFF &&
                state.settings.searchDepth != SearchDepth.AUTO
            ViviGlassIconButton(
                onClick = { searchMenuOpen = true },
                containerColor = if (depthActive) scheme.primaryContainer else glass.glassSurfaceElevated,
                contentColor = if (depthActive) scheme.onPrimaryContainer else scheme.onSurface,
                modifier = Modifier.testTag("search_depth_button"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.TravelExplore,
                    contentDescription = stringResource(R.string.chat_search_depth),
                    modifier = Modifier.size(20.dp),
                )
            }
            DropdownMenu(
                expanded = searchMenuOpen,
                onDismissRequest = { searchMenuOpen = false },
            ) {
                SearchDepth.entries.forEach { depth ->
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(localizedSearchDepthTitle(depth), style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    localizedSearchDepthDesc(depth),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                        },
                        trailingIcon = {
                            if (state.settings.searchDepth == depth) {
                                Icon(Icons.Filled.Check, contentDescription = null, tint = scheme.primary)
                            }
                        },
                        onClick = {
                            searchMenuOpen = false
                            onEvent(ChatUiEvent.SetSearchDepth(depth))
                        },
                    )
                }
            }
        }

        // Overflow menu button
        Box {
            ViviGlassIconButton(
                onClick = { moreMenuOpen = true },
                modifier = Modifier.testTag("chat_more_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.MoreVert,
                    contentDescription = stringResource(R.string.chat_more_options),
                    modifier = Modifier.size(20.dp),
                )
            }
            DropdownMenu(
                expanded = moreMenuOpen,
                onDismissRequest = { moreMenuOpen = false },
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.chat_side_question_menu)) },
                    leadingIcon = { Icon(Icons.Outlined.Forum, contentDescription = null) },
                    onClick = {
                        moreMenuOpen = false
                        onEvent(ChatUiEvent.SetSideQuestionOpen(true))
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.chat_agents_title)) },
                    leadingIcon = { Icon(Icons.Outlined.PersonOutline, contentDescription = null) },
                    onClick = {
                        moreMenuOpen = false
                        onEvent(ChatUiEvent.SetAgentsSheetOpen(true))
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.chat_personalize)) },
                    leadingIcon = { Icon(Icons.Outlined.Tune, contentDescription = null) },
                    onClick = {
                        moreMenuOpen = false
                        onEvent(ChatUiEvent.SetPersonalizationOpen(true))
                    },
                )
                val citationsCount = state.allSessionCitations.size
                DropdownMenuItem(
                    text = {
                        Text(
                            if (citationsCount > 0) {
                                stringResource(R.string.chat_sources_library_count, citationsCount)
                            } else {
                                stringResource(R.string.chat_sources_library)
                            },
                        )
                    },
                    leadingIcon = { Icon(Icons.Outlined.Link, contentDescription = null) },
                    enabled = citationsCount > 0,
                    onClick = {
                        moreMenuOpen = false
                        onEvent(ChatUiEvent.SetSourcesLibraryOpen(true))
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.chat_find_in_chat)) },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    enabled = state.messages.isNotEmpty(),
                    onClick = {
                        moreMenuOpen = false
                        onEvent(ChatUiEvent.ToggleFindBar(true))
                    },
                )
                if (state.sessionId != null) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                stringResource(
                                    if (state.isPinned) R.string.chat_unpin_conversation
                                    else R.string.chat_pin_conversation,
                                ),
                            )
                        },
                        leadingIcon = { Icon(Icons.Outlined.PushPin, contentDescription = null) },
                        onClick = {
                            moreMenuOpen = false
                            onEvent(ChatUiEvent.TogglePinCurrentSession)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.chat_fork_conversation)) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Outlined.CallSplit, contentDescription = null) },
                        onClick = {
                            moreMenuOpen = false
                            onEvent(ChatUiEvent.ForkCurrentSession)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.chat_context_title)) },
                        leadingIcon = { Icon(Icons.Outlined.DataUsage, contentDescription = null) },
                        onClick = {
                            moreMenuOpen = false
                            onEvent(ChatUiEvent.ToggleContextDialog(true))
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.chat_archive_conversation)) },
                        leadingIcon = { Icon(Icons.Outlined.Archive, contentDescription = null) },
                        onClick = {
                            moreMenuOpen = false
                            onEvent(ChatUiEvent.ArchiveCurrentSession)
                        },
                    )
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.chat_clear_chat)) },
                    leadingIcon = { Icon(Icons.Outlined.Refresh, contentDescription = null) },
                    onClick = {
                        moreMenuOpen = false
                        onEvent(ChatUiEvent.ClearCurrentSession)
                    },
                )
            }
        }
    }
}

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

    val explainPrompt = stringResource(R.string.chat_starter_explain_prompt)
    val ideasPrompt = stringResource(R.string.chat_starter_ideas_prompt)
    val draftPrompt = stringResource(R.string.chat_starter_draft_prompt)
    val analyzePrompt = stringResource(R.string.chat_starter_deep_analyze_prompt)

    val defaultStarters = listOf(
        Triple(Icons.Outlined.School, stringResource(R.string.chat_starter_explain), explainPrompt),
        Triple(Icons.Outlined.Lightbulb, stringResource(R.string.chat_starter_ideas), ideasPrompt),
        Triple(Icons.Outlined.EditNote, stringResource(R.string.chat_starter_draft), draftPrompt),
        Triple(Icons.Outlined.Analytics, stringResource(R.string.chat_starter_deep_analyze), analyzePrompt),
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
                ViviBrandLogo(size = 84.dp, showOrbit = true)
                Spacer(Modifier.height(14.dp))
                val heroTitle = state.activeAgent?.name?.let { androidx.compose.ui.text.AnnotatedString(it) }
                    ?: buildAnnotatedString {
                        withStyle(SpanStyle(color = scheme.onBackground, fontWeight = FontWeight.Bold)) {
                            append("Vivi")
                        }
                        withStyle(
                            SpanStyle(
                                brush = Brush.linearGradient(listOf(ViviViolet, ViviCyan)),
                                fontWeight = FontWeight.Bold,
                            ),
                        ) {
                            append("Gpt")
                        }
                    }
                Text(
                    text = heroTitle,
                    style = MaterialTheme.typography.displayMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = state.activeAgent?.description?.takeIf { it.isNotBlank() }
                        ?: stringResource(R.string.brand_tagline),
                    style = MaterialTheme.typography.bodyLarge,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
                Spacer(Modifier.height(14.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 16.dp),
                ) {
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
                        color = glass.glassSurfaceElevated,
                        border = BorderStroke(1.dp, glass.glassBorder),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable { personaMenuOpen = true }
                            .testTag("personalization_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PersonOutline,
                                contentDescription = null,
                                tint = scheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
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
                                    .size(16.dp)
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
                val activeAgent = state.activeAgent
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (activeAgent != null) scheme.primaryContainer.copy(alpha = 0.5f) else glass.glassSurfaceElevated,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (activeAgent != null) scheme.primary else glass.glassBorder,
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable { onEvent(ChatUiEvent.SetAgentsSheetOpen(true)) }
                        .testTag("empty_agent_chip"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SmartToy,
                            contentDescription = null,
                            tint = if (activeAgent != null) scheme.primary else ViviCyan,
                            modifier = Modifier.size(18.dp),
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
                if (missingCredentials) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = scheme.errorContainer.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, scheme.error.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onNavigateToProviders)
                            .testTag("empty_configure_key_cta"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Key,
                                contentDescription = null,
                                tint = scheme.onErrorContainer,
                                modifier = Modifier.size(18.dp),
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
                                color = glass.glassSurfaceElevated,
                                border = BorderStroke(1.dp, glass.glassBorder),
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
                            .widthIn(max = 560.dp)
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
                                    val waveWash = starterWaveWash(idx)
                                    ViviGlassCard(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .heightIn(min = 108.dp)
                                            .testTag("starter_card_$idx"),
                                        shape = RoundedCornerShape(22.dp),
                                        containerColor = glass.glassSurfaceElevated,
                                        borderColor = accent.copy(alpha = 0.24f),
                                        onClick = { onEvent(ChatUiEvent.PrefillPrompt(prompt)) },
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .drawBehind {
                                                    val w = size.width
                                                    val h = size.height
                                                    drawRect(
                                                        brush = Brush.linearGradient(
                                                            colors = listOf(
                                                                accent.copy(alpha = 0.14f),
                                                                Color.Transparent,
                                                            ),
                                                        ),
                                                    )
                                                    val wave = Path().apply {
                                                        moveTo(w * 0.42f, h)
                                                        quadraticTo(w * 0.62f, h * 0.46f, w, h * 0.36f)
                                                        lineTo(w, h)
                                                        close()
                                                    }
                                                    drawPath(wave, color = waveWash)
                                                }
                                                .padding(horizontal = 16.dp, vertical = 14.dp),
                                        ) {
                                            Column(
                                                modifier = Modifier.fillMaxSize(),
                                                verticalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                Icon(
                                                    imageVector = icon,
                                                    contentDescription = null,
                                                    tint = accent,
                                                    modifier = Modifier.size(30.dp),
                                                )
                                                Spacer(Modifier.height(14.dp))
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Text(
                                                        text = label,
                                                        style = MaterialTheme.typography.titleMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                    Icon(
                                                        imageVector = Icons.Outlined.ChevronRight,
                                                        contentDescription = null,
                                                        tint = scheme.onSurface.copy(alpha = 0.7f),
                                                        modifier = Modifier.size(20.dp),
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
            }
        }

        if (wideLayout) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 1040.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 32.dp, vertical = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(32.dp),
            ) {
                Box(Modifier.weight(0.95f)) { heroBlock() }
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
                Spacer(Modifier.height(26.dp))
                startersBlock()
            }
        }
    }
}

private fun starterTintColor(index: Int): Color = when (index % 4) {
    0 -> Color(0xFFB388FF)
    1 -> Color(0xFF60D5FF)
    2 -> Color(0xFF4CE0B3)
    else -> Color(0xFF9F7AEA)
}

private fun starterWaveWash(index: Int): Color = when (index % 4) {
    0 -> Color(0xFF6C4AE8).copy(alpha = 0.24f)
    1 -> Color(0xFF2B6CB0).copy(alpha = 0.28f)
    2 -> Color(0xFF1F7A8C).copy(alpha = 0.26f)
    else -> Color(0xFF5B3FD9).copy(alpha = 0.28f)
}

@Composable
private fun localizedPersonalizeName(id: String): String = when (id) {
    "concise" -> stringResource(R.string.chat_personalize_concise)
    "tutor" -> stringResource(R.string.chat_personalize_tutor)
    "coder" -> stringResource(R.string.chat_personalize_coder)
    else -> stringResource(R.string.chat_personalize_default)
}

@Composable
private fun localizedPersonalizeDesc(id: String): String = when (id) {
    "concise" -> stringResource(R.string.chat_personalize_concise_desc)
    "tutor" -> stringResource(R.string.chat_personalize_tutor_desc)
    "coder" -> stringResource(R.string.chat_personalize_coder_desc)
    else -> stringResource(R.string.chat_personalize_default_desc)
}

@Composable
private fun localizedThinkingLabel(level: ThinkingLevelOption): String = when (level) {
    ThinkingLevelOption.OFF -> stringResource(R.string.chat_thinking_off)
    ThinkingLevelOption.MINIMAL -> stringResource(R.string.chat_thinking_minimal)
    ThinkingLevelOption.LOW -> stringResource(R.string.chat_thinking_low)
    ThinkingLevelOption.MEDIUM -> stringResource(R.string.chat_thinking_medium)
    ThinkingLevelOption.HIGH -> stringResource(R.string.chat_thinking_high)
    ThinkingLevelOption.XHIGH -> "XHigh"
    ThinkingLevelOption.MAX -> "Max"
}

@Composable
internal fun localizedSearchDepthTitle(depth: SearchDepth): String = when (depth) {
    SearchDepth.OFF -> stringResource(R.string.chat_search_depth_off)
    SearchDepth.INSTANT -> stringResource(R.string.chat_search_depth_instant)
    SearchDepth.AUTO -> stringResource(R.string.chat_search_depth_auto)
    SearchDepth.DEEP -> stringResource(R.string.chat_search_depth_deep)
    SearchDepth.DEEP_RESEARCH -> stringResource(R.string.chat_search_depth_research)
    SearchDepth.MAX_RESEARCH -> stringResource(R.string.chat_search_depth_max)
}

@Composable
private fun localizedSearchDepthDesc(depth: SearchDepth): String = when (depth) {
    SearchDepth.OFF -> stringResource(R.string.chat_search_depth_off_desc)
    SearchDepth.INSTANT -> stringResource(R.string.chat_search_depth_instant_desc)
    SearchDepth.AUTO -> stringResource(R.string.chat_search_depth_auto_desc)
    SearchDepth.DEEP -> stringResource(R.string.chat_search_depth_deep_desc)
    SearchDepth.DEEP_RESEARCH -> stringResource(R.string.chat_search_depth_research_desc)
    SearchDepth.MAX_RESEARCH -> stringResource(R.string.chat_search_depth_max_desc)
}

@Composable
internal fun PersonalizationPickerDialog(
    selectedId: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.chat_personalize)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PersonalizationPresets.all.forEach { preset ->
                    val selected = preset.id == selectedId
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) scheme.secondaryContainer else scheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                onSelect(preset.id)
                                onDismiss()
                            },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = localizedPersonalizeName(preset.id),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = localizedPersonalizeDesc(preset.id),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                            if (selected) {
                                Icon(Icons.Filled.Check, contentDescription = null, tint = scheme.primary)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.msg_compaction_close))
            }
        },
    )
}
