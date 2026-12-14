import Foundation

/// 教务抓取失败的原因，全部翻成可以直接展示给学生看的中文。
enum JwxtSyncError: LocalizedError {
    case notLoggedIn
    case apiError
    case notRecognized
    case gradeTableUnrecognized(rows: Int, dropped: Int)
    case network(String)
    case parse(String)
    case scriptMissing

    var errorDescription: String? {
        switch self {
        case .notLoggedIn:
            return "登录已失效，请重新用学号密码登录教务系统"
        case .apiError:
            return "教务系统返回「接口调用错误」，请重新登录后再试"
        case .notRecognized:
            return "未识别到课表，可能登录已失效或教务页面结构变化"
        case .gradeTableUnrecognized(let rows, let dropped):
            return "识别到成绩表 \(rows) 行，但有 \(dropped) 行成绩列格式不受支持"
        case .network(let message):
            return message
        case .parse(let message):
            return "数据解析失败：\(message)"
        case .scriptMissing:
            return "内置抓取脚本缺失，请重新安装 App"
        }
    }
}

/// 教务抓取服务：课表与成绩。
///
/// 流程与 Android 的 `ScheduleSyncEngine` / `GradeVerifyActivity` 一致：
/// 先确认会话有效 → 注入抓取脚本 → 未拿到数据就按候选地址兜底重试。
@MainActor
struct JwxtSyncService {

    private static let lastTimetableURLKey = "dianyuan.jwxt.lastTimetableURL"
    private static let retryDelay: UInt64 = 1_200_000_000   // 1.2s，与 Android 一致

    private let session: JwxtSession

    init() {
        // 会话是 @MainActor 隔离的，不能写成默认参数（默认参数在非隔离上下文求值）
        self.session = JwxtSession.shared
    }

    init(session: JwxtSession) {
        self.session = session
    }

    // MARK: - 课表

    func fetchTimetable(term: TermSpec, progress: (String) -> Void) async throws -> DongdianSemester {
        guard !JwxtScript.timetable.isEmpty else { throw JwxtSyncError.scriptMissing }

        let headers = JwxtSession.defaultHeaders
        progress("正在打开教务系统…")
        var home = await session.loadAndSettle(JwxtSession.homeURL, headers: headers)
        if JwxtSession.isTransientFailure(home) {
            try? await Task.sleep(nanoseconds: 1_500_000_000)
            home = await session.loadAndSettle(JwxtSession.homeURL, headers: headers)
        }
        if JwxtSession.isFailureMarker(home) {
            throw JwxtSyncError.network(JwxtSession.describeFailure(home, stage: "打开教务首页"))
        }
        if JwxtSession.isLoginPage(session.currentURL) || JwxtSession.isLoginPage(home) {
            throw JwxtSyncError.notLoggedIn
        }

        progress("正在扫描课表…")
        var payload = await extractTimetable(attempts: 2)
        if DongdianSemesterParser.status(payload) != "ready" {
            let kind = await session.pageKind()
            if kind == .login { throw JwxtSyncError.notLoggedIn }
        }

        if DongdianSemesterParser.status(payload) != "ready" {
            var candidates: [String] = []
            if let remembered = lastTimetableURL() { candidates.append(remembered) }
            candidates.append(fallbackTimetableURL(term: term))
            candidates.append(JwxtSession.timetableURL)
            var tried = Set<String>()
            let targets = candidates.filter { tried.insert($0).inserted }

            let refererHeaders = headers.merging(["Referer": JwxtSession.homeURL]) { _, new in new }
            for (index, target) in targets.enumerated() {
                progress("正在打开课表页…")
                var landing = await session.loadAndSettle(target, headers: refererHeaders)
                if JwxtSession.isTransientFailure(landing) {
                    try? await Task.sleep(nanoseconds: 1_500_000_000)
                    landing = await session.loadAndSettle(target, headers: refererHeaders)
                }
                if JwxtSession.isLoginPage(session.currentURL) || JwxtSession.isLoginPage(landing) {
                    throw JwxtSyncError.notLoggedIn
                }
                if JwxtSession.isFailureMarker(landing) {
                    if index == targets.count - 1 {
                        throw JwxtSyncError.network(JwxtSession.describeFailure(landing, stage: "打开课表页"))
                    }
                    continue
                }
                // 课表常由 JS 异步渲染：首页多等一会儿，其它地址稍短
                payload = await extractTimetable(attempts: index == 0 ? 6 : 4)
                if DongdianSemesterParser.status(payload) == "ready" { break }
                let kind = await session.pageKind()
                if kind == .login { throw JwxtSyncError.notLoggedIn }
            }
        }

        guard DongdianSemesterParser.status(payload) == "ready" else {
            let kind = await session.pageKind()
            switch kind {
            case .login:     throw JwxtSyncError.notLoggedIn
            case .apiError:  throw JwxtSyncError.apiError
            case .normal:    throw JwxtSyncError.notRecognized
            }
        }

        do {
            let semester = try DongdianSemesterParser.parse(payload)
            rememberTimetableURL(session.currentURL)
            return semester
        } catch {
            throw JwxtSyncError.parse(error.localizedDescription)
        }
    }

    // MARK: - 成绩

    func fetchGrades(progress: (String) -> Void) async throws -> TranscriptData {
        guard !JwxtScript.grade.isEmpty else { throw JwxtSyncError.scriptMissing }

        let headers = JwxtSession.defaultHeaders.merging(["Referer": JwxtSession.homeURL]) { _, new in new }
        progress("正在打开成绩页…")
        var landing = await session.loadAndSettle(JwxtSession.gradeURL, headers: headers)
        if JwxtSession.isTransientFailure(landing) {
            try? await Task.sleep(nanoseconds: 1_500_000_000)
            landing = await session.loadAndSettle(JwxtSession.gradeURL, headers: headers)
        }
        if JwxtSession.isLoginPage(session.currentURL) || JwxtSession.isLoginPage(landing) {
            throw JwxtSyncError.notLoggedIn
        }
        if JwxtSession.isFailureMarker(landing) {
            throw JwxtSyncError.network(JwxtSession.describeFailure(landing, stage: "打开成绩页"))
        }

        progress("正在解析成绩…")
        var raw = ""
        for attempt in 0..<4 {
            raw = await session.evalJS(JwxtScript.grade)
            if DongdianGradesParser.status(raw) == "ready" { break }
            if attempt < 3 { try? await Task.sleep(nanoseconds: Self.retryDelay) }
        }

        switch DongdianGradesParser.status(raw) {
        case "ready":
            break
        case "empty":
            let stats = DongdianGradesParser.stats(raw)
            throw JwxtSyncError.gradeTableUnrecognized(rows: stats.rows, dropped: max(stats.dropped, stats.rows - stats.parsed))
        case "login":
            let kind = await session.pageKind()
            if kind == .login { throw JwxtSyncError.notLoggedIn }
            throw JwxtSyncError.notRecognized
        default:
            throw JwxtSyncError.parse("成绩页注入脚本返回异常状态")
        }

        guard let data = DongdianGradesParser.parse(raw, fallbackTerm: TermCalculator.autoTerm()) else {
            throw JwxtSyncError.parse("成绩条目为空")
        }
        return data
    }

    // MARK: - 内部

    /// 连续注入扫描，直到识别到课表或次数用尽（只跑本地 JS，不额外请求服务器）
    private func extractTimetable(attempts: Int) async -> String {
        var payload = ""
        for attempt in 0..<attempts {
            payload = await session.evalJS(JwxtScript.timetable)
            if DongdianSemesterParser.status(payload) == "ready" { return payload }
            if attempt < attempts - 1 { try? await Task.sleep(nanoseconds: Self.retryDelay) }
        }
        return payload
    }

    /// 强智标准课表地址 + 学期参数：xnxq01id=2025-2026-1
    private func fallbackTimetableURL(term: TermSpec) -> String {
        "\(JwxtSession.timetableURL)?xnxq01id=\(term.xnm)-\(term.xnm + 1)-\(term.term)"
    }

    /// 记录手动成功的课表页地址，下次同步优先复用，避免猜错菜单路径
    private func rememberTimetableURL(_ url: String) {
        guard url.hasPrefix("http"), JwxtSession.isCampusURL(url), url.contains("xskb") else { return }
        AppStorage.set(url, forKey: Self.lastTimetableURLKey)
    }

    private func lastTimetableURL() -> String? {
        let value = AppStorage.string(forKey: Self.lastTimetableURLKey)
        guard value.hasPrefix("http"), JwxtSession.isCampusURL(value) else { return nil }
        return value
    }
}
