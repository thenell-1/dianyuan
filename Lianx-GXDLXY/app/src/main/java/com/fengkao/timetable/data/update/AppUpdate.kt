package com.fengkao.timetable.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.time.Duration

/**
 * 更新清单结构，对应仓库根目录 update.json。
 *
 * @param versionCode 整数版本号，与 BuildConfig.VERSION_CODE 比对
 * @param versionName 展示用版本号，如 "1.0.3"
 * @param apkUrl      APK 直链（GitHub Release 附件或任意可直链下载的地址）
 * @param quarkUrl    夸克网盘分享页，作为访问不了 GitHub 时的兜底入口
 * @param changelog   更新说明，多行文本
 * @param force       true 时对话框不可「稍后」，但仍允许去网盘下载
 */
@Serializable
data class AppUpdateInfo(
    val versionCode: Int,
    val versionName: String = "",
    val apkUrl: String = "",
    val quarkUrl: String = "",
    val changelog: String = "",
    val force: Boolean = false,
)

/**
 * 应用更新仓库：无状态，只负责拉取清单、下载 APK 与调起安装。
 * 清单优先走 jsDelivr CDN（国内访问快），失败回退 GitHub raw。
 */
internal class AppUpdateRepository(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient.Builder()
        .callTimeout(Duration.ofSeconds(15))
        .build()

    private val manifests = listOf(
        "https://cdn.jsdelivr.net/gh/thenell-1/dianyuan@main/update.json",
        "https://raw.githubusercontent.com/thenell-1/dianyuan/main/update.json",
    )

    /** 拉取最新版本清单；全部地址失败时返回 null。 */
    suspend fun checkLatest(): AppUpdateInfo? = withContext(Dispatchers.IO) {
        manifests.firstNotNullOfOrNull { url ->
            runCatching { fetchManifest(url) }.getOrNull()
        }
    }

    private fun fetchManifest(url: String): AppUpdateInfo {
        val request = Request.Builder()
            .url(url)
            .header("Cache-Control", "no-cache")
            .build()
        client.newCall(request).execute().use { resp ->
            check(resp.isSuccessful) { "HTTP ${resp.code}" }
            val body = resp.body?.string().orEmpty()
            check(body.isNotBlank()) { "empty manifest" }
            return json.decodeFromString<AppUpdateInfo>(body)
        }
    }

    /** 下载 APK 到 cache/updates/，返回本地文件；失败返回 null。 */
    suspend fun download(
        info: AppUpdateInfo,
        onProgress: (Float) -> Unit,
    ): File? = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder().url(info.apkUrl).build()
            client.newCall(request).execute().use { resp ->
                check(resp.isSuccessful) { "HTTP ${resp.code}" }
                val body = resp.body ?: error("empty body")
                val total = body.contentLength()
                val dir = File(context.cacheDir, "updates").apply { mkdirs() }
                // 每次下载前清理旧包，避免占用空间
                dir.listFiles()?.forEach { it.delete() }
                val name = "dianyuan-${info.versionName.ifBlank { info.versionCode.toString() }}.apk"
                val out = File(dir, name)
                body.byteStream().use { input ->
                    out.outputStream().use { output ->
                        val buf = ByteArray(16 * 1024)
                        var written = 0L
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            output.write(buf, 0, read)
                            written += read
                            if (total > 0) onProgress((written.toFloat() / total).coerceIn(0f, 1f))
                        }
                    }
                }
                out
            }
        }.getOrNull()
    }

    /** 调起系统安装器安装缓存中的 APK。 */
    fun install(apk: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.campus-tool-files",
            apk,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    }

    /** 是否已授予「安装未知来源应用」权限。 */
    fun canInstallPackages(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()

    /** 跳转本应用的「安装未知来源应用」授权页，失败时回退到应用详情页；返回是否成功调起。 */
    fun openInstallSettings(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val packageUri = Uri.parse("package:${context.packageName}")
        val candidates = listOf(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, packageUri),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri),
        )
        return candidates.any { intent ->
            runCatching {
                // 仓库持有的是 Application Context：不带 NEW_TASK 会抛异常并被静默吞掉
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
            }.isSuccess
        }
    }
}
