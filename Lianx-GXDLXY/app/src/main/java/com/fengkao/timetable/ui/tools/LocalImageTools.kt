package com.fengkao.timetable.ui.tools

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.media.ExifInterface
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.work.CoroutineWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.roundToInt

class CampusToolFileProvider : FileProvider()

internal data class ImageEdit(
    val turns: Int = 0, val left: Float = 0f, val top: Float = 0f, val right: Float = 0f, val bottom: Float = 0f,
)

internal data class PdfImage(val uri: Uri, val local: File? = null, val edit: ImageEdit = ImageEdit())

internal object LocalImageTools {
    const val Folder = "campus-image-tools"
    fun file(context: Context, prefix: String, suffix: String): File =
        File.createTempFile(prefix, suffix, File(context.cacheDir, Folder).apply { mkdirs() }).also {
            WorkManager.getInstance(context).enqueue(
                OneTimeWorkRequestBuilder<ImageCacheCleanup>().setInitialDelay(2, TimeUnit.HOURS).build(),
            )
        }

    fun uri(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.campus-tool-files", file)

    fun bitmap(context: Context, uri: Uri, maxSide: Int, edit: ImageEdit = ImageEdit()): Bitmap {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        require(bounds.outWidth > 0 && bounds.outHeight > 0)
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > maxSide * 2) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val raw = requireNotNull(resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) })
        val orientation = runCatching {
            resolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
        }.getOrNull()
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.setRotate(90f); matrix.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.setRotate(-90f); matrix.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
        }
        matrix.postRotate((edit.turns % 4) * 90f)
        val rotated = if (matrix.isIdentity) raw else Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
        if (rotated !== raw) raw.recycle()
        val x = (rotated.width * edit.left).toInt().coerceIn(0, rotated.width - 1)
        val y = (rotated.height * edit.top).toInt().coerceIn(0, rotated.height - 1)
        val width = (rotated.width * (1f - edit.right)).toInt().coerceIn(x + 1, rotated.width) - x
        val height = (rotated.height * (1f - edit.bottom)).toInt().coerceIn(y + 1, rotated.height) - y
        val cropped = Bitmap.createBitmap(rotated, x, y, width, height)
        if (cropped !== rotated) rotated.recycle()
        val scale = minOf(1f, maxSide.toFloat() / max(cropped.width, cropped.height))
        if (scale == 1f) return cropped
        return scaled(cropped, (width * scale).roundToInt(), (height * scale).roundToInt()).also {
            if (it !== cropped) cropped.recycle()
        }
    }

    fun pdf(context: Context, images: List<PdfImage>, out: OutputStream) {
        require(images.size in 1..20)
        val document = PdfDocument()
        try {
            images.forEachIndexed { i, image ->
                val bitmap = bitmap(context, image.uri, 1150, image.edit)
                try {
                    val page = document.startPage(PdfDocument.PageInfo.Builder(595, 842, i + 1).create())
                    try {
                        val scale = minOf(559f / bitmap.width, 806f / bitmap.height)
                        val width = bitmap.width * scale
                        val height = bitmap.height * scale
                        val x = (595f - width) / 2
                        val y = (842f - height) / 2
                        page.canvas.drawColor(Color.WHITE)
                        page.canvas.drawBitmap(bitmap, null, RectF(x, y, x + width, y + height),
                            Paint(Paint.FILTER_BITMAP_FLAG))
                    } finally { document.finishPage(page) }
                } finally { bitmap.recycle() }
            }
            document.writeTo(out)
        } finally {
            document.close()
        }
    }

    fun jpeg(context: Context, uri: Uri, cap: Int?, width: Int?, height: Int?): ByteArray {
        var image = bitmap(context, uri, 1800)
        val fixed = width != null && height != null
        if (fixed) {
            val w = checkNotNull(width)
            val h = checkNotNull(height)
            val cropWidth = minOf(image.width, (image.height * w.toFloat() / h).roundToInt()).coerceAtLeast(1)
            val cropHeight = minOf(image.height, (image.width * h.toFloat() / w).roundToInt()).coerceAtLeast(1)
            val crop = Bitmap.createBitmap(image, (image.width - cropWidth) / 2, (image.height - cropHeight) / 2, cropWidth, cropHeight)
            if (crop !== image) image.recycle()
            image = scaled(crop, w, h)
            if (image !== crop) crop.recycle()
        }
        try {
            val buffer = ByteArrayOutputStream()
            repeat(12) {
                for (quality in intArrayOf(95, 88, 80, 72, 64, 55, 45, 35, 25, 15, 8)) {
                    buffer.reset()
                    check(image.compress(Bitmap.CompressFormat.JPEG, quality, buffer))
                    if (cap == null || buffer.size() <= cap) return buffer.toByteArray()
                }
                if (fixed) throw IllegalArgumentException("指定尺寸无法压到所选上限")
                val smaller = scaled(image, (image.width * .79f).roundToInt(), (image.height * .79f).roundToInt())
                if (smaller === image) throw IllegalArgumentException("无法压到所选上限")
                image.recycle()
                image = smaller
            }
            throw IllegalArgumentException("无法压到所选上限")
        } finally { image.recycle() }
    }

    private fun scaled(image: Bitmap, width: Int, height: Int): Bitmap =
        Bitmap.createScaledBitmap(image, width.coerceAtLeast(1), height.coerceAtLeast(1), true)
}

class ImageCacheCleanup(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val threshold = System.currentTimeMillis() - TimeUnit.HOURS.toMillis(1)
        File(applicationContext.cacheDir, LocalImageTools.Folder).listFiles().orEmpty().forEach {
            if (it.isFile && it.lastModified() <= threshold) it.delete()
        }
        return Result.success()
    }
}
