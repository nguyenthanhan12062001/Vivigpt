package com.nexo.vivigpt.feature.localmodel.impl

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.nexo.vivigpt.core.common.PublicHttpAddresses
import com.nexo.vivigpt.core.data.LocalModelRepository
import com.nexo.vivigpt.core.model.LocalModelDownloadState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

/**
 * Process-level holder so WorkManager CoroutineWorkers can push progress back into the active repository.
 */
object LocalModelWorkerHost {
    @Volatile
    var repository: LocalModelRepository? = null
}

class GgufDownloadWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val modelId = inputData.getString(KEY_MODEL_ID)?.takeIf { it.isNotBlank() }
            ?: return@withContext Result.failure()
        val downloadUrl = inputData.getString(KEY_URL)?.takeIf { it.isNotBlank() }
            ?: return@withContext Result.failure()
        val expectedBytes = inputData.getLong(KEY_EXPECTED_BYTES, 0L)
        val repo = LocalModelWorkerHost.repository

        if (PublicHttpAddresses.validatePublicHttpUrl(downloadUrl).isFailure) {
            repo?.updateModelTransfer(modelId, LocalModelDownloadState.PAUSED, 0f, 0f)
            return@withContext Result.failure(Data.Builder().putString(KEY_ERROR, "Invalid download URL").build())
        }

        val modelsDir = File(applicationContext.noBackupFilesDir, "local-models").apply { mkdirs() }
        val safeName = modelId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val partFile = File(modelsDir, "$safeName.gguf.part")
        val finalFile = File(modelsDir, "$safeName.gguf")

        var downloadedBytes = if (partFile.exists()) partFile.length() else 0L
        val reqBuilder = Request.Builder().url(downloadUrl)
        if (downloadedBytes > 0L) {
            reqBuilder.header("Range", "bytes=$downloadedBytes-")
        }

        try {
            client.newCall(reqBuilder.build()).execute().use { response ->
                if (!response.isSuccessful && response.code != 206) {
                    if (response.code == 416 && downloadedBytes > 0L) {
                        partFile.delete()
                        downloadedBytes = 0L
                    } else {
                        val msg = "HTTP ${response.code}"
                        repo?.updateModelTransfer(modelId, LocalModelDownloadState.PAUSED, 0f, 0f)
                        return@withContext Result.failure(Data.Builder().putString(KEY_ERROR, msg).build())
                    }
                }

                val isResume = response.code == 206
                if (!isResume) {
                    downloadedBytes = 0L
                }
                val body = response.body ?: return@withContext Result.failure()
                val contentLength = body.contentLength()
                val totalBytes = when {
                    contentLength > 0L && isResume -> downloadedBytes + contentLength
                    contentLength > 0L -> contentLength
                    expectedBytes > 0L -> expectedBytes
                    else -> 0L
                }

                val startTimeMs = System.currentTimeMillis()
                var lastReportMs = 0L
                val buf = ByteArray(64 * 1024)

                FileOutputStream(partFile, isResume).use { out ->
                    body.byteStream().use { input ->
                        while (true) {
                            if (isStopped) {
                                val prog = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f
                                repo?.updateModelTransfer(modelId, LocalModelDownloadState.PAUSED, prog, 0f)
                                return@withContext Result.retry()
                            }
                            val read = input.read(buf)
                            if (read == -1) break
                            out.write(buf, 0, read)
                            downloadedBytes += read

                            val now = System.currentTimeMillis()
                            if (now - lastReportMs >= 450L) {
                                lastReportMs = now
                                val elapsedSec = ((now - startTimeMs) / 1000f).coerceAtLeast(0.25f)
                                val speedMb = (downloadedBytes / (1024f * 1024f)) / elapsedSec
                                val progress = if (totalBytes > 0L) {
                                    (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 0.99f)
                                } else {
                                    0f
                                }
                                repo?.updateModelTransfer(
                                    modelId = modelId,
                                    state = LocalModelDownloadState.DOWNLOADING,
                                    progress = progress,
                                    speedMbPerSec = speedMb,
                                )
                            }
                        }
                    }
                }

                val inspection = GgufMetadata.inspectFile(partFile)
                if (!inspection.valid) {
                    repo?.updateModelTransfer(modelId, LocalModelDownloadState.PAUSED, 0f, 0f)
                    return@withContext Result.failure(
                        Data.Builder().putString(KEY_ERROR, inspection.error ?: "Invalid GGUF file").build(),
                    )
                }

                if (finalFile.exists()) finalFile.delete()
                if (!partFile.renameTo(finalFile)) {
                    partFile.copyTo(finalFile, overwrite = true)
                    partFile.delete()
                }
                repo?.updateModelTransfer(
                    modelId = modelId,
                    state = LocalModelDownloadState.READY,
                    progress = 1f,
                    speedMbPerSec = 0f,
                    localFilePath = finalFile.absolutePath,
                    inspection = inspection,
                )
                Result.success()
            }
        } catch (e: Exception) {
            val prog = if (expectedBytes > 0L) (downloadedBytes.toFloat() / expectedBytes).coerceIn(0f, 0.99f) else 0f
            repo?.updateModelTransfer(modelId, LocalModelDownloadState.PAUSED, prog, 0f)
            Result.failure(Data.Builder().putString(KEY_ERROR, e.message ?: "Download failed").build())
        }
    }

    companion object {
        const val KEY_MODEL_ID = "model_id"
        const val KEY_URL = "download_url"
        const val KEY_EXPECTED_BYTES = "expected_bytes"
        const val KEY_ERROR = "error"

        fun uniqueWorkName(modelId: String): String = "gguf_download_$modelId"

        fun enqueue(context: Context, modelId: String, url: String, expectedBytes: Long) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val data = Data.Builder()
                .putString(KEY_MODEL_ID, modelId)
                .putString(KEY_URL, url)
                .putLong(KEY_EXPECTED_BYTES, expectedBytes)
                .build()
            val request = OneTimeWorkRequestBuilder<GgufDownloadWorker>()
                .setConstraints(constraints)
                .setInputData(data)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                uniqueWorkName(modelId),
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }

        fun cancel(context: Context, modelId: String) {
            WorkManager.getInstance(context).cancelUniqueWork(uniqueWorkName(modelId))
        }
    }
}
