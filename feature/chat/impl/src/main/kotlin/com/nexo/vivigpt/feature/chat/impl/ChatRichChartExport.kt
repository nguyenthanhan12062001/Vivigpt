package com.nexo.vivigpt.feature.chat.impl

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.provider.MediaStore
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import com.nexo.vivigpt.core.common.RichNode
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

internal fun buildChartMarkdownSummary(chart: RichNode.Chart): String = buildString {
    appendLine("### ${chart.title.ifBlank { "Chart" }}")
    chart.series.forEach { s ->
        appendLine("**${s.name}**: " + s.points.joinToString(", ") { "${it.label}=${formatRichNumber(it.value)} ${chart.unit}".trim() })
    }
    if (chart.caption.isNotBlank()) appendLine("\n_${chart.caption}_")
}

internal suspend fun exportChartBitmap(
    context: Context,
    chart: RichNode.Chart,
    seriesColors: List<Color>,
    isDark: Boolean,
): Boolean = withContext(Dispatchers.IO) {
    runCatching {
        val w = 1080
        val h = 640
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        c.drawColor(if (isDark) 0xFF131626.toInt() else 0xFFFFFFFF.toInt())
        val ink = if (isDark) 0xFFF2F4FF.toInt() else 0xFF11131A.toInt()
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink
            textSize = 42f
            typeface = Typeface.DEFAULT_BOLD
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink
            alpha = 180
            textSize = 26f
        }
        c.drawText(chart.title.ifBlank { "ViviGPT Chart" }, 48f, 72f, titlePaint)
        val pts = chart.series.firstOrNull()?.points.orEmpty()
        if (pts.isNotEmpty()) {
            val minV = chart.minY ?: minOf(0.0, pts.minOf { it.value })
            val maxV = chart.maxY ?: maxOf(1.0, pts.maxOf { it.value })
            val span = (maxV - minV).takeIf { it > 0.0 } ?: 1.0
            val padL = 72f; val padR = 48f; val padT = 130f; val padB = 540f
            val cell = (w - padL - padR) / pts.size.coerceAtLeast(1)
            val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = (seriesColors.firstOrNull() ?: ViviViolet).toArgb()
            }
            pts.forEachIndexed { idx, pt ->
                val frac = ((pt.value - minV) / span).toFloat().coerceIn(0.02f, 1f)
                val barH = (padB - padT) * frac
                val x = padL + idx * cell + cell * 0.2f
                c.drawRoundRect(x, padB - barH, x + cell * 0.6f, padB, 10f, 10f, barPaint)
                c.drawText(pt.label.take(10), x, padB + 38f, labelPaint)
            }
        }
        val fileName = "vivigpt_chart_${System.currentTimeMillis()}.png"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val cv = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/ViviGPT")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv)
                ?: error("MediaStore insert failed")
            context.contentResolver.openOutputStream(uri)?.use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            cv.clear()
            cv.put(MediaStore.Images.Media.IS_PENDING, 0)
            context.contentResolver.update(uri, cv, null, null)
        } else {
            val dir = File(context.cacheDir, "shared").apply { mkdirs() }
            val outFile = File(dir, fileName)
            FileOutputStream(outFile).use { bmp.compress(Bitmap.CompressFormat.PNG, 95, it) }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
            withContext(Dispatchers.Main) {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(intent, chart.title.ifBlank { "Share Chart" }))
            }
        }
        bmp.recycle()
        true
    }.getOrDefault(false)
}
