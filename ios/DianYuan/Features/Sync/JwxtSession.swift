import Foundation
import WebKit

/// 教务页面性质判定：用于把「登录失效 / 接口报错 / 页面改版」区分开，给出可操作的中文提示。
enum JwxtPageKind {
    case normal
    case login
    case apiError
}

/// 一次主框架加载的事件通道：完成 / 网络错误 / HTTP 错误。
/// 与 Android 端 `ScheduleSyncEngine` 的 `Channel<String>` 对应，
/// 事件格式也保持一致（`error:<code>`、`httperr:<status>`、成功则是最终 URL）。
final class JwxtEventChannel: @unchecked Sendable {

    private let lock = NSLock()
    private var buffer: [String] = []
    private var waiters: [(id: UUID, continuation: CheckedContinuation<String?, Never>)] = []

    func send(_ event: String) {
        lock.lock()
        if waiters.isEmpty {
            buffer.append(event)
            lock.unlock()
            return
        }
        let waiter = waiters.removeFirst()
        lock.unlock()
        waiter.continuation.resume(returning: event)
    }

    func clear() {
        lock.lock()
        buffer.removeAll()
        lock.unlock()
    }

    /// 等待下一个事件；超时返回 nil（区分「页面没有动静」与「页面加载完成」）
    func receive(timeout: TimeInterval) async -> String? {
        // 锁操作全部收进同步辅助方法：async 上下文里直接用 NSLock 会触发并发告警
        if let event = dequeue() { return event }
        let id = UUID()

        return await withCheckedContinuation { (continuation: CheckedContinuation<String?, Never>) in
            register(id, continuation)
            Task {
                try? await Task.sleep(nanoseconds: UInt64(max(timeout, 0.05) * 1_000_000_000))
                self.expire(id)
            }
        }
    }

    private func dequeue() -> String? {
        lock.lock()
        defer { lock.unlock() }
        return buffer.isEmpty ? nil : buffer.removeFirst()
    }

    private func register(_ id: UUID, _ continuation: CheckedContinuation<String?, Never>) {
        lock.lock()
        waiters.append((id, continuation))
        lock.unlock()
    }

    private func expire(_ id: UUID) {
        lock.lock()
        guard let index = waiters.firstIndex(where: { $0.id == id }) else {
            lock.unlock()
            return
        }
        let waiter = waiters.remove(at: index)
        lock.unlock()
        waiter.continuation.resume(returning: nil)
    }
}

/// WKWebView 的导航事件转发器。
/// 单独抽成 NSObject 子类，避免把主线程代理回调混进 `@MainActor` 的会话对象里。
final class JwxtNavigator: NSObject, WKNavigationDelegate {

    let channel = JwxtEventChannel()

    /// 主框架加载完成回调（用于登录页自动切「账号登录」页签）
    var onMainFrameFinish: ((String) -> Void)?

    func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
        let url = webView.url?.absoluteString ?? ""
        channel.send(url)
        onMainFrameFinish?(url)
    }

    func webView(_ webView: WKWebView, didFail navigation: WKNavigation!, withError error: Error) {
        channel.send("error:\((error as NSError).code)")
    }

    func webView(_ webView: WKWebView, didFailProvisionalNavigation navigation: WKNavigation!, withError error: Error) {
        channel.send("error:\((error as NSError).code)")
    }

    func webView(
        _ webView: WKWebView,
        decidePolicyFor navigationResponse: WKNavigationResponse,
        decisionHandler: @escaping (WKNavigationResponsePolicy) -> Void
    ) {
        // 只关心主框架状态码，避免子资源（统计/广告）失败干扰判定
        if navigationResponse.isForMainFrame,
           let http = navigationResponse.response as? HTTPURLResponse,
           http.statusCode >= 400 {
            channel.send("httperr:\(http.statusCode)")
            decisionHandler(.cancel)
            return
        }
        decisionHandler(.allow)
    }
}

/// 教务会话：一个常驻 WKWebView + 持久 Cookie，负责加载与注入 JS。
///
/// 与 Android 端一致的三条硬规则：
/// 1. 用桌面 UA 打开登录页（手机 UA 会被强制跳扫码/移动绑定）；
/// 2. 证书异常一律拒绝，绝不 `continue`，防止会话被中间人窃取；
/// 3. 不读本地缓存，页面改版时不会把旧页面当成本次结果。
@MainActor
final class JwxtSession {

    static let shared = JwxtSession()

    static let homeURL = "https://jw.gxdlxy.com/"
    static let timetableURL = "https://jw.gxdlxy.com/jsxsd/xskb/xskb_list.do"
    static let gradeURL = "https://jw.gxdlxy.com/jsxsd/kscj/cjcx_list"

    /// 桌面 Chrome UA
    static let desktopUserAgent =
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36"

    /// 登录页桌面视口宽度：教务认证页按 900 宽排版才完整显示账号密码表单
    static let desktopViewportWidth: CGFloat = 900

    static let pageTimeout: TimeInterval = 45
    static let settleWindow: TimeInterval = 2.5

    let webView: WKWebView
    private let navigator = JwxtNavigator()

    private init() {
        let configuration = WKWebViewConfiguration()
        configuration.websiteDataStore = .default()          // Cookie 持久化，登录一次跨启动复用
        configuration.defaultWebpagePreferences.allowsContentJavaScript = true
        webView = WKWebView(
            frame: CGRect(x: 0, y: 0, width: Self.desktopViewportWidth, height: 1000),
            configuration: configuration
        )
        webView.customUserAgent = Self.desktopUserAgent
        webView.navigationDelegate = navigator
        navigator.onMainFrameFinish = { [weak self] url in
            Task { @MainActor in
                guard let self, Self.isSchoolAuthHost(url) else { return }
                // 认证页若停在扫码页签，自动切到「账号登录」
                _ = await self.evalJS(Self.autoPasswordTabJS)
            }
        }
    }

    // MARK: - 状态

    var currentURL: String { webView.url?.absoluteString ?? "" }

    /// 已登录判定：落在教务业务页（/jsxsd/）且不在认证页
    var isLoggedIn: Bool {
        let url = currentURL
        return url.contains("jw.gxdlxy.com/jsxsd") && !Self.isLoginPage(url)
    }

    func pageKind() async -> JwxtPageKind {
        let text = Self.unwrap(await evalJS("(document.body && document.body.innerText || '').slice(0, 800)"))
        if text.contains("统一身份认证") || text.contains("登录已过期") || text.contains("请重新登录")
            || text.contains("用户登录") {
            return .login
        }
        if text.contains("接口调用错误") || text.contains("无法访问服务器") {
            return .apiError
        }
        return .normal
    }

    // MARK: - 加载

    /// 加载页面并等待其安静下来：处理 302 跳转、meta 刷新、二次 didFinish。
    /// 返回最终 URL；失败时返回 `error:<code>` / `httperr:<status>` 标记。
    func loadAndSettle(_ urlString: String, headers: [String: String] = [:]) async -> String {
        navigator.channel.clear()
        guard let url = URL(string: urlString) else { return "error:badurl" }
        var request = URLRequest(url: url, cachePolicy: .reloadIgnoringLocalCacheData, timeoutInterval: Self.pageTimeout)
        for (key, value) in headers {
            request.setValue(value, forHTTPHeaderField: key)
        }
        webView.load(request)

        var last = ""
        let deadline = Date().addingTimeInterval(Self.pageTimeout)
        while true {
            let left = deadline.timeIntervalSinceNow
            if left <= 0 { return last.isEmpty ? "error:timeout" : last }
            guard let event = await navigator.channel.receive(timeout: left) else {
                return last.isEmpty ? "error:timeout" : last
            }
            if Self.isFailureMarker(event) { return event }
            last = event
            // 静默窗口内还有新事件 → 说明还在跳转，继续观察
            guard let next = await navigator.channel.receive(timeout: Self.settleWindow) else { return event }
            if Self.isFailureMarker(next) { return next }
            last = next
        }
    }

    /// 注入 JS 并取回字符串结果；超时（默认 10s，与 Android 一致）或异常一律返回空串
    func evalJS(_ script: String, timeout: TimeInterval = 10) async -> String {
        guard !script.isEmpty else { return "" }
        return await withCheckedContinuation { (continuation: CheckedContinuation<String, Never>) in
            let once = JwxtResumeOnce(continuation)
            webView.evaluateJavaScript(script) { value, _ in
                once.resume(Self.stringValue(value))
            }
            Task {
                try? await Task.sleep(nanoseconds: UInt64(max(timeout, 0.05) * 1_000_000_000))
                once.resume("")
            }
        }
    }

    // MARK: - 登录

    /// 打开首页并等待用户完成统一身份认证；成功返回 true。
    /// 会话有效时立即返回，不再打扰用户。
    func waitForLogin(timeout: TimeInterval = 300) async -> Bool {
        _ = await loadAndSettle(Self.homeURL, headers: Self.defaultHeaders)
        if isLoggedIn { return true }
        let deadline = Date().addingTimeInterval(timeout)
        while Date() < deadline {
            try? await Task.sleep(nanoseconds: 1_000_000_000)
            if Task.isCancelled { return false }
            if isLoggedIn { return true }
        }
        return false
    }

    /// 清除全部站点数据（Cookie / 缓存 / localStorage），用于「退出登录」
    func clearSession() async {
        let store = webView.configuration.websiteDataStore
        await withCheckedContinuation { (continuation: CheckedContinuation<Void, Never>) in
            store.removeData(ofTypes: WKWebsiteDataStore.allWebsiteDataTypes(), modifiedSince: .distantPast) {
                continuation.resume()
            }
        }
        webView.load(URLRequest(url: URL(string: "about:blank")!))
    }

    // MARK: - 常量与工具

    static let defaultHeaders = ["Accept-Language": "zh-CN,zh;q=0.9"]

    private static let autoPasswordTabJS = """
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

    static func isFailureMarker(_ event: String) -> Bool {
        event.hasPrefix("error:") || event.hasPrefix("httperr:")
    }

    static func isLoginPage(_ url: String) -> Bool {
        url.contains("authserver/login") || url.lowercased().contains("ids.gxdlxy.com")
    }

    /// 学校统一身份认证域名判定：gxdlxy.com / gxdlxy.edu.cn 下的 cas/auth/ids/sso 主机
    static func isSchoolAuthHost(_ url: String) -> Bool {
        let lower = url.trimmingCharacters(in: .whitespaces).lowercased()
        let afterScheme = lower.components(separatedBy: "://").last ?? lower
        let host = afterScheme.split(separator: "/").first.map(String.init)?.split(separator: ":").first.map(String.init) ?? ""
        let isCampus = host == "gxdlxy.com" || host.hasSuffix(".gxdlxy.com")
            || host == "gxdlxy.edu.cn" || host.hasSuffix(".gxdlxy.edu.cn")
        guard isCampus else { return false }
        return ["cas", "auth", "ids", "sso"].contains { host.contains($0) }
    }

    static func isCampusURL(_ url: String) -> Bool {
        url.lowercased().contains("gxdlxy.com")
    }

    /// 网络类错误是否值得重试一次
    static func isTransientFailure(_ marker: String) -> Bool {
        marker == "error:timeout" || marker == "error:-1001" || marker == "error:-1003"
            || marker == "error:-1004" || marker == "error:-1005" || marker == "error:-1009"
            || marker.hasPrefix("httperr:5")
    }

    /// 把事件标记翻成用户能看懂的中文
    static func describeFailure(_ marker: String, stage: String) -> String {
        if marker == "error:ssl" || marker == "error:-1200" || marker == "error:-1201" || marker == "error:-1202" {
            return "\(stage)失败：教务系统证书异常，已停止同步"
        }
        if marker == "error:timeout" || marker == "error:-1001" {
            return "\(stage)超时，教务服务器响应过慢，请稍后重试"
        }
        if marker == "error:-1003" {
            return "\(stage)失败：无法解析教务服务器地址，请检查网络或 DNS"
        }
        if marker == "error:-1004" || marker == "error:-1005" {
            return "\(stage)失败：教务服务器拒绝连接"
        }
        if marker == "error:-1009" {
            return "\(stage)失败：当前没有可用网络，请连接 Wi-Fi 或移动数据"
        }
        if marker.hasPrefix("httperr:") {
            return "\(stage)失败：教务服务器暂时不可用（HTTP \(marker.replacingOccurrences(of: "httperr:", with: ""))）"
        }
        return "\(stage)失败（\(marker.replacingOccurrences(of: "error:", with: ""))）"
    }

    /// evaluateJavaScript 的返回值可能被再次编码成 JSON 字符串，这里统一拆开
    static func unwrap(_ raw: String) -> String {
        let text = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        if text.isEmpty || text == "null" || text == "undefined" { return "" }
        if text.hasPrefix("\"") {
            return (try? JSONDecoder().decode(String.self, from: Data(text.utf8))) ?? text
        }
        return text
    }

    private static func stringValue(_ value: Any?) -> String {
        if let s = value as? String { return s }
        if let n = value as? NSNumber { return n.stringValue }
        return ""
    }
}

/// 保证续体只被恢复一次（JS 回调与超时任务二选一）
private final class JwxtResumeOnce: @unchecked Sendable {
    private let lock = NSLock()
    private var continuation: CheckedContinuation<String, Never>?

    init(_ continuation: CheckedContinuation<String, Never>) {
        self.continuation = continuation
    }

    func resume(_ value: String) {
        lock.lock()
        let pending = continuation
        continuation = nil
        lock.unlock()
        pending?.resume(returning: value)
    }
}

/// 注入脚本读取：与 Android 端 assets 中的脚本逐字节一致
enum JwxtScript {
    static let timetable = load("timetable_extract")
    static let grade = load("grade_extract")

    private static func load(_ name: String) -> String {
        guard let url = Bundle.main.url(forResource: name, withExtension: "js"),
              let text = try? String(contentsOf: url, encoding: .utf8) else { return "" }
        return text
    }
}
