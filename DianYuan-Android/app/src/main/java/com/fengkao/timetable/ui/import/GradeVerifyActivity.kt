package com.fengkao.timetable.ui.import

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.net.http.SslError
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import com.fengkao.timetable.data.comprehensive.GradeVerifier
import com.fengkao.timetable.data.dongdian.DongdianGrades
import com.fengkao.timetable.data.dongdian.TranscriptData
import com.fengkao.timetable.lockPhonePortrait
import com.fengkao.timetable.ui.theme.BrandGreen
import com.fengkao.timetable.ui.theme.InkDark
import com.fengkao.timetable.ui.theme.InkGray
import com.fengkao.timetable.ui.theme.TimetableTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONTokener
import kotlin.coroutines.resume

/** 执行 extract.js 的超时上限：与 ScheduleSyncEngine 的 JS 超时保持一致。 */
private const val GRADE_JS_TIMEOUT_MS = 10_000L

/** 权限缺失/加载失败/解析失败时的醒目错误色。 */
private val ErrorRed = Color(0xFFB91C1C)

private data class GradeQuickPortal(val label: String, val url: String)

private val GradeQuickPortals = listOf(
    GradeQuickPortal("学校教务系统", "https://jw.gxdlxy.com/"),
    GradeQuickPortal("成绩查询", "https://jw.gxdlxy.com/jsxsd/kscj/cjcx_list"),
)

/**
 * 教务系统成绩抓取页（强智 / 正方 / URP 等通用表格识别）：
 * 登录后进入「成绩查询」页，点底部按钮抓取，确认后把成绩单回传给综测页做比对。
 * 成绩仅用于本地校验，不上传、不存盘。
 */
class GradeVerifyActivity : ComponentActivity() {
    private var webView: WebView? = null
    private var mobileUa: String = ""
    private var desktopUa: String = ""

    private var urlInput by mutableStateOf("https://jw.gxdlxy.com/")
    private var desktopMode by mutableStateOf(false)
    private var loadProgress by mutableIntStateOf(0)
    private var canGoBack by mutableStateOf(false)
    private var statusMessage by mutableStateOf("登录教务系统后，进入「成绩查询 / 成绩查询」页面，点底部「抓取当前页成绩」")
    private var reading by mutableStateOf(false)
    /** 主文档加载失败：抓取按钮置灰，避免用户对着错误页反复空点。 */
    private var pageFailed by mutableStateOf(false)
    private var preview by mutableStateOf<TranscriptData?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lockPhonePortrait()
        enableEdgeToEdge()

        onBackPressedDispatcher.addCallback(this) {
            val view = webView
            if (view != null && view.canGoBack()) view.goBack() else finish()
        }

        setContent {
            TimetableTheme {
                GradeVerifyContent()
            }
        }
    }

    @Composable
    private fun GradeVerifyContent() {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(onClick = {
                        val view = webView
                        if (view != null && view.canGoBack()) view.goBack() else finish()
                    }) {
                        Icon(
                            if (canGoBack) Icons.AutoMirrored.Outlined.ArrowBack else Icons.Outlined.Close,
                            contentDescription = if (canGoBack) "返回" else "关闭",
                            tint = InkDark,
                        )
                    }
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        singleLine = true,
                        placeholder = { Text("输入本校教务系统网址", fontSize = 12.sp) },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { navigateTo(urlInput) }),
                        modifier = Modifier.weight(1f),
                        textStyle = LocalTextStyle.current.copy(fontSize = 12.5.sp),
                    )
                    IconButton(onClick = {
                        desktopMode = !desktopMode
                        applyUa(webView)
                        webView?.reload()
                        Toast.makeText(
                            this@GradeVerifyActivity,
                            if (desktopMode) "已切换电脑版（适合防扫码登录）" else "已切换手机版",
                            Toast.LENGTH_SHORT,
                        ).show()
                    }) {
                        Icon(
                            if (desktopMode) Icons.Outlined.Computer else Icons.Outlined.PhoneAndroid,
                            contentDescription = "切换电脑/手机版",
                            tint = if (desktopMode) BrandGreen else InkDark,
                        )
                    }
                    IconButton(onClick = { webView?.reload() }) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "刷新", tint = InkDark)
                    }
                }

                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GradeQuickPortals.forEach { portal ->
                        AssistChip(
                            onClick = { navigateTo(portal.url) },
                            label = { Text(portal.label, fontSize = 11.5.sp) },
                        )
                    }
                }

                Text(
                    statusMessage,
                    color = if (pageFailed) ErrorRed else InkGray,
                    fontSize = if (pageFailed) 12.5.sp else 11.5.sp,
                    fontWeight = if (pageFailed) FontWeight.SemiBold else null,
                    maxLines = if (pageFailed) 4 else 2,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                )

                if (loadProgress in 1..99) {
                    LinearProgressIndicator(
                        progress = { loadProgress / 100f },
                        modifier = Modifier.fillMaxWidth().height(2.5.dp),
                        color = BrandGreen,
                    )
                }

                AndroidView(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    factory = { ctx ->
                        createWebView(ctx).also { view ->
                            webView = view
                            view.loadUrl(urlInput)
                        }
                    },
                )

                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = ::extractGrades,
                        enabled = !reading && !pageFailed,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            when {
                                reading -> "正在抓取当前页成绩…"
                                pageFailed -> "页面加载失败，请刷新后重试"
                                else -> "抓取当前页成绩"
                            },
                        )
                    }
                }
            }
        }

        preview?.let { data ->
            GradeConfirmDialog(
                data = data,
                onCancel = { preview = null },
                onConfirm = { useTranscript(data) },
            )
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWebView(ctx: android.content.Context): WebView = WebView(ctx).apply {
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            setSupportMultipleWindows(false)
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            allowFileAccess = false
            allowContentAccess = false
            mobileUa = userAgentString
            desktopUa = userAgentString
                .replace(Regex("""\(Linux; Android[^)]*\)"""), "(X11; Linux x86_64)")
                .replace(" Mobile ", " ")
                .replace(" Version/4.0", "")
        }
        val web = this
        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(web, true)
        }
        webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                loadProgress = newProgress
            }
        }
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = request?.url?.toString().orEmpty()
                if (url.startsWith("http://") || url.startsWith("https://")) return false
                runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                return true
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                if (!url.isNullOrBlank()) urlInput = url
                canGoBack = view?.canGoBack() == true
                // 新导航开始：上一次的加载失败状态作废，抓取按钮恢复可用
                pageFailed = false
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                if (!url.isNullOrBlank()) urlInput = url
                canGoBack = view?.canGoBack() == true
                CookieManager.getInstance().flush()
            }

            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                super.onReceivedError(view, request, error)
                if (request?.isForMainFrame == true) {
                    val code = error?.errorCode ?: -1
                    val desc = error?.description?.toString().orEmpty()
                    markLoadFailed("页面加载失败（错误码 $code）：$desc")
                }
            }

            override fun onReceivedHttpError(view: WebView?, request: WebResourceRequest?, errorResponse: WebResourceResponse?) {
                super.onReceivedHttpError(view, request, errorResponse)
                if (request?.isForMainFrame == true) {
                    markLoadFailed("服务器返回错误：HTTP ${errorResponse?.statusCode}")
                }
            }

            override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
                // 证书校验失败：绝不放行，防止中间人窃取教务登录会话
                handler?.cancel()
                markLoadFailed("证书校验失败，已阻止加载：${error?.primaryError}")
            }
        }
    }

    /**
     * 主文档加载失败：把文案提到醒目样式、弹一次 Toast、并置灰抓取按钮。
     *
     * 原来只改一行 11.5sp 的灰色小字（maxLines = 2），用户几乎看不到，会在错误页上反复点抓取。
     */
    private fun markLoadFailed(message: String) {
        statusMessage = message
        pageFailed = true
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun applyUa(view: WebView?) {
        if (view == null || mobileUa.isBlank() || desktopUa.isBlank()) return
        view.settings.userAgentString = if (desktopMode) desktopUa else mobileUa
    }

    private fun navigateTo(raw: String) {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return
        val target = when {
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            trimmed.contains(".") && !trimmed.contains(" ") -> "https://$trimmed"
            else -> "https://www.baidu.com/s?wd=${Uri.encode("$trimmed 教务系统")}"
        }
        urlInput = target
        webView?.loadUrl(target)
    }

    private fun extractGrades() {
        val view = webView ?: return
        if (reading) return
        // 剪裁掉联网权限的安装包（如 demo 变体）无法访问教务，先拦截并说明真实原因，
        // 否则 WebView 只会报一个 ERROR_UNKNOWN(-1)，把排障方向引到"教务站点/解析出错"。
        if (checkSelfPermission(Manifest.permission.INTERNET) != PackageManager.PERMISSION_GRANTED) {
            statusMessage = "当前安装包未开启联网权限（演示版不联网），无法读取教务成绩"
            pageFailed = true
            return
        }
        reading = true
        statusMessage = "正在扫描当前页面的成绩表格…"
        lifecycleScope.launch {
            try {
                val script = assets.open("national_grade_extract.js").bufferedReader().use { it.readText() }
                val rawResult = evaluateJs(view, script)
                if (rawResult == null) {
                    // withTimeoutOrNull 超时：WebView 一直没有回调，页面多半还在加载或已被中断
                    statusMessage = "抓取超时，请等成绩页面加载完成后再试"
                    return@launch
                }
                val decoded = unwrapJsString(rawResult)
                val stats = DongdianGrades.stats(decoded)
                when (val status = DongdianGrades.status(decoded)) {
                    "ready" -> {
                        val transcript = DongdianGrades.parse(decoded)
                        if (transcript != null && transcript.totalCourses > 0) {
                            preview = transcript
                            statusMessage = "成功抓取 ${transcript.totalCourses} 门成绩（${transcript.semesters.size} 个学期），请确认。"
                        } else {
                            statusMessage = emptyParseMessage(stats)
                        }
                    }
                    "empty" -> statusMessage = emptyParseMessage(stats)
                    "login" -> statusMessage =
                        "未检测到成绩表格。请先登录教务，并进入「成绩查询」页面让成绩表显示出来"
                    "error" -> statusMessage =
                        "页面脚本没有返回结果（WebView 可能被中断），请刷新后重试"
                    else -> statusMessage = "未识别的返回状态：$status"
                }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                statusMessage = "抓取失败：${e.message ?: "请确认已停留在成绩查询页面"}"
            } finally {
                // 无论成功、失败、超时还是提前 return，按钮都必须恢复可用
                reading = false
            }
        }
    }

    /** 「识别到成绩表但一条都没解析成功」的诊断文案，带上行数便于排障。 */
    private fun emptyParseMessage(stats: DongdianGrades.ExtractStats): String =
        if (stats.rows > 0) {
            "识别到 ${stats.rows} 行成绩，但一条都没解析成功，可能是成绩列格式不支持"
        } else {
            "未解析到有效成绩，请确认当前页是完整的成绩列表（含课程名与成绩两列）。"
        }

    /**
     * 执行 extract.js 并等待结果。
     *
     * 返回 null 表示**超时**（WebView 一直没有回调），空字符串表示脚本返回了空值。
     * 超时兜底与 [com.fengkao.timetable.data.sync.ScheduleSyncEngine] 的 JS 超时保持一致：
     * 没有它的话，页面在跳转/错误页时协程永不返回，抓取按钮会永久卡在「正在抓取当前页成绩…」。
     */
    private suspend fun evaluateJs(view: WebView, script: String): String? =
        withTimeoutOrNull(GRADE_JS_TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                view.evaluateJavascript(script) { value ->
                    if (cont.isActive) cont.resume(value.orEmpty())
                }
            }
        }

    private fun unwrapJsString(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed == "null") return ""
        return runCatching {
            val parsed = JSONTokener(trimmed).nextValue()
            parsed as? String ?: trimmed
        }.getOrDefault(trimmed)
    }

    private fun useTranscript(data: TranscriptData) {
        val json = GradeVerifier.encodeTranscript(data)
        setResult(RESULT_OK, Intent().putExtra(EXTRA_TRANSCRIPT_JSON, json))
        preview = null
        finish()
    }

    override fun onDestroy() {
        CookieManager.getInstance().flush()
        webView?.apply {
            stopLoading()
            destroy()
        }
        webView = null
        super.onDestroy()
    }

    companion object {
        const val EXTRA_TRANSCRIPT_JSON = "grade_transcript_json"
    }
}

@Composable
private fun GradeConfirmDialog(
    data: TranscriptData,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("确认使用这份成绩", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("✓ 共抓取 ${data.totalCourses} 门成绩 · ${data.semesters.size} 个学期")
                Text("将与你在综测页录入的课程逐条比对，不一致处会标出并可一键覆盖。", color = InkGray, fontSize = 12.sp)
                val names = data.semesters.flatMap { it.courses }.take(10).joinToString("、") { it.course }
                if (names.isNotBlank()) {
                    Text("预览：$names${if (data.totalCourses > 10) " 等" else ""}", color = InkGray, fontSize = 11.sp)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("开始校验") }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text("取消") }
        },
    )
}
