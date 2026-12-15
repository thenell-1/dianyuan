package com.fengkao.timetable.ui.import

import android.annotation.SuppressLint
import android.content.Intent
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import com.fengkao.timetable.TimetableApp
import com.fengkao.timetable.data.dongdian.DongdianSemester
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
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.coroutines.resume

private data class QuickPortal(val label: String, val url: String)

private val NationalQuickPortals = listOf(
    QuickPortal("学校教务系统", "https://jw.gxdlxy.com/"),
)

/** 与自动同步同一口径：JS 迟迟不回调说明页面正在导航或脚本被丢弃，不能无限等待。 */
private const val SCAN_JS_TIMEOUT_MS = 10_000L

/** 扫描超时：用户多半是在首页/菜单页点的导入，直接告诉他该去哪儿。 */
private const val SCAN_TIMEOUT_MESSAGE =
    "扫描超时，请先进入「个人学期课表」页面，等课表显示出来再点导入"

/**
 * 未识别到课表时的原因说明。
 *
 * 识别脚本要求页面里存在「课程表表格」——正方用 `#kbgrid_table_0`、强智用 `#kbtable`、
 * 其余教务用「表头至少 5 列是「星期一」～「星期日」」的通用表格。三者都不满足时，
 * 当前页面就不是课表页（教务首页、成绩页、登录页同理），而不是"课表解析失败"。
 */
private const val NOT_A_TIMETABLE_PAGE =
    "当前页面不是课表页：没找到含「星期一」～「星期日」表头的课表表格。" +
        "请先登录教务并点开「个人学期课表」，等课表显示出来再点导入（如遇扫码页可点右上角切换电脑版）。"

/**
 * 广西电力职业技术学院强智教务课表导入页（参考 WakeUp 课程表 WebViewLoginFragment 多教务解析架构）：
 * 默认打开学校教务系统（jw.gxdlxy.com），内置强智教务（jsxsd）以及
 * 正方新教务（jwglxt）/ URP / 青果 / 树维等通用表格智能识别，并支持一键切换电脑版/手机版 UA。
 */
class NationalImportActivity : ComponentActivity() {
    private val container get() = (application as TimetableApp).container
    private var webView: WebView? = null
    private var mobileUa: String = ""
    private var desktopUa: String = ""

    private var urlInput by mutableStateOf("https://jw.gxdlxy.com/")
    private var desktopMode by mutableStateOf(false)
    private var loadProgress by mutableIntStateOf(0)
    private var canGoBack by mutableStateOf(false)
    private var statusMessage by mutableStateOf("已打开学校教务系统，登录后进入个人学期课表页，点底部「一键识别导入」")
    private var reading by mutableStateOf(false)
    private var saving by mutableStateOf(false)
    private var preview by mutableStateOf<NationalPreview?>(null)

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
                NationalImportContent()
            }
        }
    }

    @Composable
    private fun NationalImportContent() {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
                // 顶部栏：返回 + 网址输入框 + 电脑/手机UA切换 + 刷新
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
                            this@NationalImportActivity,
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

                // 快捷入口条
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    NationalQuickPortals.forEach { portal ->
                        AssistChip(
                            onClick = { navigateTo(portal.url) },
                            label = { Text(portal.label, fontSize = 11.5.sp) },
                        )
                    }
                }

                Text(
                    statusMessage,
                    color = InkGray,
                    fontSize = 11.5.sp,
                    maxLines = 3,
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
                        onClick = ::extractCurrentPage,
                        enabled = !reading && !saving,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(if (reading) "正在识别当前页课表…" else "一键识别并导入当前页课表")
                    }
                }
            }
        }

        preview?.let { data ->
            NationalConfirmDialog(
                data = data,
                saving = saving,
                onDate = { preview = data.copy(monday = it) },
                onCancel = { preview = null },
                onSave = { saveImported(data) },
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
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                if (!url.isNullOrBlank()) urlInput = url
                canGoBack = view?.canGoBack() == true
                CookieManager.getInstance().flush()
            }

            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                super.onReceivedError(view, request, error)
                // 仅主框架错误才提示，避免子资源失败误报
                if (request?.isForMainFrame == true) {
                    val code = error?.errorCode ?: -1
                    val desc = error?.description?.toString().orEmpty()
                    statusMessage = "页面加载失败（错误码 $code）：$desc"
                }
            }

            override fun onReceivedHttpError(view: WebView?, request: WebResourceRequest?, errorResponse: WebResourceResponse?) {
                super.onReceivedHttpError(view, request, errorResponse)
                if (request?.isForMainFrame == true) {
                    statusMessage = "服务器返回错误：HTTP ${errorResponse?.statusCode}"
                }
            }

            override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
                // 证书校验失败：绝不放行，防止中间人窃取教务登录会话
                handler?.cancel()
                statusMessage = "证书校验失败，已阻止加载：${error?.primaryError}"
            }
        }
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

    private fun extractCurrentPage() {
        val view = webView ?: return
        if (reading || saving) return
        reading = true
        statusMessage = "正在扫描当前页面（支持正方 / 强智 / URP / 青果等主流教务）…"
        lifecycleScope.launch {
            try {
                val script = assets.open("national_timetable_extract.js").bufferedReader().use { it.readText() }
                // 页面正在加载/跳转时，旧文档的 evaluateJavascript 回调可能永远不来（主框架导航会丢弃它），
                // 没有超时就会永久停在「正在扫描当前页面…」且按钮永久禁用，因此与自动同步同一口径加 10s 上限。
                val rawResult = evaluateJs(view, script)
                if (rawResult == null) {
                    statusMessage = SCAN_TIMEOUT_MESSAGE
                    return@launch
                }
                val decoded = unwrapJsString(rawResult)
                when (DongdianSemester.status(decoded)) {
                    "ready" -> {
                        val semester = DongdianSemester.parse(decoded)
                        // 记录真实课表页地址，供后台自动同步直接复用，避免猜错入口
                        val sourceUrl = runCatching { org.json.JSONObject(decoded).optString("sourceUrl") }.getOrNull()
                        com.fengkao.timetable.data.sync.ScheduleSyncEngine.rememberTimetableUrl(
                            this@NationalImportActivity,
                            sourceUrl?.takeIf { it.startsWith("http") } ?: view.url,
                        )
                        val settings = container.settings.first()
                        val monday = container.dongdian.suggestedMonday(semester.term, settings)
                        preview = NationalPreview(semester, monday)
                        statusMessage = "成功识别 ${semester.courses.size} 个课程时段，请确认保存。"
                    }
                    // 脚本自身抛错（页面结构异常 / 编码问题），如实回显，不要伪造成"没识别到课表"
                    "error" -> statusMessage = "识别脚本出错：${extractMessage(decoded)}"
                    // 其余情况（login / null / 其它）都归为「当前页面不是课表页」：
                    // 登录页、首页、成绩页同样不是课表页，这个提示对它们都成立。
                    else -> statusMessage = NOT_A_TIMETABLE_PAGE
                }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                statusMessage = "识别失败：${e.message ?: "请确认已停留在完整学期课表页面"}"
            } finally {
                // withTimeoutOrNull 只取消内部子协程，本协程照常走到这里，按钮一定能恢复可点
                reading = false
            }
        }
    }

    private suspend fun evaluateJs(view: WebView, script: String): String? =
        withTimeoutOrNull(SCAN_JS_TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                view.evaluateJavascript(script) { value ->
                    if (cont.isActive) cont.resume(value.orEmpty())
                }
            }
        }

    /** 读取识别脚本自报的错误信息（`{status:"error", message:"…"}`）。 */
    private fun extractMessage(payload: String): String =
        runCatching { org.json.JSONObject(payload).optString("message") }
            .getOrNull()
            .orEmpty()
            .ifBlank { "请刷新页面后重试" }

    private fun unwrapJsString(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed == "null") return ""
        return runCatching {
            val parsed = JSONTokener(trimmed).nextValue()
            parsed as? String ?: trimmed
        }.getOrDefault(trimmed)
    }

    private fun saveImported(data: NationalPreview) {
        if (saving) return
        saving = true
        lifecycleScope.launch {
            try {
                container.dongdian.save(data.semester, data.monday)
                // 手动导入也算一次同步，避免自动任务立刻重复抓取
                container.settings.setScheduleSyncedAt(System.currentTimeMillis())
                com.fengkao.timetable.data.sync.ScheduleSyncScheduler.ensureScheduled(this@NationalImportActivity)
                val term = data.semester.term
                setResult(
                    RESULT_OK,
                    Intent()
                        .putExtra("dongdian_year", term.xnm)
                        .putExtra("dongdian_term", term.term),
                )
                preview = null
                finish()
            } catch (e: Exception) {
                saving = false
                statusMessage = "保存失败：${e.message ?: "请重试"}"
            }
        }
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
}

private data class NationalPreview(
    val semester: DongdianSemester,
    val monday: LocalDate,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NationalConfirmDialog(
    data: NationalPreview,
    saving: Boolean,
    onDate: (LocalDate) -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit,
) {
    var picking by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!saving) onCancel() },
        title = { Text("确认导入课表", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("学期：${data.semester.term.label}")
                Text("✓ 共识别 ${data.semester.courses.size} 个课程时段 · ${data.semester.maxWeek} 周")
                Text("第一周周一：${data.monday}")
                TextButton(enabled = !saving, onClick = { picking = true }) { Text("修改开学第一周周一") }
            }
        },
        confirmButton = {
            TextButton(enabled = !saving, onClick = onSave) {
                Text(if (saving) "保存中…" else "确认导入")
            }
        },
        dismissButton = {
            TextButton(enabled = !saving, onClick = onCancel) { Text("取消") }
        },
    )
    if (picking) {
        val dayMillis = 86_400_000L
        val picker = rememberDatePickerState(
            initialSelectedDateMillis = data.monday.toEpochDay() * dayMillis,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                    LocalDate.ofEpochDay(utcTimeMillis / dayMillis).dayOfWeek == DayOfWeek.MONDAY
            },
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(enabled = picker.selectedDateMillis != null, onClick = {
                    picker.selectedDateMillis?.let { onDate(LocalDate.ofEpochDay(it / dayMillis)) }
                    picking = false
                }) { Text("确定") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("取消") } },
        ) { DatePicker(picker) }
    }
}
