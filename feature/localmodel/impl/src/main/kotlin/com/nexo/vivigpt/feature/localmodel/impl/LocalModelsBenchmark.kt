package com.nexo.vivigpt.feature.localmodel.impl

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import android.provider.OpenableColumns
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.components.ViviGlassCard
import java.io.File

internal data class BenchmarkMetrics(
    val readMbPerSec: Double,
    val freeRamGb: Double,
    val nativeStatus: String,
)

@Composable
internal fun IoAndRamBenchmarkCard(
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

internal fun readRamQuota(context: Context): HardwareQuota {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    val info = ActivityManager.MemoryInfo()
    am?.getMemoryInfo(info)
    val totalGb = info.totalMem / (1024f * 1024f * 1024f)
    val usedGb = (info.totalMem - info.availMem).coerceAtLeast(0L) / (1024f * 1024f * 1024f)
    return HardwareQuota(usedGb = usedGb, totalGb = totalGb)
}

internal fun readStorageQuota(): HardwareQuota {
    return runCatching {
        val stat = StatFs(Environment.getDataDirectory().path)
        val total = stat.totalBytes.toFloat() / (1024f * 1024f * 1024f)
        val free = stat.availableBytes.toFloat() / (1024f * 1024f * 1024f)
        HardwareQuota(usedGb = (total - free).coerceAtLeast(0f), totalGb = total)
    }.getOrDefault(HardwareQuota(0f, 0f))
}

internal fun runIoAndRamCheck(context: Context, readyFilePath: String?): BenchmarkMetrics {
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

internal fun queryFileMeta(context: Context, uri: Uri): Pair<String, Long> {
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
