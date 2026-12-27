package com.nexo.vivigpt.feature.localmodel.impl

import android.content.Context
import android.net.Uri
import com.nexo.vivigpt.core.model.GgufInspection
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Lightweight binary GGUF v1-v3 header inspector used to verify downloaded and SAF-imported models.
 */
object GgufMetadata {
    private val MAGIC = byteArrayOf('G'.code.toByte(), 'G'.code.toByte(), 'U'.code.toByte(), 'F'.code.toByte())
    private const val MAX_METADATA_ENTRIES_TO_SCAN = 128
    private const val MAX_STRING_BYTES = 64 * 1024

    fun inspectFile(file: File): GgufInspection {
        if (!file.exists() || !file.isFile) {
            return GgufInspection(valid = false, error = "File not found")
        }
        if (file.length() < 24L) {
            return GgufInspection(valid = false, error = "File too small (${file.length()} bytes)")
        }
        return runCatching {
            file.inputStream().buffered().use { inspectStream(it) }
        }.getOrElse { err ->
            GgufInspection(valid = false, error = err.message ?: "Unreadable file")
        }
    }

    fun inspectUri(context: Context, uri: Uri): GgufInspection {
        return runCatching {
            val stream = context.contentResolver.openInputStream(uri)
                ?: return GgufInspection(valid = false, error = "Unable to open selected file")
            BufferedInputStream(stream).use { inspectStream(it) }
        }.getOrElse { err ->
            GgufInspection(valid = false, error = err.message ?: "Unreadable URI")
        }
    }

    private fun inspectStream(stream: InputStream): GgufInspection {
        val data = DataInputStream(stream)
        val magic = ByteArray(4)
        data.readFully(magic)
        if (!magic.contentEquals(MAGIC)) {
            return GgufInspection(valid = false, error = "Invalid magic header")
        }
        val version = data.readUInt32LE().toInt()
        if (version !in 1..3) {
            return GgufInspection(valid = false, version = version, error = "Unsupported GGUF version $version")
        }
        val tensorCount = if (version == 1) data.readUInt32LE() else data.readInt64LE()
        val kvCount = if (version == 1) data.readUInt32LE() else data.readInt64LE()
        if (tensorCount < 0L || kvCount < 0L) {
            return GgufInspection(valid = false, version = version, error = "Corrupt tensor/metadata counts")
        }

        var architecture = ""
        var modelName = ""
        var contextLength = 0

        val limit = kvCount.coerceAtMost(MAX_METADATA_ENTRIES_TO_SCAN.toLong()).toInt()
        try {
            for (i in 0 until limit) {
                val key = data.readGgufString(version) ?: break
                val valueType = data.readUInt32LE().toInt()
                when {
                    key == "general.architecture" && valueType == TYPE_STRING -> {
                        architecture = data.readGgufString(version).orEmpty()
                    }
                    key == "general.name" && valueType == TYPE_STRING -> {
                        modelName = data.readGgufString(version).orEmpty()
                    }
                    architecture.isNotEmpty() && key == "$architecture.context_length" -> {
                        contextLength = readScalarInt(data, valueType)
                    }
                    else -> {
                        if (!skipGgufValue(data, valueType, version)) break
                    }
                }
                if (architecture.isNotEmpty() && modelName.isNotEmpty() && contextLength > 0) {
                    break
                }
            }
        } catch (_: EOFException) {
            // Header magic/version/counts already validated; metadata scan can stop early safely.
        } catch (_: IllegalStateException) {
            // Ignore oversized/unsupported metadata arrays beyond core header validation.
        }

        return GgufInspection(
            valid = true,
            version = version,
            tensorCount = tensorCount,
            kvCount = kvCount,
            architecture = architecture,
            modelName = modelName,
            contextLength = contextLength,
        )
    }

    private fun readScalarInt(data: DataInputStream, type: Int): Int = when (type) {
        TYPE_UINT8 -> data.readUnsignedByte()
        TYPE_INT8 -> data.readByte().toInt()
        TYPE_UINT16 -> data.readUInt16LE()
        TYPE_INT16 -> data.readInt16LE()
        TYPE_UINT32 -> data.readUInt32LE().toInt()
        TYPE_INT32 -> data.readInt32LE()
        TYPE_UINT64, TYPE_INT64 -> data.readInt64LE().toInt()
        else -> {
            skipGgufValue(data, type, 3)
            0
        }
    }

    private fun skipGgufValue(data: DataInputStream, type: Int, version: Int): Boolean {
        when (type) {
            TYPE_UINT8, TYPE_INT8, TYPE_BOOL -> data.skipFully(1)
            TYPE_UINT16, TYPE_INT16 -> data.skipFully(2)
            TYPE_UINT32, TYPE_INT32, TYPE_FLOAT32 -> data.skipFully(4)
            TYPE_UINT64, TYPE_INT64, TYPE_FLOAT64 -> data.skipFully(8)
            TYPE_STRING -> {
                val len = if (version == 1) data.readUInt32LE() else data.readInt64LE()
                if (len < 0L || len > 16L * 1024L * 1024L) return false
                data.skipFully(len)
            }
            TYPE_ARRAY -> {
                val elemType = data.readUInt32LE().toInt()
                val count = if (version == 1) data.readUInt32LE() else data.readInt64LE()
                if (count < 0L || count > 200_000L) return false
                val fixedSize = fixedScalarSize(elemType)
                if (fixedSize > 0) {
                    data.skipFully(count * fixedSize)
                } else {
                    if (count > 2_000L) return false
                    repeat(count.toInt()) {
                        if (!skipGgufValue(data, elemType, version)) return false
                    }
                }
            }
            else -> return false
        }
        return true
    }

    private fun fixedScalarSize(type: Int): Long = when (type) {
        TYPE_UINT8, TYPE_INT8, TYPE_BOOL -> 1L
        TYPE_UINT16, TYPE_INT16 -> 2L
        TYPE_UINT32, TYPE_INT32, TYPE_FLOAT32 -> 4L
        TYPE_UINT64, TYPE_INT64, TYPE_FLOAT64 -> 8L
        else -> -1L
    }

    private fun DataInputStream.readGgufString(version: Int): String? {
        val len = if (version == 1) readUInt32LE() else readInt64LE()
        if (len < 0L || len > MAX_STRING_BYTES.toLong()) return null
        val bytes = ByteArray(len.toInt())
        readFully(bytes)
        return String(bytes, Charsets.UTF_8)
    }

    private fun DataInputStream.skipFully(bytes: Long) {
        var remaining = bytes
        while (remaining > 0L) {
            val skipped = skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                val b = read()
                if (b == -1) throw EOFException()
                remaining -= 1L
            }
        }
    }

    private fun DataInputStream.readUInt16LE(): Int {
        val buf = ByteArray(2)
        readFully(buf)
        return ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN).short.toInt() and 0xFFFF
    }

    private fun DataInputStream.readInt16LE(): Int {
        val buf = ByteArray(2)
        readFully(buf)
        return ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN).short.toInt()
    }

    private fun DataInputStream.readUInt32LE(): Long {
        val buf = ByteArray(4)
        readFully(buf)
        return ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL
    }

    private fun DataInputStream.readInt32LE(): Int {
        val buf = ByteArray(4)
        readFully(buf)
        return ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN).int
    }

    private fun DataInputStream.readInt64LE(): Long {
        val buf = ByteArray(8)
        readFully(buf)
        return ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN).long
    }

    private const val TYPE_UINT8 = 0
    private const val TYPE_INT8 = 1
    private const val TYPE_UINT16 = 2
    private const val TYPE_INT16 = 3
    private const val TYPE_UINT32 = 4
    private const val TYPE_INT32 = 5
    private const val TYPE_FLOAT32 = 6
    private const val TYPE_BOOL = 7
    private const val TYPE_STRING = 8
    private const val TYPE_ARRAY = 9
    private const val TYPE_UINT64 = 10
    private const val TYPE_INT64 = 11
    private const val TYPE_FLOAT64 = 12
}
