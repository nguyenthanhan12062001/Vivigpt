package com.nexo.vivigpt.core.common

import com.nexo.vivigpt.core.model.MemoryCategory
import com.nexo.vivigpt.core.model.MemoryEntry
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

@Serializable
data class MemoryBackupPayload(
    val formatVersion: Int = 1,
    val exportedAtMs: Long = 0L,
    val app: String = "ViviGPT",
    val entries: List<MemoryEntry> = emptyList(),
)

object MemoryExportCodec {
    private const val MAX_IMPORT_BYTES = 2_000_000
    private const val MAX_ENTRIES = 500

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(entries: List<MemoryEntry>, nowMs: Long): String {
        val payload = MemoryBackupPayload(
            formatVersion = 1,
            exportedAtMs = nowMs,
            entries = entries.take(MAX_ENTRIES),
        )
        return json.encodeToString(payload)
    }

    fun decode(rawJson: String): Result<List<MemoryEntry>> = runCatching {
        require(rawJson.isNotBlank()) { "Backup file is empty." }
        require(rawJson.toByteArray(Charsets.UTF_8).size <= MAX_IMPORT_BYTES) {
            "Backup file exceeds maximum allowed size (2 MB)."
        }
        val payload = json.decodeFromString<MemoryBackupPayload>(rawJson)
        payload.entries
            .take(MAX_ENTRIES)
            .mapNotNull { entry ->
                val clean = entry.content.trim().take(400)
                if (clean.isEmpty()) null
                else MemoryEntry(
                    id = entry.id.ifBlank { UUID.randomUUID().toString() },
                    content = clean,
                    category = entry.category,
                    isPinned = entry.isPinned,
                    createdAtMs = entry.createdAtMs,
                )
            }
    }

    fun parseCategoryOrDefault(raw: String): MemoryCategory =
        MemoryCategory.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
            ?: MemoryCategory.FACT
}
