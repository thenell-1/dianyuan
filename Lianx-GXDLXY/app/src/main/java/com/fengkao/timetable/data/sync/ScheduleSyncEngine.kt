package com.fengkao.timetable.data.sync

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.http.SslError
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.fengkao.timetable.TimetableApp
import com.fengkao.timetable.data.TermCalculator
import com.fengkao.timetable.data.TermSpec
import com.fengkao.timetable.data.dongdian.DongdianSemester
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONTokener
import kotlin.coroutines.resume

internal sealed interface SyncOutcome {
    data class Success(val term: TermSpec, val courseCount: Int) : SyncOutcome
    data object NotLoggedIn : SyncOutcome
    data class Failed(val reason: String, val retryable: Boolean = true) : SyncOutcome
}

/**
 * 无界面 WebView 同步引擎。
 *
 * 只复用用户在教务导入页留下的 Cookie，不接触账号密码；抓取逻辑与手动导入完全一致，
 * 因此页面改版时两处会同时暴露问题，便于维护。
 */
internal object ScheduleSyncEngine {

    private const val HOME_URL = "https://jw.gxdlxy.com/"
    private const val TIMETABLE_URL = "https://jw.gxdlxy.com/jsxsd/xskb/xskb_list.do"
    private const val META_PREFS = "schedule_sync_meta"
    private const val KEY_LAST_TIMETABLE_URL = "last_timetable_url"
    private const val PAGE_TIMEOUT_MS = 45_000L
    private const val SETTLE_MS = 2_500L
    private const val JS_TIMEOUT_MS = 10_000L

    /** 剪裁掉联网权限的安装包（如 demo 变体）无法访问教务，需要给出可诊断的原因。 */
    private const val NETWORK_PERMISSION_MISSING =
        "当前安装包未开启联网权限（演示版不联网），无法访问教务系统"

    /** 记录手动导入成功时的真实课表页地址，自动同步优先复用，避免猜错菜单路径。 */
    fun rememberTimetableUrl(context: Context, url: String?) {
        val value = url.orEmpty().trim()
        if (!value.startsWith("http") || !value.contains("gxdlxy.com", ignoreCase = true)) return
        context.getSharedPreferences(META_PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_LAST_TIMETABLE_URL, value).apply()
    }

    private fun lastTimetableUrl(context: Context): String? =
        context.getSharedPreferences(META_PREFS, Context.MODE_PRIVATE)
            .getString(KEY_LAST_TIMETABLE_URL, null)
            ?.takeIf { it.startsWith("http") && it.contains("gxdlxy.com", ignoreCase = true) }

    /** 防止前台手动同步与后台任务同时抓取，避免对教务造成突发请求 */
    private val gate = Mutex()

    suspend fun sync(context: Context): SyncOutcome {
        val app = context.applicationContext as? TimetableApp
            ?: return SyncOutcome.Failed("应用上下文不可用", retryable = false)
        // 没有 INTERNET 权限时，WebView 的首个请求会被网络栈拒绝，回调只给到
        // onReceivedError(ERROR_UNKNOWN = -1)，此时报「打开教务首页失败（-1）」
        // 会让人误判成教务站点或页面解析出了问题，因此先行拦截并说明真实原因。
        if (app.checkSelfPermission(Manifest.permission.INTERNET) != PackageManager.PERMISSION_GRANTED) {
            return SyncOutcome.Failed(NETWORK_PERMISSION_MISSING, retryable = false)
        }
        val network = app.getSystemService(ConnectivityManager::class.java)?.activeNetwork
        if (network == null) {
            return SyncOutcome.Failed("当前没有可用网络，请连接 Wi-Fi 或移动数据后重试", retryable = true)
        }
        if (!gate.tryLock()) return SyncOutcome.Failed("已有同步任务正在进行", retryable = false)
        return try {
            withContext(Dispatchers.Main) { runSync(app) }
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            SyncOutcome.Failed(e.message ?: e.javaClass.simpleName)
        } finally {
            gate.unlock()
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun runSync(app: TimetableApp): SyncOutcome {
        val container = app.container
        val settings = container.settings.first()
        val calendarTerm = TermCalculator.autoTerm()
        val web = WebView(app)
        return try {
            // 后台无窗口 WebView 在部分机型上会暂停渲染/JS：先给一个尺寸并强制布局，提升稳定性。
            web.setLayerType(View.LAYER_TYPE_SOFTWARE, null)
            web.layoutParams = ViewGroup.LayoutParams(1080, 1920)
            web.measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
            )
            web.layout(0, 0, 1080, 1920)
            web.settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                useWideViewPort = true
                loadWithOverviewMode = true
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                allowFileAccess = false
                allowContentAccess = false
                // 教务页面经常改版：不读本地缓存，避免把旧页面当成本次结果
                cacheMode = WebSettings.LOAD_NO_CACHE
                // 去掉 WebView 的 "wv" 标记，避免部分校园 WAF 把请求判定为异常客户端
                userAgentString = userAgentString.replace("; wv", "").replace("Version/4.0 ", "")
            }
            CookieManager.getInstance().apply {
                setAcceptCookie(true)
                setAcceptThirdPartyCookies(web, true)
            }
            // 有会话就复用；会话丢失时交给首页 302 跳转到登录页，避免误判持久化 Cookie。
            // 无界面 WebView 不会自动恢复计时器，手动恢复，保证页面 JS 能跑完。
            web.resumeTimers()

            val events = Channel<String>(Channel.CONFLATED)
            web.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    events.trySend(url.orEmpty())
                }

                override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                    if (request?.isForMainFrame == true) events.trySend("error:${error?.errorCode ?: -1}")
                }

                override fun onReceivedHttpError(view: WebView?, request: WebResourceRequest?, response: WebResourceResponse?) {
                    if (request?.isForMainFrame == true) events.trySend("httperr:${response?.statusCode ?: -1}")
                }

                override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
                    // 与手动导入保持一致：证书异常绝不静默放行
                    handler?.cancel()
                    events.trySend("error:ssl")
                }
            }

            val pageHeaders = mapOf("Accept-Language" to "zh-CN,zh;q=0.9")
            var home = web.loadAndSettle(events, HOME_URL, pageHeaders)
            if (isTransientFailure(home)) {
                delay(1_500)
                home = web.loadAndSettle(events, HOME_URL, pageHeaders)
            }
            CookieManager.getInstance().flush()
            if (home.startsWith("error:") || home.startsWith("httperr:")) {
                return SyncOutcome.Failed(describeFailure(home, "打开教务首页"), retryable = isTransientFailure(home))
            }
            if (isLoginPage(web.url.orEmpty()) || isLoginPage(home)) return SyncOutcome.NotLoggedIn

            var payload = extractReady(app, web, attempts = 2)
            if (DongdianSemester.status(payload) != "ready" && pageKind(web) == PageKind.Login) {
                return SyncOutcome.NotLoggedIn
            }
            if (DongdianSemester.status(payload) != "ready") {
                // 依次尝试：手动导入记录的真实课表页 → 当前菜单发现的入口 → 强智标准路径。
                // 每个地址之间独立兜底，避免某个学期参数失效后整个同步失败。
                val candidates = buildList {
                    lastTimetableUrl(app)?.let(::add)
                    discoverTimetable(web)?.let(::add)
                    add(fallbackTimetableUrl(calendarTerm))
                    add(TIMETABLE_URL)
                }.distinct()

                for ((index, target) in candidates.withIndex()) {
                    var landing = web.loadAndSettle(events, target, pageHeaders + ("Referer" to HOME_URL))
                    if (isTransientFailure(landing)) {
                        delay(1_500)
                        landing = web.loadAndSettle(events, target, pageHeaders + ("Referer" to HOME_URL))
                    }
                    if (isLoginPage(web.url.orEmpty()) || isLoginPage(landing)) return SyncOutcome.NotLoggedIn
                    if (landing.startsWith("error:") || landing.startsWith("httperr:")) {
                        if (index == candidates.lastIndex) {
                            return SyncOutcome.Failed(
                                describeFailure(landing, "打开课表页"),
                                retryable = isTransientFailure(landing),
                            )
                        }
                        continue
                    }
                    // 课表可能由 JS 异步渲染：首页/菜单页多等一会儿，再连续扫描 DOM。
                    payload = extractReady(app, web, attempts = if (index == 0) 6 else 4)
                    if (DongdianSemester.status(payload) == "ready") break
                    if (pageKind(web) == PageKind.Login) return SyncOutcome.NotLoggedIn
                }
            }
            if (DongdianSemester.status(payload) != "ready") {
                return when (pageKind(web)) {
                    PageKind.Login -> SyncOutcome.NotLoggedIn
                    PageKind.ApiError -> SyncOutcome.Failed(
                        "教务系统返回「接口调用错误」，请重新登录教务系统后再试",
                        retryable = false,
                    )
                    PageKind.Normal -> SyncOutcome.Failed(
                        "未识别到课表，可能登录已失效或页面结构变化",
                        retryable = false,
                    )
                }
            }

            val semester = runCatching { DongdianSemester.parse(payload) }
                .getOrElse { return SyncOutcome.Failed("课表解析失败：${it.message ?: "格式异常"}") }
            val monday = container.dongdian.suggestedMonday(semester.term, settings)
            container.dongdian.save(semester, monday)
            container.settings.setScheduleSyncedAt(System.currentTimeMillis())
            SyncOutcome.Success(semester.term, semester.courses.size)
        } finally {
            runCatching { web.stopLoading() }
            runCatching { web.loadUrl("about:blank") }
            runCatching { web.destroy() }
        }
    }

    /**
     * 加载页面并等待其真正“安静”下来：处理 302 跳转、Meta 刷新、二次 onPageFinished。
     * 返回最终 URL；加载失败时返回 `error:*` / `http:*` 标记。
     */
    private suspend fun WebView.loadAndSettle(
        events: Channel<String>,
        url: String,
        headers: Map<String, String> = emptyMap(),
    ): String {
        while (events.tryReceive().isSuccess) { /* 清空上一次的残留事件 */ }
        if (headers.isEmpty()) loadUrl(url) else loadUrl(url, headers)
        var last = ""
        val deadline = SystemClock.elapsedRealtime() + PAGE_TIMEOUT_MS
        while (true) {
            val left = deadline - SystemClock.elapsedRealtime()
            if (left <= 0) return last.ifBlank { "error:timeout" }
            val event = withTimeoutOrNull(left) { events.receive() }
                ?: return last.ifBlank { "error:timeout" }
            if (event.startsWith("error:") || event.startsWith("httperr:")) return event
            last = event
            val next = withTimeoutOrNull(SETTLE_MS) { events.receive() }
            if (next == null) return event
            if (next.startsWith("error:") || next.startsWith("httperr:")) return next
            last = next
        }
    }

    private enum class PageKind { Normal, Login, ApiError }

    /** 只在页面未识别到课表时调用，用于区分「登录过期」「接口错误」和普通改版。 */
    private suspend fun pageKind(web: WebView): PageKind {
        val text = unwrap(web.evalJs("(document.body && document.body.innerText || '').slice(0, 800)"))
        return when {
            text.contains("统一身份认证") || text.contains("登录已过期") || text.contains("请重新登录") ||
                text.contains("用户登录") -> PageKind.Login
            text.contains("接口调用错误") || text.contains("无法访问服务器") -> PageKind.ApiError
            else -> PageKind.Normal
        }
    }

    private fun isTransientFailure(marker: String): Boolean =
        marker == "error:timeout" || marker == "error:-2" || marker == "error:-6" ||
            marker == "error:-7" || marker == "error:-8" || marker.startsWith("httperr:5")

    private fun describeFailure(marker: String, stage: String): String = when {
        marker == "error:ssl" -> "${stage}失败：教务系统证书异常，已停止同步"
        marker == "error:timeout" || marker == "error:-7" || marker == "error:-8" ->
            "${stage}超时，教务服务器响应过慢，请稍后重试"
        marker == "error:-2" -> "${stage}失败：无法解析教务服务器地址，请检查网络或 DNS"
        marker == "error:-6" -> "${stage}失败：教务服务器拒绝连接"
        marker.startsWith("httperr:") ->
            "${stage}失败：教务服务器暂时不可用（HTTP ${marker.removePrefix("httperr:")}）"
        else -> "${stage}失败（${marker.removePrefix("error:")}）"
    }

    /** 重复扫描直到识别到课表或次数用尽；只跑本地 JS，不额外请求服务器。 */
    private suspend fun extractReady(app: TimetableApp, web: WebView, attempts: Int): String {
        var payload = ""
        repeat(attempts) { index ->
            payload = extract(app, web)
            if (DongdianSemester.status(payload) == "ready") return payload
            if (index < attempts - 1) delay(1_200)
        }
        return payload
    }

    private suspend fun extract(app: TimetableApp, web: WebView): String {
        val script = app.assets.open("national_timetable_extract.js")
            .bufferedReader().use { it.readText() }
        return unwrap(web.evalJs(script))
    }

    private suspend fun discoverTimetable(web: WebView): String? {
        val raw = unwrap(web.evalJs(LINK_SCAN_JS))
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return null
        for (i in 0 until array.length()) {
            val link = array.optString(i)
            if (link.startsWith("http")) return link
        }
        return null
    }

    private suspend fun WebView.evalJs(script: String): String =
        withTimeoutOrNull(JS_TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                evaluateJavascript(script) { value ->
                    if (cont.isActive) cont.resume(value.orEmpty())
                }
            }
        } ?: ""

    private fun unwrap(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed == "null") return ""
        return runCatching {
            (JSONTokener(trimmed).nextValue() as? String) ?: trimmed
        }.getOrDefault(trimmed)
    }

    private fun isLoginPage(url: String): Boolean =
        url.contains("authserver/login", ignoreCase = true) ||
            url.contains("ids.gxdlxy.com", ignoreCase = true)

    private fun fallbackTimetableUrl(term: TermSpec): String =
        "$TIMETABLE_URL?xnxq01id=${term.xnm}-${term.xnm + 1}-${term.term}"

    private val LINK_SCAN_JS = """
        (function () {
          var out = [];
          var timetableRe = /(xskb|kb_list|kbcx|kb\.do|kbtable|kbxx)/i;
          function pushUrl(raw) {
            if (!raw) return;
            var url = raw;
            var m = raw.match(/['"]([^'"]*(?:xskb|kb_list|kbcx|kb\.do|kbtable|kbxx)[^'"]*)['"]/i);
            if (m) url = m[1];
            if (!timetableRe.test(url)) return;
            if (url.indexOf('http') !== 0) {
              try { url = new URL(url, window.location.href).href; } catch (e) { return; }
            }
            if (out.indexOf(url) < 0) out.push(url);
          }
          function scan(win) {
            try {
              var doc = win && win.document;
              if (!doc) return;
              var links = doc.querySelectorAll('a[href], [onclick], [data-url], [data-href]');
              for (var i = 0; i < links.length; i++) {
                var el = links[i];
                var text = (el.textContent || '').replace(/\s+/g, '');
                var href = el.getAttribute('href') || el.getAttribute('data-url') || el.getAttribute('data-href') || '';
                var onclick = el.getAttribute('onclick') || '';
                var hasMenuText = /课表|我的课表|课表查询|学期课表/.test(text);
                if (hasMenuText || timetableRe.test(href) || timetableRe.test(onclick)) {
                  pushUrl(href);
                  pushUrl(onclick);
                }
              }
              var frames = doc.querySelectorAll('iframe, frame');
              for (var j = 0; j < frames.length; j++) {
                try { if (frames[j].contentWindow) scan(frames[j].contentWindow); } catch (e) {}
              }
            } catch (e) {}
          }
          scan(window);
          return JSON.stringify(out);
        })();
    """.trimIndent()
}
