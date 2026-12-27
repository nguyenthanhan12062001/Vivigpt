package com.nexo.vivigpt.core.data

import android.content.Context
import com.nexo.vivigpt.core.common.MemoryPolicy
import com.nexo.vivigpt.core.model.AiProviderKind
import com.nexo.vivigpt.core.model.GgufInspection
import com.nexo.vivigpt.core.model.HuggingFaceModelCandidate
import com.nexo.vivigpt.core.model.LocalEngineSettings
import com.nexo.vivigpt.core.model.LocalModelDownloadState
import com.nexo.vivigpt.core.model.LocalModelSpec
import com.nexo.vivigpt.core.model.MemoryCategory
import com.nexo.vivigpt.core.model.MemoryEntry
import com.nexo.vivigpt.core.model.ProviderUsageMetric
import com.nexo.vivigpt.core.model.StatsPeriod
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

class LocalMemoryRepository(
    context: Context,
) : MemoryRepository {
    private val storeFile = File(context.filesDir, "vivigpt_memories.json")
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()

    private val _memories = MutableStateFlow(load())
    override val memories: StateFlow<List<MemoryEntry>> = _memories.asStateFlow()

    override suspend fun addMemory(
        content: String,
        category: MemoryCategory,
        sourceSessionId: String?,
    ): MemoryEntry? =
        mutex.withLock {
            val trimmed = content.trim()
            if (trimmed.isEmpty()) return@withLock null
            val dup = MemoryPolicy.findDuplicate(trimmed, _memories.value)
            if (dup != null) {
                val now = System.currentTimeMillis()
                _memories.value = _memories.value.map {
                    if (it.id == dup.id) it.copy(useCount = it.useCount + 1, lastUsedAtMs = now) else it
                }
                persist()
                return@withLock null
            }
            val now = System.currentTimeMillis()
            val entry = MemoryEntry(
                id = UUID.randomUUID().toString(),
                content = trimmed,
                category = category,
                createdAtMs = now,
                useCount = 1,
                lastUsedAtMs = now,
                section = MemoryPolicy.sectionLabel(category),
                sourceSessionId = sourceSessionId,
            )
            _memories.value = listOf(entry) + _memories.value
            persist()
            entry
        }

    override suspend fun togglePin(id: String) = mutex.withLock {
        _memories.value = _memories.value.map { if (it.id == id) it.copy(isPinned = !it.isPinned) else it }
        persist()
    }

    override suspend fun deleteMemory(id: String) = mutex.withLock {
        _memories.value = _memories.value.filterNot { it.id == id }
        persist()
    }

    override suspend fun recordMemoryUsage(ids: List<String>) = mutex.withLock {
        if (ids.isEmpty()) return@withLock
        val targetIds = ids.toSet()
        val now = System.currentTimeMillis()
        _memories.value = _memories.value.map {
            if (it.id in targetIds) it.copy(useCount = it.useCount + 1, lastUsedAtMs = now) else it
        }
        persist()
    }

    override suspend fun consolidateMemories(): Int = mutex.withLock {
        val outcome = MemoryPolicy.consolidateBySection(_memories.value, nowMs = System.currentTimeMillis())
        if (outcome.createdSummaries.isEmpty()) return@withLock 0
        val updatedById = outcome.updatedOriginals.associateBy { it.id }
        _memories.value = outcome.createdSummaries + _memories.value.map { updatedById[it.id] ?: it }
        persist()
        outcome.updatedOriginals.size
    }

    override suspend fun restoreConsolidatedMemories(): Int = mutex.withLock {
        val restoredCount = _memories.value.count { it.consolidatedInto != null }
        _memories.value = _memories.value
            .filterNot { it.isSummary }
            .map { if (it.consolidatedInto != null) it.copy(consolidatedInto = null) else it }
        persist()
        restoredCount
    }

    private fun load(): List<MemoryEntry> = runCatching {
        if (storeFile.exists()) json.decodeFromString<List<MemoryEntry>>(storeFile.readText()) else emptyList()
    }.getOrDefault(emptyList())

    private suspend fun persist() {
        withContext(Dispatchers.IO) {
            runCatching { storeFile.writeText(json.encodeToString(_memories.value)) }
        }
    }
}

class LocalUsageRepository(
    context: Context,
) : UsageRepository {
    private val storeFile = File(context.filesDir, "vivigpt_usage.json")
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()

    private val _metrics = MutableStateFlow(load())
    override val metrics: StateFlow<List<ProviderUsageMetric>> = _metrics.asStateFlow()

    override fun observeMetricsForPeriod(period: StatsPeriod): Flow<List<ProviderUsageMetric>> =
        metrics

    override suspend fun recordUsage(
        provider: AiProviderKind,
        modelId: String,
        inputTokens: Long,
        outputTokens: Long,
        cachedTokens: Long,
        cacheWriteTokens: Long,
        cacheReported: Boolean,
        sessionId: String?,
    ) = mutex.withLock {
        val current = _metrics.value.toMutableList()
        val index = current.indexOfFirst { it.provider == provider && it.modelId == modelId }
        val reportedInc = if (cacheReported || cachedTokens > 0L || cacheWriteTokens > 0L) 1L else 0L
        if (index >= 0) {
            val prev = current[index]
            current[index] = prev.copy(
                requests = prev.requests + 1,
                inputTokens = prev.inputTokens + inputTokens,
                outputTokens = prev.outputTokens + outputTokens,
                cachedTokens = prev.cachedTokens + cachedTokens,
                cacheWriteTokens = prev.cacheWriteTokens + cacheWriteTokens,
                cacheReportedCount = prev.cacheReportedCount + reportedInc,
            )
        } else {
            current += ProviderUsageMetric(
                provider = provider,
                modelId = modelId,
                requests = 1L,
                inputTokens = inputTokens,
                outputTokens = outputTokens,
                cachedTokens = cachedTokens,
                cacheWriteTokens = cacheWriteTokens,
                cacheReportedCount = reportedInc,
            )
        }
        _metrics.value = current
        withContext(Dispatchers.IO) {
            runCatching { storeFile.writeText(json.encodeToString(current)) }
        }
        Unit
    }

    private fun load(): List<ProviderUsageMetric> = runCatching {
        if (storeFile.exists()) json.decodeFromString<List<ProviderUsageMetric>>(storeFile.readText()) else emptyList()
    }.getOrDefault(emptyList())
}

class LocalModelCatalogRepository(
    private val context: Context,
) : LocalModelRepository {
    private val storeFile = File(context.filesDir, "vivigpt_local_models.json")
    private val settingsFile = File(context.filesDir, "vivigpt_local_engine.json")
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()

    private val defaultSpecs = listOf(
        LocalModelSpec(
            id = "qwen3-1.7b-q4_k_m",
            name = "Qwen3 1.7B",
            quantId = "Qwen3-1.7B-Q4_K_M",
            sizeBytes = 1_180_000_000L,
            sizeLabel = "1.1 GB",
            minRamGb = 3,
            state = LocalModelDownloadState.NOT_DOWNLOADED,
            downloadUrl = "https://huggingface.co/Qwen/Qwen3-1.7B-GGUF/resolve/main/Qwen3-1.7B-Q4_K_M.gguf",
            architecture = "qwen3",
        ),
        LocalModelSpec(
            id = "qwen3-4b-q4_k_m",
            name = "Qwen3 4B",
            quantId = "Qwen3-4B-Q4_K_M",
            sizeBytes = 2_570_000_000L,
            sizeLabel = "2.4 GB",
            minRamGb = 6,
            state = LocalModelDownloadState.NOT_DOWNLOADED,
            downloadUrl = "https://huggingface.co/Qwen/Qwen3-4B-GGUF/resolve/main/Qwen3-4B-Q4_K_M.gguf",
            architecture = "qwen3",
        ),
        LocalModelSpec(
            id = "gemma3-4b-it-q4_k_m",
            name = "Gemma 3 4B",
            quantId = "gemma-3-4b-it-Q4_K_M",
            sizeBytes = 2_490_000_000L,
            sizeLabel = "2.4 GB",
            minRamGb = 6,
            state = LocalModelDownloadState.NOT_DOWNLOADED,
            downloadUrl = "https://huggingface.co/unsloth/gemma-3-4b-it-GGUF/resolve/main/gemma-3-4b-it-Q4_K_M.gguf",
            architecture = "gemma3",
        ),
    )

    private val _models = MutableStateFlow(loadModels())
    private val _engineSettings = MutableStateFlow(loadSettings())

    override val models: StateFlow<List<LocalModelSpec>> = _models.asStateFlow()
    override val engineSettings: StateFlow<LocalEngineSettings> = _engineSettings.asStateFlow()

    override suspend fun importGgufModel(
        name: String,
        filePath: String,
        sizeBytes: Long,
        inspection: GgufInspection?,
    ) = mutex.withLock {
        val gb = sizeBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
        val label = if (gb >= 0.1) "%.1f GB".format(gb) else "${(sizeBytes / (1024 * 1024)).coerceAtLeast(1)} MB"
        val cleanName = inspection?.modelName?.ifBlank { null } ?: name.removeSuffix(".gguf")
        val spec = LocalModelSpec(
            id = "imported-${UUID.randomUUID()}",
            name = cleanName,
            quantId = name,
            sizeBytes = sizeBytes,
            sizeLabel = label,
            minRamGb = ((sizeBytes / (1024L * 1024L * 1024L)) + 2).toInt().coerceAtLeast(2),
            contextLength = inspection?.contextLength?.takeIf { it > 0 } ?: 4096,
            state = LocalModelDownloadState.READY,
            downloadProgress = 1f,
            localFilePath = filePath,
            architecture = inspection?.architecture.orEmpty(),
            ggufVersion = inspection?.version ?: 0,
            tensorCount = inspection?.tensorCount ?: 0L,
        )
        _models.value = listOf(spec) + _models.value
        persistModels()
    }

    override suspend fun addRemoteCandidate(
        candidate: HuggingFaceModelCandidate,
    ): String = mutex.withLock {
        val existing = _models.value.firstOrNull { it.downloadUrl == candidate.downloadUrl }
        if (existing != null) return@withLock existing.id
        val sizeBytes = candidate.sizeBytes.coerceAtLeast(1L)
        val gb = sizeBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
        val label = if (gb >= 0.1) "%.1f GB".format(gb) else "${(sizeBytes / (1024 * 1024)).coerceAtLeast(1)} MB"
        val id = "hf-${candidate.repoId.replace('/', '-')}-${candidate.fileName.hashCode()}"
        val spec = LocalModelSpec(
            id = id,
            name = candidate.repoId.substringAfter('/'),
            quantId = candidate.fileName.removeSuffix(".gguf"),
            sizeBytes = sizeBytes,
            sizeLabel = label,
            minRamGb = ((sizeBytes / (1024L * 1024L * 1024L)) + 2).toInt().coerceAtLeast(2),
            state = LocalModelDownloadState.NOT_DOWNLOADED,
            downloadUrl = candidate.downloadUrl,
        )
        _models.value = listOf(spec) + _models.value
        persistModels()
        id
    }

    override suspend fun requestDownloadToggle(modelId: String) = mutex.withLock {
        _models.value = _models.value.map { spec ->
            if (spec.id != modelId) return@map spec
            when (spec.state) {
                LocalModelDownloadState.NOT_DOWNLOADED, LocalModelDownloadState.PAUSED ->
                    spec.copy(state = LocalModelDownloadState.DOWNLOADING)
                LocalModelDownloadState.DOWNLOADING ->
                    spec.copy(state = LocalModelDownloadState.PAUSED, speedMbPerSec = 0f)
                LocalModelDownloadState.READY -> spec
            }
        }
        persistModels()
    }

    override suspend fun updateModelTransfer(
        modelId: String,
        state: LocalModelDownloadState,
        progress: Float,
        speedMbPerSec: Float,
        localFilePath: String?,
        inspection: GgufInspection?,
    ) = mutex.withLock {
        _models.value = _models.value.map { spec ->
            if (spec.id != modelId) return@map spec
            spec.copy(
                state = state,
                downloadProgress = progress.coerceIn(0f, 1f),
                speedMbPerSec = speedMbPerSec.coerceAtLeast(0f),
                localFilePath = localFilePath ?: spec.localFilePath,
                contextLength = inspection?.contextLength?.takeIf { it > 0 } ?: spec.contextLength,
                architecture = inspection?.architecture?.ifBlank { null } ?: spec.architecture,
                ggufVersion = inspection?.version ?: spec.ggufVersion,
                tensorCount = inspection?.tensorCount ?: spec.tensorCount,
            )
        }
        persistModels()
    }

    override suspend fun removeModel(modelId: String) = mutex.withLock {
        val target = _models.value.firstOrNull { it.id == modelId }
        target?.localFilePath?.let { path ->
            runCatching {
                val f = File(path)
                if (f.exists() && f.canonicalPath.startsWith(context.noBackupFilesDir.canonicalPath)) {
                    f.delete()
                }
            }
        }
        val partFile = File(File(context.noBackupFilesDir, "local-models"), "$modelId.part")
        if (partFile.exists()) runCatching { partFile.delete() }
        _models.value = _models.value.filterNot { it.id == modelId }
        persistModels()
    }

    override suspend fun updateEngineSettings(settings: LocalEngineSettings) {
        mutex.withLock {
            _engineSettings.value = settings
            withContext(Dispatchers.IO) {
                runCatching { settingsFile.writeText(json.encodeToString(settings)) }
            }
        }
    }

    private fun loadModels(): List<LocalModelSpec> {
        val loaded = runCatching {
            if (storeFile.exists()) json.decodeFromString<List<LocalModelSpec>>(storeFile.readText())
            else defaultSpecs
        }.getOrDefault(defaultSpecs)
        val urlById = defaultSpecs.associateBy { it.id }
        return loaded.map { item ->
            val fallback = urlById[item.id]
            item.copy(
                downloadUrl = item.downloadUrl ?: fallback?.downloadUrl,
                architecture = item.architecture.ifBlank { fallback?.architecture.orEmpty() },
            )
        }
    }

    private fun loadSettings(): LocalEngineSettings = runCatching {
        if (settingsFile.exists()) json.decodeFromString<LocalEngineSettings>(settingsFile.readText())
        else LocalEngineSettings()
    }.getOrDefault(LocalEngineSettings())

    private suspend fun persistModels() {
        withContext(Dispatchers.IO) {
            runCatching { storeFile.writeText(json.encodeToString(_models.value)) }
        }
    }
}
