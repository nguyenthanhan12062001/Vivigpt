package com.nexo.vivigpt.feature.localmodel.impl

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.components.ViviAmbientBackground
import com.nexo.vivigpt.core.designsystem.components.ViviSubScreenTopBar
import com.nexo.vivigpt.core.designsystem.components.ViviSwipeSnackbarHost
import com.nexo.vivigpt.core.model.LocalModelDownloadState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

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
