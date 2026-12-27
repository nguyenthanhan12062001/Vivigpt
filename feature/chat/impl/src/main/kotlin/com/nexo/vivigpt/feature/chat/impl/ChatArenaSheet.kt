package com.nexo.vivigpt.feature.chat.impl

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.theme.LocalViviGlass
import com.nexo.vivigpt.core.designsystem.theme.ViviCyan
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet
import com.nexo.vivigpt.core.model.AiProviderKind
import com.nexo.vivigpt.core.model.DefaultModelCatalog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChatArenaSheet(
    state: ChatUiState,
    onEvent: (ChatUiEvent) -> Unit,
) {
    val arena = state.arena
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val availableCandidates = remember(state.settings, state.kiloCatalogModels, state.discoveredGeminiModels) {
        buildArenaCandidates(state)
    }

    ModalBottomSheet(
        onDismissRequest = { onEvent(ChatUiEvent.CloseArena) },
        sheetState = sheetState,
        containerColor = scheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        BackHandler { onEvent(ChatUiEvent.CloseArena) }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Outlined.CompareArrows, contentDescription = null, tint = ViviViolet)
                    Text(
                        text = stringResource(R.string.arena_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
                IconButton(onClick = { onEvent(ChatUiEvent.CloseArena) }) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.nav_back))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ArenaModelSelectorButton(
                    label = stringResource(R.string.arena_model_a),
                    selectedModel = arena.modelA,
                    candidates = availableCandidates,
                    onSelect = { prov, mod ->
                        onEvent(ChatUiEvent.SelectArenaModels(prov, mod, arena.providerB, arena.modelB))
                    },
                    modifier = Modifier.weight(1f),
                )
                ArenaModelSelectorButton(
                    label = stringResource(R.string.arena_model_b),
                    selectedModel = arena.modelB,
                    candidates = availableCandidates,
                    onSelect = { prov, mod ->
                        onEvent(ChatUiEvent.SelectArenaModels(arena.providerA, arena.modelA, prov, mod))
                    },
                    modifier = Modifier.weight(1f),
                )
            }

            OutlinedTextField(
                value = arena.prompt,
                onValueChange = { onEvent(ChatUiEvent.SetArenaPrompt(it)) },
                placeholder = { Text(stringResource(R.string.arena_prompt_hint)) },
                maxLines = 4,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("arena_prompt_input"),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { onEvent(ChatUiEvent.RunArenaComparison) },
                    enabled = arena.prompt.isNotBlank() && !arena.isRunning,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("arena_run_button"),
                ) {
                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.arena_run_btn))
                }
                if (arena.isRunning) {
                    OutlinedButton(
                        onClick = { onEvent(ChatUiEvent.StopArenaComparison) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Icon(Icons.Outlined.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.composer_stop_generation))
                    }
                }
            }

            if (arena.isRunning) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (arena.responseA.isNotBlank() || arena.responseB.isNotBlank() || arena.errorA != null || arena.errorB != null) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val sideBySide = maxWidth >= 600.dp
                    if (sideBySide) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            ArenaColumnCard(
                                title = arena.modelA,
                                body = arena.responseA,
                                error = arena.errorA,
                                isWinner = arena.winnerSide == 0,
                                canPick = !arena.isRunning && arena.responseA.isNotBlank(),
                                onPick = { onEvent(ChatUiEvent.PickArenaWinner(0)) },
                                modifier = Modifier.weight(1f),
                            )
                            ArenaColumnCard(
                                title = arena.modelB,
                                body = arena.responseB,
                                error = arena.errorB,
                                isWinner = arena.winnerSide == 1,
                                canPick = !arena.isRunning && arena.responseB.isNotBlank(),
                                onPick = { onEvent(ChatUiEvent.PickArenaWinner(1)) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            ArenaColumnCard(
                                title = arena.modelA,
                                body = arena.responseA,
                                error = arena.errorA,
                                isWinner = arena.winnerSide == 0,
                                canPick = !arena.isRunning && arena.responseA.isNotBlank(),
                                onPick = { onEvent(ChatUiEvent.PickArenaWinner(0)) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            ArenaColumnCard(
                                title = arena.modelB,
                                body = arena.responseB,
                                error = arena.errorB,
                                isWinner = arena.winnerSide == 1,
                                canPick = !arena.isRunning && arena.responseB.isNotBlank(),
                                onPick = { onEvent(ChatUiEvent.PickArenaWinner(1)) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArenaModelSelectorButton(
    label: String,
    selectedModel: String,
    candidates: List<Triple<AiProviderKind, String, String>>,
    onSelect: (AiProviderKind, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        OutlinedButton(
            onClick = { open = true },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
        ) {
            Column(horizontalAlignment = Alignment.Start, modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = selectedModel,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            candidates.forEach { (provider, modelId, display) ->
                DropdownMenuItem(
                    text = { Text("$display (${provider.name.substringBefore('_')})", maxLines = 1) },
                    onClick = {
                        open = false
                        onSelect(provider, modelId)
                    },
                )
            }
        }
    }
}

@Composable
private fun ArenaColumnCard(
    title: String,
    body: String,
    error: String?,
    isWinner: Boolean,
    canPick: Boolean,
    onPick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val glass = LocalViviGlass.current
    val context = LocalContext.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = if (isWinner) scheme.primaryContainer.copy(alpha = 0.25f) else glass.glassSurfaceElevated,
        border = BorderStroke(1.dp, if (isWinner) ViviCyan else glass.glassBorder),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (isWinner) {
                    Icon(Icons.Filled.Check, contentDescription = null, tint = ViviCyan)
                }
            }
            if (!error.isNullOrBlank()) {
                Text(text = error, style = MaterialTheme.typography.bodySmall, color = scheme.error)
            } else {
                MarkdownResponseBody(
                    markdown = body.ifBlank { "…" },
                    textColor = scheme.onSurface,
                    headerTint = glass.tableHeaderContainer,
                    onCopyCode = { code ->
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Code", code))
                    },
                )
            }
            if (canPick) {
                FilledTonalButton(
                    onClick = onPick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.arena_pick_winner))
                }
            }
        }
    }
}

private fun buildArenaCandidates(state: ChatUiState): List<Triple<AiProviderKind, String, String>> {
    val list = mutableListOf<Triple<AiProviderKind, String, String>>()
    if (state.settings.geminiByokEnabled && state.settings.geminiByokKey.isNotBlank()) {
        val modelId = state.settings.geminiByokModelId.ifBlank { "gemini-2.5-flash" }
        list += Triple(AiProviderKind.GEMINI_BYOK, modelId, modelId)
        DefaultModelCatalog.geminiByokModels.take(3).forEach { m ->
            if (m.id != modelId) list += Triple(AiProviderKind.GEMINI_BYOK, m.id, m.displayName)
        }
    }
    if (state.firebaseBuildEnabled && state.settings.firebaseFreeEnabled) {
        list += Triple(AiProviderKind.GEMINI_FREE_FIREBASE, "gemini-4-hydrogen", "Gemini 4 Hydrogen (Free)")
    }
    state.settings.customEndpoints.forEach { ep ->
        val kind = if (ep.isAnthropic) AiProviderKind.ANTHROPIC_COMPAT else AiProviderKind.OPENAI_COMPAT
        list += Triple(kind, ep.modelId, ep.name.ifBlank { ep.modelId })
    }
    state.kiloCatalogModels.take(8).forEach { k ->
        list += Triple(AiProviderKind.KILO_GATEWAY, k.id, k.displayName)
    }
    return list.distinctBy { "${it.first.name}:${it.second}" }
}
