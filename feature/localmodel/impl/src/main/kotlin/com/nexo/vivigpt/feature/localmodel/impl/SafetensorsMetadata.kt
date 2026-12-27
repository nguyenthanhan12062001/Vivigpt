package com.nexo.vivigpt.feature.localmodel.impl

import android.content.Context
import android.net.Uri
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class SafetensorsInspection(
    val valid: Boolean,
    val tensorCount: Long = 0L,
    val estimatedParams: Long = 0L,
    val dtypes: List<String> = emptyList(),
    val headerBytes: Long = 0L,
    val error: String? = null,
) {
    fun summary(): String {
        if (!valid) return error ?: "Invalid Safetensors header"
        val dtypeText = dtypes.take(3).joinToString("/").ifBlank { "unknown" }
        val paramLabel = when {
            estimatedParams >= 1_000_000_000L -> String.format("%.2fB", estimatedParams / 1_000_000_000.0)
            estimatedParams >= 1_000_000L -> String.format("%.1fM", estimatedParams / 1_000_000.0)
            estimatedParams > 0L -> "$estimatedParams"
            else -> "unknown"
        }
        return "Safetensors · $tensorCount tensors · ~$paramLabel params ($dtypeText)"
    }
}

/**
 * Safe binary header inspector for `.safetensors` files (8-byte LE header length + JSON metadata).
 */
object SafetensorsMetadata {
    private const val MAX_HEADER_BYTES = 16L * 1024L * 1024L
    private val json = Json { ignoreUnknownKeys = true }

    fun inspectFile(file: File): SafetensorsInspection {
        if (!file.exists() || !file.isFile) {
            return SafetensorsInspection(valid = false, error = "File not found")
        }
        if (file.length() < 16L) {
            return SafetensorsInspection(valid = false, error = "File too small (${file.length()} bytes)")
        }
        return runCatching {
            file.inputStream().buffered().use { inspectStream(it) }
        }.getOrElse { err ->
            SafetensorsInspection(valid = false, error = err.message ?: "Unreadable file")
        }
    }

    fun inspectUri(context: Context, uri: Uri): SafetensorsInspection {
        return runCatching {
            val stream = context.contentResolver.openInputStream(uri)
                ?: return SafetensorsInspection(valid = false, error = "Unable to open selected file")
            BufferedInputStream(stream).use { inspectStream(it) }
        }.getOrElse { err ->
            SafetensorsInspection(valid = false, error = err.message ?: "Unreadable URI")
        }
    }

    internal fun inspectStream(stream: InputStream): SafetensorsInspection {
        val data = DataInputStream(stream)
        val lenBuf = ByteArray(8)
        data.readFully(lenBuf)
        val headerLen = ByteBuffer.wrap(lenBuf).order(ByteOrder.LITTLE_ENDIAN).long
        if (headerLen <= 2L || headerLen > MAX_HEADER_BYTES) {
            return SafetensorsInspection(
                valid = false,
                headerBytes = headerLen,
                error = "Invalid Safetensors header length ($headerLen)",
            )
        }
        val headerBytes = ByteArray(headerLen.toInt())
        data.readFully(headerBytes)
        val text = String(headerBytes, Charsets.UTF_8)
        val obj = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull()
            ?: return SafetensorsInspection(valid = false, headerBytes = headerLen, error = "Malformed header JSON")

        var tensorCount = 0L
        var estimatedParams = 0L
        val dtypes = linkedSetOf<String>()

        for ((key, value) in obj) {
            if (key == "__metadata__") continue
            val entry = value as? JsonObject ?: continue
            tensorCount += 1L
            entry["dtype"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }?.let { dtypes.add(it) }
            val shape = entry["shape"] as? JsonArray
            if (shape != null && shape.isNotEmpty()) {
                var count = 1L
                var validShape = true
                for (dimEl in shape) {
                    val dim = dimEl.jsonPrimitive.longOrNull
                    if (dim == null || dim <= 0L) {
                        validShape = false
                        break
                    }
                    if (dim > Long.MAX_VALUE / count) {
                        validShape = false
                        break
                    }
                    count *= dim
                }
                if (validShape && estimatedParams <= Long.MAX_VALUE - count) {
                    estimatedParams += count
                }
            }
        }

        if (tensorCount == 0L) {
            return SafetensorsInspection(
                valid = false,
                headerBytes = headerLen,
                error = "Header contains no tensors",
            )
        }

        return SafetensorsInspection(
            valid = true,
            tensorCount = tensorCount,
            estimatedParams = estimatedParams,
            dtypes = dtypes.toList(),
            headerBytes = headerLen,
        )
    }
}
