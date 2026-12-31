package com.fengkao.timetable.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.time.Duration
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * 更新清单结构，对应仓库根目录 update.json。
 *
 * @param versionCode 整数版本号，与 BuildConfig.VERSION_CODE 比对
 * @param versionName 展示用版本号，如 "1.0.3"
 * @param apkUrl      APK 直链（GitHub Release 附件或任意可直链下载的地址）
 * @param giteeApkUrl Gitee Release 附件直链（国内可直连，作为 GitHub 失败时的首选镜像）
 * @param giteeUrl    Gitee 发布页，供手动下载兜底
 * @param quarkUrl    夸克网盘分享页，作为访问不了 GitHub/Gitee 时的兜底入口
 * @param changelog   更新说明，多行文本
 * @param force       true 时对话框不可「稍后」，但仍允许去网盘下载
 */
@Serializable
data class AppUpdateInfo(
    val versionCode: Int,
    val versionName: String = "",
    val apkUrl: String = "",
    val giteeApkUrl: String = "",
    val giteeUrl: String = "",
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

    /** 清单拉取专用：单地址 8 秒超时，多镜像顺序回退时不至于等待过久 */
    private val manifestClient = client.newBuilder()
        .callTimeout(Duration.ofSeconds(8))
        .build()

    /** 下载 APK 专用：单镜像最多 4 分钟；连接 10 秒、读 30 秒，镜像挂起时尽快失败换下一个 */
    private val downloadClient = client.newBuilder()
        .connectTimeout(Duration.ofSeconds(10))
        .readTimeout(Duration.ofSeconds(30))
        .callTimeout(Duration.ofMinutes(4))
        .build()

    /**
     * 清单镜像按实测可达性排序：jsDelivr 多节点 + 国内 CDN + gh-proxy 兜底，
     * 直连 cdn.jsdelivr.net / raw.githubusercontent.com 放在最后（部分网络会连接重置或被解析到 127.0.0.1）。
     */
    private val manifests = listOf(
        // Gitee raw：国内直连最稳，作为第一优先
        "https://gitee.com/TheNell/dianyuan/raw/main/update.json",
        // GitHub raw 经国内加速镜像
        "https://fastly.jsdelivr.net/gh/thenell-1/dianyuan@main/update.json",
        "https://gcore.jsdelivr.net/gh/thenell-1/dianyuan@main/update.json",
        "https://testingcf.jsdelivr.net/gh/thenell-1/dianyuan@main/update.json",
        "https://cdn.jsdmirror.com/gh/thenell-1/dianyuan@main/update.json",
        "https://jsd.onmicrosoft.cn/gh/thenell-1/dianyuan@main/update.json",
        "https://gh-proxy.com/https://raw.githubusercontent.com/thenell-1/dianyuan/main/update.json",
        "https://cdn.jsdelivr.net/gh/thenell-1/dianyuan@main/update.json",
        "https://raw.githubusercontent.com/thenell-1/dianyuan/main/update.json",
    )

    /** 拉取最新版本清单；全部地址失败时返回 null。 */
    suspend fun checkLatest(): AppUpdateInfo? = withContext(Dispatchers.IO) {
        // 各镜像 CDN 的缓存刷新时间不一致，可能有的节点还停留在旧清单；
        // 因此并行拉取所有镜像，取 versionCode 最大的一份，避免被过期缓存挡住新版本。
        coroutineScope {
            val results = Channel<AppUpdateInfo?>(manifests.size)
            val jobs = manifests.map { url ->
                launch {
                    results.trySend(runCatching { fetchManifest(url) }.getOrNull())
                }
            }
            try {
                var best: AppUpdateInfo? = null
                var received = 0
                while (received < manifests.size) {
                    // 尚无任何结果时最多等 8 秒（单地址超时）；拿到第一份后只再等 1.5 秒收齐其余镜像，
                    // 不被慢镜像拖住手动检查的等待时间
                    val waitMs = if (best == null) 8_000L else 1_500L
                    val info = withTimeoutOrNull(waitMs) { results.receive() } ?: break
                    received++
                    if (info != null && info.versionCode > (best?.versionCode ?: -1)) best = info
                }
                best
            } finally {
                jobs.forEach { it.cancel() }
                results.close()
            }
        }
    }

    /** 异步拉取单份清单；协程取消时会一并取消 OkHttp 请求，避免被慢镜像拖住。 */
    private suspend fun fetchManifest(url: String): AppUpdateInfo = suspendCancellableCoroutine { cont ->
        // 附加时间戳绕过 CDN（jsDelivr @main 有约 12 小时缓存），避免发布新版本后长时间拉到旧清单
        val freshUrl = url + (if (url.contains('?')) "&" else "?") + "t=${System.currentTimeMillis()}"
        val request = Request.Builder()
            .url(freshUrl)
            .header("Cache-Control", "no-cache")
            .header("User-Agent", "DianYuan-Android")
            .build()
        val call = manifestClient.newCall(request)
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                val result = runCatching {
                    response.use { resp ->
                        check(resp.isSuccessful) { "HTTP ${resp.code}" }
                        val body = resp.body?.string().orEmpty()
                        check(body.isNotBlank()) { "empty manifest" }
                        json.decodeFromString<AppUpdateInfo>(body)
                    }
                }
                if (!cont.isActive) return
                result.onSuccess { cont.resume(it) }.onFailure { cont.resumeWithException(it) }
            }
        })
    }

    /** 下载 APK 到 cache/updates/，返回本地文件；失败返回 null。 */
    suspend fun download(
        info: AppUpdateInfo,
        onProgress: (Float) -> Unit,
    ): File? = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val name = "dianyuan-${info.versionName.ifBlank { info.versionCode.toString() }}.apk"
        val out = File(dir, name)
        // 候选下载地址：GitHub 加速代理优先（国内直连最稳），GitHub 直链放最后兜底，
        // 避免直连被墙时卡满整段超时才轮到代理；Gitee 附件若配置了也一并尝试。
        val urls = buildList {
            if (info.apkUrl.isNotBlank()) {
                if (info.apkUrl.contains("github.com")) {
                    listOf(
                        "https://gh-proxy.com/",
                        "https://ghproxy.net/",
                        "https://gh-proxy.org/",
                        "https://hk.gh-proxy.com/",
                    ).forEach { proxy -> add(proxy + info.apkUrl) }
                }
                add(info.apkUrl)
            }
            if (info.giteeApkUrl.isNotBlank()) add(info.giteeApkUrl)
        }
        urls.firstNotNullOfOrNull { url ->
            runCatching {
                // 每次尝试前清理旧包与上次残余，避免占用空间
                dir.listFiles()?.forEach { it.delete() }
                onProgress(0f)
                downloadFrom(url, out, onProgress)
                out
            }.onFailure { runCatching { out.delete() } }.getOrNull()
        }
    }

    private fun downloadFrom(url: String, out: File, onProgress: (Float) -> Unit) {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "DianYuan-Android")
            // 禁用透明压缩，保证 contentLength 与实际字节数一致，也避免代理返回压缩流导致校验误判
            .header("Accept-Encoding", "identity")
            .build()
        downloadClient.newCall(request).execute().use { resp ->
            check(resp.isSuccessful) { "HTTP ${resp.code}" }
            // 部分镜像失败时会返回 200 + HTML 错误页，不能当成 APK 写盘
            val contentType = resp.header("Content-Type").orEmpty().lowercase()
            check(!contentType.contains("text/html")) { "mirror returned html" }
            val body = resp.body ?: error("empty body")
            val total = body.contentLength()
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
                    // 下载不完整时不返回文件，避免把半截 APK 交给安装器
                    if (total > 0 && written != total) {
                        error("incomplete download $written/$total")
                    }
                }
            }
        }
        // 兜底校验：APK 本质是 ZIP，至少应以 "PK" 开头且体积合理
        check(out.length() >= 1_000_000L) { "apk too small: ${out.length()}" }
        val head = out.inputStream().use { stream -> ByteArray(2).also { stream.read(it) } }
        check(head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte()) { "not an apk (bad magic)" }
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
            // Application Context 启动 Activity 必须带 NEW_TASK，否则会抛异常导致安装调不起来
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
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
