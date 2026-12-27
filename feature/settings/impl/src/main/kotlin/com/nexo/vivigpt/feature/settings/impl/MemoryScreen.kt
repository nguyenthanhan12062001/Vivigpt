package com.nexo.vivigpt.feature.settings.impl

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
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
import com.nexo.vivigpt.core.designsystem.components.ViviScallopShape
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
                        ViviGlassCard(shape = RoundedCornerShape(22.dp)) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                OutlinedTextField(
                                    value = noteDraft,
                                    onValueChange = { noteDraft = it },
                                    placeholder = { Text(stringResource(R.string.memory_add_hint)) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("memory_input_field"),
                                    maxLines = 3,
                                    shape = RoundedCornerShape(16.dp),
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    MemoryCategory.entries.forEach { cat ->
                                        FilterChip(
                                            selected = selectedCategory == cat,
                                            onClick = { selectedCategory = cat },
                                            label = { Text(cat.name) },
                                        )
                                    }
                                }
                                Button(
                                    onClick = {
                                        viewModel.onEvent(SettingsUiEvent.AddMemory(noteDraft, selectedCategory))
                                        noteDraft = ""
                                    },
                                    enabled = noteDraft.isNotBlank(),
                                    modifier = Modifier
                                        .align(Alignment.End)
                                        .testTag("memory_add_button"),
                                ) {
                                    Text(stringResource(R.string.memory_add_button))
                                }
                            }
                        }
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
                                    ViviGlassCard(shape = RoundedCornerShape(20.dp)) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    text = topicGroup.topic,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = categoryWheelColor(topicGroup.category),
                                                )
                                                Text(
                                                    text = "${topicGroup.entries.size}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            if (topicGroup.relatedTopics.isNotEmpty()) {
                                                Text(
                                                    text = stringResource(
                                                        R.string.memory_related_topics,
                                                        topicGroup.relatedTopics.joinToString(", "),
                                                    ),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary,
                                                )
                                            }
                                            topicGroup.entries.forEach { entry ->
                                                Text(
                                                    text = "• ${entry.content}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                )
                                            }
                                        }
                                    }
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
        AlertDialog(
            onDismissRequest = { memoryPendingDelete = null },
            title = { Text(stringResource(R.string.memory_delete_confirm_title)) },
            text = {
                Text(
                    text = stringResource(R.string.memory_delete_confirm_msg),
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.onEvent(SettingsUiEvent.DeleteMemory(pendingDelete.id))
                        memoryPendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier.testTag("confirm_delete_memory_button"),
                ) {
                    Text(stringResource(R.string.chat_delete_confirm_btn))
                }
            },
            dismissButton = {
                TextButton(onClick = { memoryPendingDelete = null }) {
                    Text(stringResource(R.string.providers_custom_cancel))
                }
            },
        )
    }
}

@Composable
private fun MemoryMapBanner(onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = scheme.primaryContainer,
        contentColor = scheme.onPrimaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .testTag("memory_map_banner"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .background(scheme.primary, ViviScallopShape()),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Hub,
                    contentDescription = null,
                    tint = scheme.onPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.memory_map_open),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stringResource(R.string.memory_map_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onPrimaryContainer.copy(alpha = 0.82f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null)
        }
    }
}

@Composable
private fun MemoryCategoryHeader(
    category: MemoryCategory,
    count: Int,
    accent: Color,
    open: Boolean,
    onToggle: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val rotation by animateFloatAsState(if (open) 0f else -90f, label = "groupChevron")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onToggle)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .background(accent.copy(alpha = 0.2f), ViviScallopShape()),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Folder,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp),
            )
        }
        Text(
            text = category.name,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = scheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Surface(
            shape = CircleShape,
            color = scheme.surfaceContainerHighest,
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp),
            )
        }
        Icon(
            imageVector = Icons.Outlined.ExpandMore,
            contentDescription = null,
            tint = scheme.onSurfaceVariant,
            modifier = Modifier.rotate(rotation),
        )
    }
}

@Composable
private fun MemoryRowCard(
    entry: MemoryEntry,
    accent: Color,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit,
    onOpenSession: (String) -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    ViviGlassCard(shape = RoundedCornerShape(20.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(accent, CircleShape),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = entry.content,
                    style = MaterialTheme.typography.bodyMedium,
                )
                val sourceId = entry.sourceSessionId?.takeIf { it.isNotBlank() }
                if (entry.section.isNotBlank() || entry.useCount > 0 || entry.isSummary || sourceId != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (entry.section.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = accent.copy(alpha = 0.14f),
                            ) {
                                Text(
                                    text = entry.section,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                )
                            }
                        }
                        if (entry.useCount > 0) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = scheme.surfaceContainerHighest,
                            ) {
                                Text(
                                    text = stringResource(R.string.memory_use_count, entry.useCount),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                )
                            }
                        }
                        if (sourceId != null) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = scheme.primaryContainer.copy(alpha = 0.65f),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(50))
                                    .clickable { onOpenSession(sourceId) }
                                    .testTag("memory_source_link_${entry.id}"),
                            ) {
                                Text(
                                    text = stringResource(R.string.memory_open_source),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = scheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }
                }
            }
            IconButton(onClick = onTogglePin) {
                Icon(
                    imageVector = if (entry.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                    contentDescription = stringResource(R.string.memory_pin),
                    tint = if (entry.isPinned) scheme.primary else scheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = stringResource(R.string.memory_delete),
                    tint = scheme.error,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/**
 * Generates distinct category hues spaced by the golden angle from the active
 * Material 3 primary color so neighboring groups stay visually distinct.
 */
@Composable
private fun categoryWheelColor(category: MemoryCategory): Color {
    val scheme = MaterialTheme.colorScheme
    val isDark = (0.299f * scheme.surface.red + 0.587f * scheme.surface.green + 0.114f * scheme.surface.blue) < 0.5f
    val idx = category.ordinal
    return remember(scheme.primary, isDark, idx) {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(scheme.primary.toArgb(), hsv)
        val hue = (hsv[0] + idx * 137.508f) % 360f
        Color(
            android.graphics.Color.HSVToColor(
                floatArrayOf(hue, if (isDark) 0.48f else 0.64f, if (isDark) 0.94f else 0.72f),
            ),
        )
    }
}

@Composable
private fun MemoryViewToggleRow(
    topicsSelected: Boolean,
    categoriesLabel: String,
    topicsLabel: String,
    onSelectTopics: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = !topicsSelected,
            onClick = { onSelectTopics(false) },
            label = { Text(categoriesLabel) },
            modifier = Modifier.testTag("memory_view_categories_chip"),
        )
        FilterChip(
            selected = topicsSelected,
            onClick = { onSelectTopics(true) },
            label = { Text(topicsLabel) },
            modifier = Modifier.testTag("memory_view_topics_chip"),
        )
    }
}
