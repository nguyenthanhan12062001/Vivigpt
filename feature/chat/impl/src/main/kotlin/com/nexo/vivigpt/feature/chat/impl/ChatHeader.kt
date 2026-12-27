package com.nexo.vivigpt.feature.chat.impl

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.CallSplit
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.DataUsage
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.theme.LocalViviGlass
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet
import com.nexo.vivigpt.core.model.SearchDepth
import com.nexo.vivigpt.core.model.ThinkingLevelOption

@Composable
internal fun ViviChatHeader(
    state: ChatUiState,
    isScrolled: Boolean = false,
    onOpenDrawer: () -> Unit,
    onEvent: (ChatUiEvent) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val glass = LocalViviGlass.current
    var searchMenuOpen by remember { mutableStateOf(false) }
    var thinkingMenuOpen by remember { mutableStateOf(false) }
    var moreMenuOpen by remember { mutableStateOf(false) }

    val headerContainer by animateColorAsState(
        targetValue = if (isScrolled) glass.glassSurfaceElevated.copy(alpha = 0.90f) else Color.Transparent,
        animationSpec = tween(180),
        label = "headerSurface",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(headerContainer),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(
                onClick = onOpenDrawer,
                modifier = Modifier.testTag("drawer_toggle_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Menu,
                    contentDescription = stringResource(R.string.nav_open_drawer),
                    tint = scheme.onSurface,
                    modifier = Modifier.size(22.dp),
                )
            }

            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable { onEvent(ChatUiEvent.SetModelPickerOpen(true)) }
                            .testTag("model_picker_button"),
                        shape = RoundedCornerShape(50),
                        color = if (isScrolled) scheme.surfaceContainerHigh.copy(alpha = 0.72f) else scheme.surfaceContainerLow.copy(alpha = 0.76f),
                        border = BorderStroke(0.5.dp, glass.glassBorder),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = state.activeModelLabel,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 175.dp),
                            )
                            Icon(
                                imageVector = Icons.Filled.KeyboardArrowDown,
                                contentDescription = stringResource(R.string.chat_switch_model),
                                tint = scheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }

                    if (state.isTemporaryChat) {
                        val dashColor = ViviViolet.copy(alpha = 0.7f)
                        Box(
                            modifier = Modifier
                                .drawBehind {
                                    drawRoundRect(
                                        color = dashColor,
                                        cornerRadius = CornerRadius(12.dp.toPx()),
                                        style = Stroke(
                                            width = 1.dp.toPx(),
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f),
                                        ),
                                    )
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("header_temp_badge"),
                        ) {
                            Text(
                                text = stringResource(R.string.chat_temp_badge),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = ViviViolet,
                            )
                        }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { onEvent(ChatUiEvent.StartNewChat) },
                    modifier = Modifier.testTag("header_new_chat_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = stringResource(R.string.chat_new_chat),
                        tint = scheme.onSurface,
                        modifier = Modifier.size(22.dp),
                    )
                }

                Box {
                    IconButton(
                        onClick = { moreMenuOpen = true },
                        modifier = Modifier.testTag("chat_more_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = stringResource(R.string.chat_more_options),
                            tint = scheme.onSurface,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = moreMenuOpen,
                        onDismissRequest = { moreMenuOpen = false },
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    "${stringResource(R.string.chat_search_depth)}: ${localizedSearchDepthTitle(state.settings.searchDepth)}",
                                )
                            },
                            leadingIcon = { Icon(Icons.Outlined.TravelExplore, contentDescription = null) },
                            onClick = {
                                moreMenuOpen = false
                                searchMenuOpen = true
                            },
                        )
                        DropdownMenuItem(
                            text = {
                                val label = if (state.activeModelSupportsThinking) {
                                    localizedThinkingLabel(state.effectiveThinkingLevel)
                                } else {
                                    stringResource(R.string.chat_thinking_off)
                                }
                                Text("${stringResource(R.string.chat_thinking_level)}: $label")
                            },
                            leadingIcon = { Icon(Icons.Outlined.Psychology, contentDescription = null) },
                            enabled = state.activeModelSupportsThinking && state.activeSupportedThinkingLevels.isNotEmpty(),
                            onClick = {
                                moreMenuOpen = false
                                thinkingMenuOpen = true
                            },
                        )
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
                            text = { Text(stringResource(R.string.chat_arena_menu)) },
                            leadingIcon = { Icon(Icons.Outlined.CompareArrows, contentDescription = null) },
                            onClick = {
                                moreMenuOpen = false
                                onEvent(ChatUiEvent.OpenArena())
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.chat_branch_tree_menu)) },
                            leadingIcon = { Icon(Icons.Outlined.AccountTree, contentDescription = null) },
                            enabled = state.messages.isNotEmpty(),
                            onClick = {
                                moreMenuOpen = false
                                onEvent(ChatUiEvent.SetBranchTreeOpen(true))
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.chat_voice_live_menu)) },
                            leadingIcon = { Icon(Icons.Outlined.GraphicEq, contentDescription = null) },
                            onClick = {
                                moreMenuOpen = false
                                onEvent(ChatUiEvent.SetRealtimeVoiceOpen(true))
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
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.chat_temp_badge)) },
                            leadingIcon = { Icon(Icons.Outlined.VisibilityOff, contentDescription = null) },
                            trailingIcon = {
                                if (state.isTemporaryChat) {
                                    Icon(Icons.Filled.Check, contentDescription = null, tint = scheme.primary)
                                }
                            },
                            onClick = {
                                moreMenuOpen = false
                                onEvent(ChatUiEvent.ToggleTemporaryChat())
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
                    DropdownMenu(
                        expanded = thinkingMenuOpen,
                        onDismissRequest = { thinkingMenuOpen = false },
                    ) {
                        state.activeSupportedThinkingLevels.forEach { level ->
                            DropdownMenuItem(
                                text = { Text(localizedThinkingLabel(level), style = MaterialTheme.typography.bodyMedium) },
                                trailingIcon = {
                                    if (state.effectiveThinkingLevel == level) {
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
            }
        }
        if (isScrolled) {
            HorizontalDivider(thickness = 0.5.dp, color = glass.glassBorder)
        }
    }
}

@Composable
internal fun localizedThinkingLabel(level: ThinkingLevelOption): String = when (level) {
    ThinkingLevelOption.OFF -> stringResource(R.string.chat_thinking_off)
    ThinkingLevelOption.MINIMAL -> stringResource(R.string.chat_thinking_minimal)
    ThinkingLevelOption.LOW -> stringResource(R.string.chat_thinking_low)
    ThinkingLevelOption.MEDIUM -> stringResource(R.string.chat_thinking_medium)
    ThinkingLevelOption.HIGH -> stringResource(R.string.chat_thinking_high)
    ThinkingLevelOption.XHIGH -> stringResource(R.string.chat_thinking_xhigh)
    ThinkingLevelOption.MAX -> stringResource(R.string.chat_thinking_max)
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
