package com.nexo.vivigpt.feature.localmodel.impl

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.components.ViviAmbientBackground
import com.nexo.vivigpt.core.designsystem.components.ViviGlassCard
import com.nexo.vivigpt.core.designsystem.components.ViviSubScreenTopBar
import com.nexo.vivigpt.core.designsystem.components.ViviSwipeSnackbarHost
import com.nexo.vivigpt.core.designsystem.theme.LocalViviGlass
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import com.nexo.vivigpt.core.model.HuggingFaceModelCandidate
import com.nexo.vivigpt.core.model.LocalEngineSettings
import com.nexo.vivigpt.core.model.LocalModelDownloadState
import com.nexo.vivigpt.core.model.LocalModelSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

private data class HardwareQuota(
    val usedGb: Float,
    val totalGb: Float,
) {
    val fraction: Float
        get() = if (totalGb <= 0f) 0f else (usedGb / totalGb).coerceIn(0f, 1f)
}

@Composable
fun LocalModelsScreen(
    viewModel: LocalModelsViewModel,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    var benchmarkRunning by remember { mutableStateOf(false) }
    var benchmarkResult by remember { mutableStateOf<String?>(null) }
    val importedTemplate = stringResource(R.string.local_imported_toast)
    val invalidTemplate = stringResource(R.string.local_gguf_invalid)
    val cancelLabel = stringResource(R.string.local_cancel_download)
    val benchmarkTemplate = stringResource(R.string.local_benchmark_result)
    val safetensorsHint = stringResource(R.string.local_safetensors_hint)

    val ramQuota = remember(context) { readRamQuota(context) }
    val storageQuota = remember { readStorageQuota() }

    val ggufPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            val (label, byteSize) = queryFileMeta(context, uri)
            if (label.endsWith(".safetensors", ignoreCase = true)) {
                coroutineScope.launch {
                    val info = withContext(Dispatchers.IO) {
                        SafetensorsMetadata.inspectUri(context, uri)
                    }
                    snackbarHostState.showSnackbar("$safetensorsHint: ${info.summary()}")
                }
            } else {
                val inspection = GgufMetadata.inspectUri(context, uri)
                viewModel.onEvent(
                    LocalModelsUiEvent.ImportGguf(
                        name = label,
                        path = uri.toString(),
                        sizeBytes = byteSize,
                        inspection = inspection,
                    ),
                )
            }
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is LocalModelsEffect.ModelImported -> {
                    val msg = if (effect.inspection != null && !effect.inspection.valid) {
                        String.format(invalidTemplate, effect.inspection.error ?: "invalid header")
                    } else {
                        String.format(importedTemplate, effect.name)
                    }
                    snackbarHostState.showSnackbar(msg)
                }
                is LocalModelsEffect.ShowError -> {
                    snackbarHostState.showSnackbar(effect.message)
                }
            }
        }
    }

    ViviAmbientBackground {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0),
            snackbarHost = {
                ViviSwipeSnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.navigationBarsPadding(),
                )
            },
            topBar = {
                ViviSubScreenTopBar(
                    title = stringResource(R.string.local_models_title),
                    onBack = onBack,
                )
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                contentAlignment = Alignment.TopCenter,
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 820.dp)
                        .testTag("local_models_list"),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 8.dp,
                        bottom = 32.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            QuotaMetricCard(
                                modifier = Modifier.weight(1f),
                                icon = Icons.Outlined.Memory,
                                title = stringResource(R.string.local_device_ram),
                                quota = ramQuota,
                            )
                            QuotaMetricCard(
                                modifier = Modifier.weight(1f),
                                icon = Icons.Outlined.Storage,
                                title = stringResource(R.string.local_internal_storage),
                                quota = storageQuota,
                            )
                        }
                    }

                    item {
                        PhaseTwoBanner()
                    }

                    item {
                        IoAndRamBenchmarkCard(
                            running = benchmarkRunning,
                            result = benchmarkResult,
                            onRun = {
                                if (!benchmarkRunning) {
                                    benchmarkRunning = true
                                    coroutineScope.launch {
                                        val readyPath = state.models
                                            .firstOrNull { it.state == LocalModelDownloadState.READY && !it.localFilePath.isNullOrBlank() }
                                            ?.localFilePath
                                        val metrics = withContext(Dispatchers.IO) {
                                            runIoAndRamCheck(context, readyPath)
                                        }
                                        benchmarkResult = String.format(
                                            Locale.US,
                                            benchmarkTemplate,
                                            metrics.readMbPerSec,
                                            metrics.freeRamGb,
                                            metrics.nativeStatus,
                                        )
                                        benchmarkRunning = false
                                    }
                                }
                            },
                        )
                    }

                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = state.searchQuery,
                                onValueChange = { viewModel.onEvent(LocalModelsUiEvent.SearchQueryChanged(it)) },
                                placeholder = {
                                    Text(
                                        text = stringResource(R.string.local_hf_search_hint),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                                singleLine = true,
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("local_search_input"),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                OutlinedButton(
                                    onClick = { viewModel.onEvent(LocalModelsUiEvent.SearchHuggingFace) },
                                    enabled = !state.isSearchingHf,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("local_hf_search_button"),
                                ) {
                                    if (state.isSearchingHf) {
                                        CircularProgressIndicator(
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Outlined.Search,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    Spacer(Modifier.size(6.dp))
                                    Text(
                                        text = stringResource(
                                            if (state.isSearchingHf) R.string.local_hf_searching
                                            else R.string.local_hf_search_action,
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Button(
                                    onClick = { ggufPicker.launch(arrayOf("*/*")) },
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("local_import_gguf_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.FolderOpen,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.size(6.dp))
                                    Text(
                                        text = stringResource(R.string.local_import_gguf),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }

                    if (state.hfSearched) {
                        item {
                            Text(
                                text = stringResource(R.string.local_hf_results_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        if (!state.isSearchingHf && state.hfResults.isEmpty()) {
                            item {
                                Text(
                                    text = state.hfError ?: stringResource(R.string.local_hf_no_results),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else {
                            items(
                                items = state.hfResults,
                                key = { "hf_${it.repoId}_${it.fileName}" },
                            ) { candidate ->
                                HfCandidateCard(
                                    candidate = candidate,
                                    onAddAndDownload = {
                                        viewModel.onEvent(LocalModelsUiEvent.AddAndDownloadCandidate(candidate))
                                    },
                                )
                            }
                        }
                    }

                    items(
                        items = state.filteredModels,
                        key = { it.id },
                    ) { spec ->
                        LocalModelRowCard(
                            spec = spec,
                            cancelLabel = cancelLabel,
                            onToggleDownload = {
                                viewModel.onEvent(LocalModelsUiEvent.ToggleDownload(spec.id))
                            },
                            onCancelDownload = {
                                viewModel.onEvent(LocalModelsUiEvent.CancelDownload(spec.id))
                            },
                            onRemove = {
                                viewModel.onEvent(LocalModelsUiEvent.RemoveModel(spec.id))
                            },
                        )
                    }

                    item {
                        EngineParametersCard(
                            settings = state.engineSettings,
                            expanded = state.paramsExpanded,
                            onToggleExpand = {
                                viewModel.onEvent(LocalModelsUiEvent.ToggleParamsExpanded(!state.paramsExpanded))
                            },
                            onChange = { updated ->
                                viewModel.onEvent(LocalModelsUiEvent.UpdateEngineSettings(updated))
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuotaMetricCard(
    icon: ImageVector,
    title: String,
    quota: HardwareQuota,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    ViviGlassCard(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(icon, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(18.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = String.format(Locale.US, "%.1f / %.1f GB", quota.usedGb, quota.totalGb),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
            )
            LinearProgressIndicator(
                progress = { quota.fraction },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun PhaseTwoBanner() {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = scheme.secondaryContainer.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, scheme.secondary.copy(alpha = 0.3f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = null,
                tint = scheme.secondary,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = stringResource(R.string.local_engine_runtime_notice),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurface,
            )
        }
    }
}

@Composable
private fun HfCandidateCard(
    candidate: HuggingFaceModelCandidate,
    onAddAndDownload: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val sizeGb = if (candidate.sizeBytes > 0L) {
        String.format(Locale.US, "%.2f GB", candidate.sizeBytes / (1024f * 1024f * 1024f))
    } else {
        "GGUF"
    }
    ViviGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("hf_candidate_${candidate.repoId.replace('/', '_')}"),
        shape = RoundedCornerShape(20.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = candidate.repoId,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${candidate.fileName} · $sizeGb · ↓${candidate.downloads}",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Button(
                onClick = onAddAndDownload,
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(4.dp))
                Text(
                    text = stringResource(R.string.local_hf_add_download),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun LocalModelRowCard(
    spec: LocalModelSpec,
    cancelLabel: String,
    onToggleDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onRemove: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val glass = LocalViviGlass.current
    val statusText = when (spec.state) {
        LocalModelDownloadState.READY -> stringResource(R.string.local_status_ready)
        LocalModelDownloadState.DOWNLOADING -> stringResource(R.string.local_status_downloading, spec.speedMbPerSec)
        LocalModelDownloadState.PAUSED -> stringResource(R.string.local_status_paused)
        LocalModelDownloadState.NOT_DOWNLOADED -> stringResource(R.string.local_status_queued)
    }
    val statusTone = when (spec.state) {
        LocalModelDownloadState.READY -> glass.success
        LocalModelDownloadState.DOWNLOADING -> scheme.primary
        LocalModelDownloadState.PAUSED -> glass.warning
        LocalModelDownloadState.NOT_DOWNLOADED -> scheme.onSurfaceVariant
    }

    ViviGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("local_model_card_${spec.id}"),
        shape = RoundedCornerShape(22.dp),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = spec.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${spec.quantId} · ${spec.sizeLabel} · ${spec.minRamGb}GB+ RAM",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                    if (spec.ggufVersion > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(top = 2.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Verified,
                                contentDescription = null,
                                tint = glass.success,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = stringResource(
                                    R.string.local_gguf_verified,
                                    spec.ggufVersion,
                                    spec.architecture.ifBlank { "gguf" },
                                    spec.tensorCount,
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = glass.success,
                            )
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = statusTone.copy(alpha = 0.16f),
                ) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = statusTone,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            if (spec.state == LocalModelDownloadState.DOWNLOADING || spec.state == LocalModelDownloadState.PAUSED) {
                LinearProgressIndicator(
                    progress = { spec.downloadProgress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (spec.state == LocalModelDownloadState.DOWNLOADING || spec.state == LocalModelDownloadState.PAUSED) {
                    IconButton(
                        onClick = onCancelDownload,
                        modifier = Modifier.testTag("local_model_cancel_${spec.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = cancelLabel,
                            tint = scheme.onSurfaceVariant,
                        )
                    }
                }
                if (spec.state != LocalModelDownloadState.READY) {
                    IconButton(
                        onClick = onToggleDownload,
                        modifier = Modifier.testTag("local_model_toggle_${spec.id}"),
                    ) {
                        Icon(
                            imageVector = if (spec.state == LocalModelDownloadState.DOWNLOADING) {
                                Icons.Outlined.Pause
                            } else {
                                Icons.Outlined.Download
                            },
                            contentDescription = statusText,
                            tint = scheme.primary,
                        )
                    }
                }
                if (spec.localFilePath != null || spec.state == LocalModelDownloadState.READY) {
                    IconButton(
                        onClick = onRemove,
                        modifier = Modifier.testTag("local_model_remove_${spec.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = stringResource(R.string.memory_delete),
                            tint = scheme.error,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EngineParametersCard(
    settings: LocalEngineSettings,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onChange: (LocalEngineSettings) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    ViviGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("local_params_card"),
        shape = RoundedCornerShape(22.dp),
        onClick = onToggleExpand,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Outlined.Tune, contentDescription = null, tint = scheme.primary)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.local_model_settings),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(R.string.local_model_settings_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.4f))
                    Text(
                        text = stringResource(R.string.local_context_length, settings.contextLength),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Slider(
                        value = settings.contextLength.toFloat(),
                        onValueChange = { raw ->
                            val snapped = ((raw / 1024f).roundToInt() * 1024).coerceIn(1024, 16384)
                            onChange(settings.copy(contextLength = snapped))
                        },
                        valueRange = 1024f..16384f,
                        steps = 14,
                    )
                    Text(
                        text = stringResource(R.string.local_cpu_threads, settings.cpuThreads),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Slider(
                        value = settings.cpuThreads.toFloat(),
                        onValueChange = { onChange(settings.copy(cpuThreads = it.roundToInt().coerceIn(1, 12))) },
                        valueRange = 1f..12f,
                        steps = 10,
                    )
                    Text(
                        text = stringResource(R.string.local_max_tokens, settings.maxOutputTokens),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Slider(
                        value = settings.maxOutputTokens.toFloat(),
                        onValueChange = { raw ->
                            val snapped = ((raw / 256f).roundToInt() * 256).coerceIn(256, 4096)
                            onChange(settings.copy(maxOutputTokens = snapped))
                        },
                        valueRange = 256f..4096f,
                        steps = 14,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.local_prefer_vulkan),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Switch(
                            checked = settings.preferGpuVulkan,
                            onCheckedChange = { onChange(settings.copy(preferGpuVulkan = it)) },
                        )
                    }
                }
            }
        }
    }
}

private fun readRamQuota(context: Context): HardwareQuota {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    val info = ActivityManager.MemoryInfo()
    am?.getMemoryInfo(info)
    val totalGb = info.totalMem / (1024f * 1024f * 1024f)
    val usedGb = (info.totalMem - info.availMem).coerceAtLeast(0L) / (1024f * 1024f * 1024f)
    return HardwareQuota(usedGb = usedGb, totalGb = totalGb)
}

private fun readStorageQuota(): HardwareQuota {
    return runCatching {
        val stat = StatFs(Environment.getDataDirectory().path)
        val total = stat.totalBytes.toFloat() / (1024f * 1024f * 1024f)
        val free = stat.availableBytes.toFloat() / (1024f * 1024f * 1024f)
        HardwareQuota(usedGb = (total - free).coerceAtLeast(0f), totalGb = total)
    }.getOrDefault(HardwareQuota(0f, 0f))
}

private data class BenchmarkMetrics(
    val readMbPerSec: Double,
    val freeRamGb: Double,
    val nativeStatus: String,
)

@Composable
private fun IoAndRamBenchmarkCard(
    running: Boolean,
    result: String?,
    onRun: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    ViviGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("local_benchmark_card"),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Speed,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                OutlinedButton(
                    onClick = onRun,
                    enabled = !running,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("local_benchmark_button"),
                ) {
                    if (running) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(8.dp))
                    }
                    Text(stringResource(R.string.local_benchmark_button))
                }
            }
            if (!result.isNullOrBlank()) {
                Text(
                    text = result,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurface,
                    modifier = Modifier.testTag("local_benchmark_result"),
                )
            }
        }
    }
}

private fun runIoAndRamCheck(context: Context, readyFilePath: String?): BenchmarkMetrics {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    val memInfo = ActivityManager.MemoryInfo()
    am?.getMemoryInfo(memInfo)
    val freeRamGb = memInfo.availMem / (1024.0 * 1024.0 * 1024.0)

    val nativeLoaded = runCatching {
        System.loadLibrary("vivi_local")
        true
    }.getOrDefault(false)
    val nativeStatus = if (nativeLoaded) "libvivi_local.so ready" else "No NDK .so"

    val chunk = ByteArray(256 * 1024)
    val targetFile = readyFilePath
        ?.takeIf { !it.startsWith("content://") }
        ?.let { File(it) }
        ?.takeIf { it.exists() && it.isFile && it.length() > 0L }

    var bytesRead = 0L
    val startNs = System.nanoTime()
    if (targetFile != null) {
        val maxBytes = 16L * 1024L * 1024L
        runCatching {
            targetFile.inputStream().buffered(chunk.size).use { input ->
                while (bytesRead < maxBytes) {
                    val read = input.read(chunk)
                    if (read <= 0) break
                    bytesRead += read
                }
            }
        }
    } else {
        // Measure local cache storage sequential read throughput cleanly with a temporary 8 MB file.
        val probe = File(context.cacheDir, "vivi_io_probe.tmp")
        runCatching {
            probe.outputStream().use { out ->
                repeat(32) { out.write(chunk) }
            }
            val readStart = System.nanoTime()
            probe.inputStream().buffered(chunk.size).use { input ->
                while (true) {
                    val read = input.read(chunk)
                    if (read <= 0) break
                    bytesRead += read
                }
            }
            val elapsedSec = ((System.nanoTime() - readStart).coerceAtLeast(1L)) / 1_000_000_000.0
            probe.delete()
            return BenchmarkMetrics(
                readMbPerSec = (bytesRead / (1024.0 * 1024.0)) / elapsedSec,
                freeRamGb = freeRamGb,
                nativeStatus = nativeStatus,
            )
        }
        probe.delete()
    }
    val elapsedSec = ((System.nanoTime() - startNs).coerceAtLeast(1L)) / 1_000_000_000.0
    val mbPerSec = if (bytesRead > 0L) (bytesRead / (1024.0 * 1024.0)) / elapsedSec else 0.0
    return BenchmarkMetrics(
        readMbPerSec = mbPerSec,
        freeRamGb = freeRamGb,
        nativeStatus = nativeStatus,
    )
}

private fun queryFileMeta(context: Context, uri: Uri): Pair<String, Long> {
    var displayName = uri.lastPathSegment?.substringAfterLast('/').orEmpty().ifBlank { "model.gguf" }
    var byteSize = 0L
    runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                cursor.getString(0)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                if (!cursor.isNull(1)) byteSize = cursor.getLong(1)
            }
        }
    }
    return displayName to byteSize
}
