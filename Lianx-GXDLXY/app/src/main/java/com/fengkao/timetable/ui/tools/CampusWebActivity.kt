package com.fengkao.timetable.ui.tools

import android.annotation.SuppressLint
import android.content.Context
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
import android.widget.HorizontalScrollView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.fengkao.timetable.lockPhonePortrait
import com.fengkao.timetable.ui.theme.BrandGreen
import com.fengkao.timetable.ui.theme.InkDark
import com.fengkao.timetable.ui.theme.InkGray
import com.fengkao.timetable.ui.theme.TimetableTheme
import java.util.Locale
import kotlin.math.roundToInt

internal object CampusWebLinks {
    const val JWXT_TITLE = "教务系统"
    const val JWXT_URL = "https://jw.gxdlxy.com/"
    const val JWXT_HINT = "用学号密码登录学校统一身份认证，直达强智教务系统"

    /** 意见反馈邮箱（开发者 QQ 邮箱，用于问题反馈与版本迭代）。 */
    const val FEEDBACK_EMAIL = "1852752590@qq.com"
}

/**
 * 与「导入课表」保持一致的桌面视口容器：
 * 学校统一身份认证与部分教务页面在手机 UA/窄屏下会强制跳转扫码或移动端绑定页；
 * 切换为 850dp 桌面视口 + Linux 桌面 Chrome UA 后，
 * 可直接使用「学号 + 密码」登录界面，并在登录页自动水平居中。
 */
private class DesktopViewportWebHost(
    context: Context,
    val webView: WebView,
) : HorizontalScrollView(context) {

    var desktopViewportEnabled: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                requestLayout()
            }
        }

    init {
        isHorizontalScrollBarEnabled = false
        isFillViewport = true
        addView(webView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        if (measuredWidth == 0 || measuredHeight == 0) return
        val targetWidth = if (desktopViewportEnabled) {
            val desktopWidth = (850 * resources.displayMetrics.density).roundToInt()
            maxOf(measuredWidth, desktopWidth)
        } else {
            measuredWidth
        }
        webView.measure(
            MeasureSpec.makeMeasureSpec(targetWidth, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(measuredHeight, MeasureSpec.EXACTLY),
        )
    }

    fun centerHorizontally() {
        post {
            val maxScroll = maxOf(0, webView.width - width)
            scrollTo(maxScroll / 2, 0)
        }
    }
}

/**
 * 校园在线服务内置浏览页：承载「教务系统直达」等交互式网页。
 * 复用与课表导入相同的桌面端统一身份认证登录模式（免扫码、直接学号密码登录），
 * 并在会话间持久化 Cookie，登录一次即可在多项服务间共享。
 */
class CampusWebActivity : ComponentActivity() {

    private var webHost: DesktopViewportWebHost? = null
    private var webView: WebView? = null
    private var mobileUa: String = ""
    private var desktopUa: String = ""
    private var usingDesktopUa: Boolean = false
    private var currentUrl by mutableStateOf("")
    private var pageTitle by mutableStateOf("")
    private var statusHint by mutableStateOf("")
    private var loadProgress by mutableIntStateOf(0)
    private var loading by mutableStateOf(true)
    private var canGoBack by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lockPhonePortrait()
        enableEdgeToEdge()

        val initialTitle = intent.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "校园服务" }
        val initialUrl = intent.getStringExtra(EXTRA_URL).orEmpty()
        val defaultHint = intent.getStringExtra(EXTRA_HINT).orEmpty()
        if (!isSafeHttpUrl(initialUrl)) {
            finish()
            return
        }
        pageTitle = initialTitle
        currentUrl = initialUrl
        statusHint = defaultHint

        onBackPressedDispatcher.addCallback(this) {
            val view = webView
            if (view != null && view.canGoBack()) {
                view.goBack()
            } else {
                finish()
            }
        }

        setContent {
            TimetableTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .safeDrawingPadding()
                            .imePadding(),
                    ) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onClick = {
                                val view = webView
                                if (view != null && view.canGoBack()) view.goBack() else finish()
                            }) {
                                Icon(
                                    if (canGoBack) Icons.AutoMirrored.Outlined.ArrowBack else Icons.Outlined.Close,
                                    contentDescription = if (canGoBack) "返回上一页" else "关闭",
                                    tint = InkDark,
                                )
                            }
                            Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                                Text(
                                    pageTitle,
                                    color = InkDark,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (statusHint.isNotBlank()) {
                                    Text(
                                        statusHint,
                                        color = InkGray,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            IconButton(onClick = { webView?.reload() }) {
                                Icon(Icons.Outlined.Refresh, contentDescription = "刷新", tint = InkDark)
                            }
                            IconButton(onClick = { openInExternalBrowser(currentUrl.ifBlank { initialUrl }) }) {
                                Icon(Icons.Outlined.OpenInBrowser, contentDescription = "在浏览器打开", tint = BrandGreen)
                            }
                        }

                        if (loading && loadProgress in 1..99) {
                            LinearProgressIndicator(
                                progress = { loadProgress / 100f },
                                modifier = Modifier.fillMaxWidth().height(2.5.dp),
                                color = BrandGreen,
                            )
                        }

                        AndroidView(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            factory = { ctx ->
                                val wv = createWebView(ctx, initialTitle, defaultHint)
                                val host = DesktopViewportWebHost(ctx, wv).apply {
                                    desktopViewportEnabled = needsDesktopViewport(initialUrl)
                                }
                                webView = wv
                                webHost = host
                                wv.loadUrl(initialUrl)
                                host
                            },
                        )
                    }
                }
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWebView(ctx: Context, fallbackTitle: String, defaultHint: String): WebView =
        WebView(ctx).apply {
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
                usingDesktopUa = false
            }
            val web = this
            CookieManager.getInstance().apply {
                setAcceptCookie(true)
                setAcceptThirdPartyCookies(web, true)
            }
            setDownloadListener { url, _, _, _, _ ->
                if (isSafeHttpUrl(url)) openInExternalBrowser(url)
            }
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    loadProgress = newProgress
                    loading = newProgress < 100
                }

                override fun onReceivedTitle(view: WebView?, title: String?) {
                    val cleaned = title?.trim().orEmpty()
                    if (cleaned.isNotBlank() && !cleaned.startsWith("http")) {
                        pageTitle = cleaned
                    } else if (pageTitle.isBlank()) {
                        pageTitle = fallbackTitle
                    }
                }
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val url = request?.url?.toString().orEmpty()
                    if (url.isBlank()) return true
                    if (isSafeHttpUrl(url)) {
                        // 登录页自动切电脑 UA（免扫码），登录完成跳回业务页自动切回手机 UA 适配移动屏
                        if (request?.isForMainFrame == true && request.method == "GET") {
                            val wantDesktop = isSchoolAuthHost(url)
                            if (wantDesktop != usingDesktopUa && view != null) {
                                applyUaForUrl(view, url)
                                view.loadUrl(url)
                                return true
                            }
                        }
                        return false
                    }
                    // 非 http/https 协议交由系统处理
                    runCatching {
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    }
                    return true
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    loading = true
                    if (!url.isNullOrBlank()) {
                        currentUrl = url
                        applyUaForUrl(view, url)
                        updateViewportAndHint(url, defaultHint)
                    }
                    canGoBack = view?.canGoBack() == true
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    loading = false
                    if (!url.isNullOrBlank()) {
                        currentUrl = url
                        updateViewportAndHint(url, defaultHint)
                        if (isSchoolAuthHost(url)) {
                            webHost?.centerHorizontally()
                            // 若认证页默认停留在扫码标签，自动切到「账号密码登录」标签（无则静默忽略）
                            view?.evaluateJavascript(AUTO_PASSWORD_TAB_JS, null)
                        } else {
                            webHost?.scrollTo(0, 0)
                        }
                    }
                    canGoBack = view?.canGoBack() == true
                    CookieManager.getInstance().flush()
                }

                override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                    super.onReceivedError(view, request, error)
                    // 仅关心主框架错误，避免子资源（广告/统计）失败干扰提示
                    if (request?.isForMainFrame == true) {
                        val code = error?.errorCode ?: -1
                        val desc = error?.description?.toString().orEmpty()
                        statusHint = "页面加载失败（错误码 $code）：$desc"
                    }
                }

                override fun onReceivedHttpError(view: WebView?, request: WebResourceRequest?, errorResponse: WebResourceResponse?) {
                    super.onReceivedHttpError(view, request, errorResponse)
                    if (request?.isForMainFrame == true) {
                        statusHint = "服务器返回错误：HTTP ${errorResponse?.statusCode}"
                    }
                }

                override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
                    // 证书校验失败：绝不调用 handler.proceed()，防止中间人窃取教务登录会话
                    handler?.cancel()
                    statusHint = "证书校验失败，已阻止加载：${error?.primaryError}"
                }
            }
        }

    private fun applyUaForUrl(view: WebView?, url: String) {
        if (view == null || mobileUa.isBlank() || desktopUa.isBlank()) return
        val wantDesktop = isSchoolAuthHost(url)
        if (wantDesktop != usingDesktopUa) {
            usingDesktopUa = wantDesktop
            view.settings.userAgentString = if (wantDesktop) desktopUa else mobileUa
        }
    }

    private fun updateViewportAndHint(url: String, defaultHint: String) {
        webHost?.desktopViewportEnabled = needsDesktopViewport(url)
        statusHint = if (isSchoolAuthHost(url)) {
            "学校统一身份认证：请用学号与密码登录"
        } else {
            defaultHint
        }
    }

    private fun openInExternalBrowser(url: String) {
        if (!isSafeHttpUrl(url)) return
        runCatching {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.onFailure {
            Toast.makeText(this, "未找到可用的系统浏览器", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onPause() {
        CookieManager.getInstance().flush()
        super.onPause()
    }

    override fun onDestroy() {
        CookieManager.getInstance().flush()
        webView?.apply {
            stopLoading()
            destroy()
        }
        webView = null
        webHost = null
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_URL = "extra_url"
        private const val EXTRA_HINT = "extra_hint"

        /**
         * 统一身份认证若默认落在扫码页签，尝试自动点击常见的「账号登录 / 密码登录」页签，
         * 让用户无需再找切换入口，直接输入学号与密码。
         */
        private const val AUTO_PASSWORD_TAB_JS = """
            (function() {
              try {
                var pwd = document.querySelector('input[type="password"]');
                if (pwd && pwd.offsetParent !== null) return;
                var candidates = document.querySelectorAll('a, li, span, div, button');
                for (var i = 0; i < candidates.length; i++) {
                  var el = candidates[i];
                  var txt = (el.innerText || el.textContent || '').trim();
                  if (txt.length > 0 && txt.length <= 10 &&
                      (txt === '账号登录' || txt === '密码登录' || txt === '账号密码登录' || txt === '用户名登录' || txt === '学工号登录')) {
                    el.click();
                    break;
                  }
                }
              } catch (e) {}
            })();
        """

        internal fun isSafeHttpUrl(url: String): Boolean {
            val lower = url.trim().lowercase(Locale.ROOT)
            return lower.startsWith("https://") || lower.startsWith("http://")
        }

        /** 学校统一身份认证（金智 CAS）域名判定：gxdlxy.com / gxdlxy.edu.cn 下的 cas/auth/ids/sso 主机。 */
        internal fun isSchoolAuthHost(url: String): Boolean {
            val host = hostOf(url)
            // 精确匹配校园主域及其子域，避免 evilgxdlxy.com 这类后缀拼接误伤
            val isCampus = host == "gxdlxy.com" || host.endsWith(".gxdlxy.com") ||
                host == "gxdlxy.edu.cn" || host.endsWith(".gxdlxy.edu.cn")
            if (!isCampus) return false
            return listOf("cas", "auth", "ids", "sso").any { host.contains(it) }
        }

        /** 纯字符串提取 host（不依赖 android.net.Uri，单元测试可跑）。 */
        internal fun hostOf(url: String): String {
            val lower = url.trim().lowercase(Locale.ROOT)
            val afterScheme = lower.substringAfter("://", "")
            return afterScheme.substringBefore('/').substringBefore(':').substringBefore('?')
        }

        internal fun needsDesktopViewport(url: String): Boolean = isSchoolAuthHost(url)

        fun open(context: Context, title: String, url: String, hint: String = "") {
            val intent = Intent(context, CampusWebActivity::class.java)
                .putExtra(EXTRA_TITLE, title)
                .putExtra(EXTRA_URL, url)
                .putExtra(EXTRA_HINT, hint)
            context.startActivity(intent)
        }
    }
}
