package com.nexo.vivigpt.feature.chat.impl

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import com.nexo.vivigpt.core.model.PendingAttachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.UUID

object AttachmentLoader {
    private const val MAX_IMAGE_EDGE_PX = 1024
    private const val MAX_DOC_BYTES = 160_000
    private const val MAX_EXTRACTED_CHARS = 12_000

    private val TEXT_EXTENSIONS = setOf(
        "txt", "md", "markdown", "json", "xml", "csv", "tsv", "yaml", "yml",
        "kt", "kts", "java", "py", "js", "ts", "tsx", "jsx", "html", "css",
        "sql", "sh", "gradle", "properties", "toml", "ini", "log", "c", "cpp", "h", "rs", "go",
    )

    suspend fun loadImage(context: Context, uri: Uri): Result<PendingAttachment> = withContext(Dispatchers.IO) {
        runCatching {
            val label = resolveUriLabel(context, uri, "image.jpg")
            val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Cannot open image stream")
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
            val sample = computeInSampleSize(bounds.outWidth, bounds.outHeight, MAX_IMAGE_EDGE_PX)
            val decoded = BitmapFactory.decodeByteArray(
                rawBytes,
                0,
                rawBytes.size,
                BitmapFactory.Options().apply { inSampleSize = sample },
            ) ?: error("Unsupported image format")
            val scaled = scaleDownIfNeeded(decoded, MAX_IMAGE_EDGE_PX)
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
            val jpegBytes = out.toByteArray()
            if (scaled !== decoded) scaled.recycle()
            decoded.recycle()
            val attachmentId = UUID.randomUUID().toString()
            val localFile = runCatching {
                val dir = java.io.File(context.filesDir, "chat_images").apply { mkdirs() }
                val file = java.io.File(dir, "$attachmentId.jpg")
                file.writeBytes(jpegBytes)
                file.absolutePath
            }.getOrDefault("")
            PendingAttachment(
                id = attachmentId,
                displayName = label,
                mimeType = "image/jpeg",
                isImage = true,
                base64Data = Base64.encodeToString(jpegBytes, Base64.NO_WRAP),
                sizeBytes = jpegBytes.size.toLong(),
                localPath = localFile,
            )
        }
    }

    suspend fun loadDocument(context: Context, uri: Uri): Result<PendingAttachment> = withContext(Dispatchers.IO) {
        runCatching {
            val label = resolveUriLabel(context, uri, "document")
            val mime = context.contentResolver.getType(uri).orEmpty()
            val ext = label.substringAfterLast('.', "").lowercase()
            if (mime.startsWith("image/")) {
                return@runCatching loadImage(context, uri).getOrThrow()
            }
            val buffer = ByteArrayOutputStream()
            context.contentResolver.openInputStream(uri)?.use { input ->
                val chunk = ByteArray(4096)
                var total = 0
                while (total < MAX_DOC_BYTES) {
                    val read = input.read(chunk, 0, minOf(chunk.size, MAX_DOC_BYTES - total))
                    if (read <= 0) break
                    buffer.write(chunk, 0, read)
                    total += read
                }
            } ?: error("Cannot open document stream")
            val bytes = buffer.toByteArray()
            val looksText = mime.startsWith("text/") ||
                mime in setOf("application/json", "application/xml", "application/javascript") ||
                ext in TEXT_EXTENSIONS ||
                isMostlyUtf8Printable(bytes)
            val extracted = if (looksText) {
                bytes.toString(Charsets.UTF_8).replace("\u0000", "").take(MAX_EXTRACTED_CHARS)
            } else {
                "[Binary file attached: $label (${bytes.size} bytes, MIME: ${mime.ifBlank { "unknown" }}). Content preview unavailable for binary format.]"
            }
            PendingAttachment(
                id = UUID.randomUUID().toString(),
                displayName = label,
                mimeType = mime.ifBlank { "text/plain" },
                isImage = false,
                extractedText = extracted,
                sizeBytes = bytes.size.toLong(),
            )
        }
    }

    private fun computeInSampleSize(width: Int, height: Int, maxEdge: Int): Int {
        var sample = 1
        var w = width
        var h = height
        while (w > maxEdge * 2 || h > maxEdge * 2) {
            w /= 2
            h /= 2
            sample *= 2
        }
        return sample.coerceAtLeast(1)
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val largest = maxOf(bitmap.width, bitmap.height)
        if (largest <= maxEdge) return bitmap
        val ratio = maxEdge.toFloat() / largest.toFloat()
        return Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * ratio).toInt().coerceAtLeast(1),
            (bitmap.height * ratio).toInt().coerceAtLeast(1),
            true,
        )
    }

    private fun isMostlyUtf8Printable(bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) return true
        val sampleLen = minOf(bytes.size, 512)
        var controlCount = 0
        for (i in 0 until sampleLen) {
            val b = bytes[i].toInt() and 0xFF
            if (b == 0 || (b < 9) || (b in 14..31)) controlCount++
        }
        return controlCount <= sampleLen / 20
    }
}
