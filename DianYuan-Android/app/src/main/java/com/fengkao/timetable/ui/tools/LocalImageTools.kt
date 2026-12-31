package com.fengkao.timetable.ui.tools

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.work.CoroutineWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.io.File
import java.util.concurrent.TimeUnit

class CampusToolFileProvider : FileProvider()

/** 工具导出临时文件：仅保留综测 PDF 等导出能力所需的文件与 URI 生成。 */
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
