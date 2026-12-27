package com.nexo.vivigpt.core.data

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

enum class StorageCleanupKind {
    APP_CACHE,
    EXTERNAL_CACHE,
    WEB_DATA,
    CHAT_IMAGES,
    LOCAL_MODELS,
    DATABASE_PROTECTED,
    DATASTORE_PROTECTED,
}

data class StorageEntryItem(
    val id: String,
    val label: String,
    val detail: String,
    val kind: StorageCleanupKind,
    val bytes: Long,
    val fileCount: Int,
    val cleanable: Boolean,
    val path: String,
)

data class StorageScanReport(
    val entries: List<StorageEntryItem>,
    val totalBytes: Long,
    val cleanableBytes: Long,
    val scannedAtMs: Long,
)

data class StorageCleanupResult(
    val freedBytes: Long,
    val cleanedCount: Int,
    val errors: List<String>,
)

/**
 * Measures real app storage usage and performs guarded cleanup of caches,
 * WebView data, chat image attachments, or downloaded model files.
 * Core database, DataStore, shared_prefs, and codeCacheDir are always protected.
 */
class ViviStorageManager(
    private val context: Context,
) {
    private fun dirStats(root: File): Pair<Long, Int> {
        if (!root.exists()) return 0L to 0
        if (root.isFile) return root.length() to 1
        var bytes = 0L
        var count = 0
        val stack = ArrayDeque<File>()
        stack.addLast(root)
        while (stack.isNotEmpty()) {
            val current = stack.removeLast()
            val children = current.listFiles() ?: continue
            for (child in children) {
                if (child.isFile) {
                    bytes += child.length()
                    count++
                } else if (child.isDirectory && !isSymlink(child)) {
                    stack.addLast(child)
                }
            }
        }
        return bytes to count
    }

    private fun isSymlink(file: File): Boolean = runCatching {
        val parent = file.parentFile ?: return false
        val canonicalParent = parent.canonicalFile
        val canonicalFile = File(canonicalParent, file.name).canonicalFile
        canonicalFile.parentFile != canonicalParent
    }.getOrDefault(true)

    private fun deleteContentsSafely(dir: File, protectedRoots: Set<String>) {
        if (!dir.exists()) return
        val canonical = runCatching { dir.canonicalPath }.getOrNull() ?: return
        if (canonical in protectedRoots) return
        val children = dir.listFiles() ?: return
        for (child in children) {
            val childCanon = runCatching { child.canonicalPath }.getOrNull() ?: continue
            if (childCanon in protectedRoots) continue
            if (child.isDirectory && !isSymlink(child)) {
                deleteContentsSafely(child, protectedRoots)
                runCatching { child.delete() }
            } else if (child.isFile) {
                runCatching { child.delete() }
            }
        }
    }

    private fun protectedPaths(): Set<String> = listOfNotNull(
        context.getDatabasePath("vivigpt.db").parentFile,
        File(context.filesDir, "datastore"),
        File(context.dataDir, "shared_prefs"),
        context.codeCacheDir,
    ).mapNotNull { runCatching { it.canonicalPath }.getOrNull() }.toSet()

    suspend fun scan(): StorageScanReport = withContext(Dispatchers.IO) {
        val entries = mutableListOf<StorageEntryItem>()

        val cacheDir = context.cacheDir
        val (cacheBytes, cacheCount) = dirStats(cacheDir)
        entries += StorageEntryItem(
            id = "app_cache",
            label = "App Cache",
            detail = "Temporary images, thumbnails & HTTP cache",
            kind = StorageCleanupKind.APP_CACHE,
            bytes = cacheBytes,
            fileCount = cacheCount,
            cleanable = cacheBytes > 0L,
            path = cacheDir.absolutePath,
        )

        context.externalCacheDir?.let { extCache ->
            val (extBytes, extCount) = dirStats(extCache)
            entries += StorageEntryItem(
                id = "external_cache",
                label = "External Cache",
                detail = "Cached media and exported temp files",
                kind = StorageCleanupKind.EXTERNAL_CACHE,
                bytes = extBytes,
                fileCount = extCount,
                cleanable = extBytes > 0L,
                path = extCache.absolutePath,
            )
        }

        val webProfile = File(context.dataDir, "app_webview/Default")
        val webCacheRoots = listOf(
            File(context.cacheDir, "WebView"),
            File(webProfile, "Cache"),
            File(webProfile, "Code Cache"),
            File(webProfile, "GPUCache"),
            File(webProfile, "Service Worker"),
        )
        var webBytes = 0L
        var webCount = 0
        webCacheRoots.forEach {
            val (b, c) = dirStats(it)
            webBytes += b
            webCount += c
        }
        entries += StorageEntryItem(
            id = "web_data",
            label = "WebView Data & Cookies",
            detail = "In-app preview cookies, local storage & cache",
            kind = StorageCleanupKind.WEB_DATA,
            bytes = webBytes,
            fileCount = webCount,
            cleanable = true,
            path = webProfile.absolutePath,
        )

        val chatImagesDir = File(context.filesDir, "chat_images")
        val (imgBytes, imgCount) = dirStats(chatImagesDir)
        entries += StorageEntryItem(
            id = "chat_images",
            label = "Saved Chat Images",
            detail = "Cached copies of attached and pasted images",
            kind = StorageCleanupKind.CHAT_IMAGES,
            bytes = imgBytes,
            fileCount = imgCount,
            cleanable = imgBytes > 0L,
            path = chatImagesDir.absolutePath,
        )

        val localModelsDir = File(context.noBackupFilesDir, "local-models")
        val (modelBytes, modelCount) = dirStats(localModelsDir)
        entries += StorageEntryItem(
            id = "local_models",
            label = "Offline Local Models",
            detail = "Downloaded GGUF / Safetensors files",
            kind = StorageCleanupKind.LOCAL_MODELS,
            bytes = modelBytes,
            fileCount = modelCount,
            cleanable = modelBytes > 0L,
            path = localModelsDir.absolutePath,
        )

        val dbFiles = listOf("vivigpt.db", "vivigpt.db-wal", "vivigpt.db-shm", "vivigpt.db-journal")
            .map { context.getDatabasePath(it) }
        val dbBytes = dbFiles.filter { it.exists() }.sumOf { it.length() }
        val dbCount = dbFiles.count { it.exists() }
        entries += StorageEntryItem(
            id = "db_protected",
            label = "Chats, Memories & Usage DB",
            detail = "Protected Room database (export memories to back up)",
            kind = StorageCleanupKind.DATABASE_PROTECTED,
            bytes = dbBytes,
            fileCount = dbCount,
            cleanable = false,
            path = context.getDatabasePath("vivigpt.db").absolutePath,
        )

        val datastoreDir = File(context.filesDir, "datastore")
        val (dsBytes, dsCount) = dirStats(datastoreDir)
        entries += StorageEntryItem(
            id = "datastore_protected",
            label = "Settings & Provider Keys",
            detail = "Protected DataStore preferences",
            kind = StorageCleanupKind.DATASTORE_PROTECTED,
            bytes = dsBytes,
            fileCount = dsCount,
            cleanable = false,
            path = datastoreDir.absolutePath,
        )

        StorageScanReport(
            entries = entries,
            totalBytes = entries.sumOf { it.bytes },
            cleanableBytes = entries.filter { it.cleanable }.sumOf { it.bytes },
            scannedAtMs = System.currentTimeMillis(),
        )
    }

    suspend fun clean(
        selectedIds: Set<String>,
        onClearWebCacheDb: (suspend () -> Unit)? = null,
    ): StorageCleanupResult = withContext(Dispatchers.IO) {
        val report = scan()
        val protected = protectedPaths()
        var freed = 0L
        var cleaned = 0
        val errors = mutableListOf<String>()

        for (entry in report.entries) {
            if (entry.id !in selectedIds || !entry.cleanable) continue
            try {
                when (entry.kind) {
                    StorageCleanupKind.APP_CACHE -> deleteContentsSafely(context.cacheDir, protected)
                    StorageCleanupKind.EXTERNAL_CACHE -> context.externalCacheDir?.let {
                        deleteContentsSafely(it, protected)
                    }
                    StorageCleanupKind.WEB_DATA -> {
                        withContext(Dispatchers.Main) {
                            runCatching { WebStorage.getInstance().deleteAllData() }
                            runCatching {
                                CookieManager.getInstance().apply {
                                    removeAllCookies(null)
                                    flush()
                                }
                            }
                            runCatching { WebViewDatabase.getInstance(context).clearHttpAuthUsernamePassword() }
                            runCatching {
                                WebView(context).apply {
                                    clearCache(true)
                                    clearHistory()
                                    destroy()
                                }
                            }
                        }
                        val profile = File(context.dataDir, "app_webview/Default")
                        listOf(
                            File(context.cacheDir, "WebView"),
                            File(profile, "Cache"),
                            File(profile, "Code Cache"),
                            File(profile, "GPUCache"),
                            File(profile, "Service Worker"),
                        ).forEach { deleteContentsSafely(it, protected) }
                        onClearWebCacheDb?.invoke()
                    }
                    StorageCleanupKind.CHAT_IMAGES -> deleteContentsSafely(
                        File(context.filesDir, "chat_images"),
                        protected,
                    )
                    StorageCleanupKind.LOCAL_MODELS -> deleteContentsSafely(
                        File(context.noBackupFilesDir, "local-models"),
                        protected,
                    )
                    StorageCleanupKind.DATABASE_PROTECTED,
                    StorageCleanupKind.DATASTORE_PROTECTED,
                    -> continue
                }
                freed += entry.bytes
                cleaned++
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errors += "${entry.label}: ${e.message ?: e.javaClass.simpleName}"
            }
        }
        StorageCleanupResult(freedBytes = freed, cleanedCount = cleaned, errors = errors)
    }

    companion object {
        fun formatBytes(bytes: Long): String {
            if (bytes < 1024L) return "$bytes B"
            val kb = bytes / 1024.0
            if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
            val mb = kb / 1024.0
            if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
            return String.format(Locale.US, "%.2f GB", mb / 1024.0)
        }
    }
}
