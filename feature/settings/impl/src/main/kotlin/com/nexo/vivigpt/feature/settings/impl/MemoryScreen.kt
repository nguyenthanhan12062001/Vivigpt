package com.nexo.vivigpt.feature.settings.impl

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexo.vivigpt.core.common.MemoryExportCodec
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.components.ViviAmbientBackground
import com.nexo.vivigpt.core.designsystem.components.ViviGlassCard
import com.nexo.vivigpt.core.designsystem.components.ViviSubScreenTopBar
import com.nexo.vivigpt.core.model.MemoryCategory
import com.nexo.vivigpt.core.model.MemoryEntry
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MemoryScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    onOpenSession: (String) -> Unit = {},
) {
    BackHandler(onBack = onBack)

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val exportedTemplate = stringResource(R.string.memory_exported_toast)
    val importedTemplate = stringResource(R.string.memory_imported_toast)
    val importFailedTemplate = stringResource(R.string.memory_import_failed)

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            if (effect is SettingsEffect.Toast) {
                snackbarHostState.showSnackbar(effect.message)
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val payload = MemoryExportCodec.encode(state.memories, System.currentTimeMillis())
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(payload.toByteArray(Charsets.UTF_8))
                    } ?: error("Cannot write backup")
                }.onSuccess {
                    snackbarHostState.showSnackbar(String.format(exportedTemplate, state.memories.size))
                }.onFailure { err ->
                    snackbarHostState.showSnackbar(String.format(importFailedTemplate, err.message ?: "error"))
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val raw = runCatching {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                        ?: error("Cannot read backup")
                }
                raw.fold(
                    onSuccess = { jsonText ->
                        viewModel.onEvent(
                            SettingsUiEvent.ImportMemoriesJson(jsonText) { result ->
                                scope.launch {
                                    result.fold(
                                        onSuccess = { count ->
                                            snackbarHostState.showSnackbar(String.format(importedTemplate, count))
                                        },
                                        onFailure = { err ->
                                            snackbarHostState.showSnackbar(
                                                String.format(importFailedTemplate, err.message ?: "invalid JSON"),
                                            )
                                        },
                                    )
                                }
                            },
                        )
                    },
                    onFailure = { err ->
                        snackbarHostState.showSnackbar(String.format(importFailedTemplate, err.message ?: "error"))
                    },
                )
            }
        }
    }

    var noteDraft by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(MemoryCategory.PREFERENCE) }
    var filterCategory by remember { mutableStateOf<MemoryCategory?>(null) }
    var showMap by remember { mutableStateOf(false) }
    var showTopicsView by remember { mutableStateOf(false) }
    var memoryPendingDelete by remember { mutableStateOf<MemoryEntry?>(null) }
    val expandedGroups = remember {
        mutableStateMapOf<MemoryCategory, Boolean>().apply {
            MemoryCategory.entries.forEach { put(it, true) }
        }
    }
    val activeMemories = remember(state.memories) {
        state.memories.filter { it.consolidatedInto == null }
    }
    val filteredMemories = remember(activeMemories, filterCategory) {
        if (filterCategory == null) activeMemories
        else activeMemories.filter { it.category == filterCategory }
    }
    val hasConsolidated = remember(state.memories) {
        state.memories.any { it.consolidatedInto != null }
    }
    val grouped = remember(filteredMemories) {
        MemoryCategory.entries.mapNotNull { cat ->
            val entries = filteredMemories.filter { it.category == cat }
            if (entries.isEmpty()) null else cat to entries
        }
    }

    ViviAmbientBackground {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                ViviSubScreenTopBar(
                    title = stringResource(R.string.memory_title),
                    onBack = onBack,
                    actions = {
                        if (state.memories.isNotEmpty()) {
                            IconButton(
                                onClick = { showMap = true },
                                modifier = Modifier.testTag("open_memory_map_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Hub,
                                    contentDescription = stringResource(R.string.memory_map_open),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    },
                )
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .navigationBarsPadding()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                contentAlignment = Alignment.TopCenter,
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 820.dp)
                        .testTag("memory_list"),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        ViviGlassCard(shape = RoundedCornerShape(22.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    Icons.Outlined.Psychology,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.memory_enable_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = stringResource(R.string.memory_enable_sub),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = state.settings.memoryEnabled,
                                    onCheckedChange = { viewModel.onEvent(SettingsUiEvent.SetMemoryEnabled(it)) },
                                    modifier = Modifier.testTag("memory_enable_switch"),
                                )
                            }
                        }
                    }

                    if (state.memories.isNotEmpty()) {
                        item {
                            MemoryMapBanner(onClick = { showMap = true })
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { exportLauncher.launch("vivigpt_memories.json") },
                                enabled = state.memories.isNotEmpty(),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("export_memories_button"),
                            ) {
                                Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(6.dp))
                                Text(stringResource(R.string.memory_export_json), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = { importLauncher.launch(arrayOf("application/json", "text/*")) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("import_memories_button"),
                            ) {
                                Icon(Icons.Outlined.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(6.dp))
                                Text(stringResource(R.string.memory_import_json), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }

                    if (activeMemories.size >= 3 || hasConsolidated) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(
                                    onClick = { viewModel.onEvent(SettingsUiEvent.ConsolidateMemories) },
                                    enabled = activeMemories.size >= 3,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("consolidate_memories_button"),
                                ) {
                                    Icon(Icons.Outlined.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text(stringResource(R.string.memory_consolidate), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                if (hasConsolidated) {
                                    OutlinedButton(
                                        onClick = { viewModel.onEvent(SettingsUiEvent.RestoreConsolidatedMemories) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("restore_memories_button"),
                                    ) {
                                        Icon(Icons.Outlined.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.size(6.dp))
                                        Text(stringResource(R.string.memory_restore), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }

                    item {
                        MemoryAddNoteCard(
                            noteDraft = noteDraft,
                            selectedCategory = selectedCategory,
                            onDraftChange = { noteDraft = it },
                            onCategoryChange = { selectedCategory = it },
                            onAdd = {
                                viewModel.onEvent(SettingsUiEvent.AddMemory(noteDraft, selectedCategory))
                                noteDraft = ""
                            },
                        )
                    }

                    if (state.memories.isEmpty()) {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 36.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Icon(
                                    Icons.Outlined.Psychology,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.size(48.dp),
                                )
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = stringResource(R.string.memory_empty),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    } else {
                        item {
                            val topicsLabel = stringResource(R.string.memory_view_topics)
                            val catLabel = stringResource(R.string.memory_view_categories)
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                MemoryViewToggleRow(
                                    topicsSelected = showTopicsView,
                                    categoriesLabel = catLabel,
                                    topicsLabel = topicsLabel,
                                    onSelectTopics = { showTopicsView = it },
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    FilterChip(
                                        selected = filterCategory == null,
                                        onClick = { filterCategory = null },
                                        label = { Text(stringResource(R.string.memory_filter_all)) },
                                        modifier = Modifier.testTag("memory_filter_all_chip"),
                                    )
                                    MemoryCategory.entries.forEach { cat ->
                                        FilterChip(
                                            selected = filterCategory == cat,
                                            onClick = { filterCategory = if (filterCategory == cat) null else cat },
                                            label = { Text(cat.name) },
                                            modifier = Modifier.testTag("memory_filter_${cat.name.lowercase()}"),
                                        )
                                    }
                                }
                            }
                        }
                        if (showTopicsView) {
                            val topicGroups = com.nexo.vivigpt.core.common.MemoryTopicsEngine.groupByTopic(filteredMemories)
                            topicGroups.forEach { topicGroup ->
                                item(key = "topic_${topicGroup.topic}") {
                                    MemoryTopicGroupCard(topicGroup = topicGroup)
                                }
                            }
                        } else {
                            grouped.forEach { (category, entries) ->
                                item(key = "group_${category.name}") {
                                    val open = expandedGroups[category] != false
                                    val accent = categoryWheelColor(category)
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        MemoryCategoryHeader(
                                            category = category,
                                            count = entries.size,
                                        accent = accent,
                                        open = open,
                                        onToggle = { expandedGroups[category] = !open },
                                    )
                                    AnimatedVisibility(visible = open) {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            entries.forEach { entry ->
                                                MemoryRowCard(
                                                    entry = entry,
                                                    accent = accent,
                                                    onTogglePin = { viewModel.onEvent(SettingsUiEvent.TogglePinMemory(entry.id)) },
                                                    onDelete = { memoryPendingDelete = entry },
                                                    onOpenSession = onOpenSession,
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

    if (showMap) {
        MemoryConstellationDialog(
            memories = state.memories,
            onDismiss = { showMap = false },
        )
    }

    val pendingDelete = memoryPendingDelete
    if (pendingDelete != null) {
        DeleteMemoryConfirmDialog(
            onConfirm = {
                viewModel.onEvent(SettingsUiEvent.DeleteMemory(pendingDelete.id))
                memoryPendingDelete = null
            },
            onDismiss = { memoryPendingDelete = null },
        )
    }
}
