import Foundation

/// 一条成绩记录，字段与 Android 端 `GradeEntry` 对齐。
/// `courseworkScore`（平时分）与 `finalScore`（期末分）可能缺失。
struct GradeEntry: Codable, Equatable, Identifiable {
    var course: String
    var type: String
    var credits: Double
    var score: Double
    var gpa: Double
    var courseworkScore: Double? = nil
    var finalScore: Double? = nil

    var id: String { "\(course)|\(score)" }
}

/// 单个学期的成绩单
struct SemesterTranscript: Codable, Equatable, Identifiable {
    var xnm: Int
    var term: Int
    var courses: [GradeEntry]

    var id: String { "\(xnm)-\(term)" }
    var spec: TermSpec { TermSpec(xnm: xnm, term: term) }
}

/// 全部学期成绩
struct TranscriptData: Codable, Equatable {
    var fetchedAt: Int64
    var semesters: [SemesterTranscript]

    var totalCourses: Int { semesters.reduce(0) { $0 + $1.courses.count } }
}

/// 解析注入脚本 `grade_extract.js` 返回的 JSON，移植自 Android 的 `DongdianGrades`。
enum DongdianGradesParser {

    /// 抓取诊断：扫描到的候选行 / 成功解析 / 丢弃，用于区分「页面上没有成绩表」与「识别到表但一行没解析成功」。
    struct ExtractStats: Equatable {
        var rows: Int = 0
        var parsed: Int = 0
        var dropped: Int = 0

        var isEmpty: Bool { rows == 0 && parsed == 0 && dropped == 0 }
    }

    /// 只读 status（'ready' / 'empty' / 'login' / 'error'）
    static func status(_ raw: String) -> String {
        guard let obj = jsonObject(raw), let s = obj["status"] as? String else { return "error" }
        return s
    }

    static func stats(_ raw: String) -> ExtractStats {
        guard let obj = jsonObject(raw) else { return ExtractStats() }
        func intOrZero(_ key: String) -> Int {
            if let n = obj[key] as? NSNumber { return n.intValue }
            if let s = obj[key] as? String { return Int(s.trimmingCharacters(in: .whitespaces)) ?? 0 }
            return 0
        }
        return ExtractStats(rows: intOrZero("rows"), parsed: intOrZero("parsed"), dropped: intOrZero("dropped"))
    }

    /// 完整解析；无条目时返回 nil（与 Android 一致，由上层给诊断提示）
    static func parse(_ raw: String, fallbackTerm: TermSpec, now: Int64 = Int64(Date().timeIntervalSince1970 * 1000)) -> TranscriptData? {
        guard let decoded = decodeJSResult(raw),
              let obj = try? JSONSerialization.jsonObject(with: Data(decoded.utf8)) as? [String: Any],
              obj["status"] as? String == "ready",
              let items = obj["items"] as? [[String: Any]], !items.isEmpty else { return nil }

        var grouped: [TermSpec: [GradeEntry]] = [:]
        for item in items {
            let course = cleanCourseName(string(item["course"]))
            let rawScore = string(item["rawScore"])
            guard !course.isEmpty, !rawScore.isEmpty, let score = parseScore(rawScore) else { continue }

            let credits = min(max(Double(string(item["credits"])) ?? 1.0, 0.0), 30.0)
            let gpa = min(max(Double(string(item["gpa"])) ?? estimateGpa(score), 0.0), 5.0)
            let type = string(item["type"]).isEmpty ? "课程" : string(item["type"])
            let regular = parseScore(string(item["regular"]))
            let finalExam = parseScore(string(item["finalExam"]))
            let term = parseTerm(string(item["semester"])) ?? fallbackTerm

            let entry = GradeEntry(
                course: String(course.prefix(100)),
                type: String(type.prefix(30)),
                credits: credits,
                score: score,
                gpa: gpa,
                courseworkScore: regular,
                finalScore: finalExam
            )
            grouped[term, default: []].append(entry)
        }
        guard !grouped.isEmpty else { return nil }

        let semesters = grouped.keys
            .sorted { $0.xnm == $1.xnm ? $0.term < $1.term : $0.xnm < $1.xnm }
            .map { spec -> SemesterTranscript in
                var seen = Set<String>()
                var unique: [GradeEntry] = []
                for entry in grouped[spec] ?? [] where !seen.contains(entry.course) {
                    seen.insert(entry.course)
                    unique.append(entry)
                }
                return SemesterTranscript(xnm: spec.xnm, term: spec.term, courses: unique)
            }
        return TranscriptData(fetchedAt: now, semesters: semesters)
    }

    // MARK: - 字段清洗

    private static let courseCodeRE = try! NSRegularExpression(
        pattern: "^[A-Za-z0-9][A-Za-z0-9_\\-]{4,23}[\\s:：\\-—]+(?=[\\u4e00-\\u9fa5A-Za-z])"
    )
    private static let termRE = try! NSRegularExpression(pattern: "([0-9]{4})\\s*-\\s*[0-9]{4}\\s*-\\s*([1-3])")

    /// 去掉课程名前的课程代码：“6666GB21 Linux操作系统应用” → “Linux操作系统应用”
    private static func cleanCourseName(_ raw: String) -> String {
        let text = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !text.isEmpty else { return "" }
        let range = NSRange(location: 0, length: (text as NSString).length)
        let stripped = courseCodeRE.stringByReplacingMatches(in: text, range: range, withTemplate: "")
        return stripped.trimmingCharacters(in: .whitespacesAndNewlines)
    }

    private static func parseTerm(_ raw: String) -> TermSpec? {
        let ns = raw as NSString
        guard let m = termRE.firstMatch(in: raw, range: NSRange(location: 0, length: ns.length)),
              let year = Int(ns.substring(with: m.range(at: 1))),
              let term = Int(ns.substring(with: m.range(at: 2))),
              (2000...2099).contains(year), (1...3).contains(term) else { return nil }
        return TermSpec(xnm: year, term: term)
    }

    /// 数值分直接取；等级制按 Android 同一套映射折算
    private static func parseScore(_ raw: String) -> Double? {
        let text = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        if let value = Double(text) { return min(max(value, 0.0), 100.0) }
        if text.contains("优") { return 95.0 }
        if text.contains("良") { return 85.0 }
        if text.contains("中") { return 75.0 }
        if text.contains("不及格") || text.contains("不合格") || text.contains("未通过") { return 45.0 }
        if text.contains("及格") || text.contains("合格") || text.contains("通过") || text.contains("免修") { return 65.0 }
        return nil
    }

    /// 缺绩点时按分数估算（与 Android `estimateGpa` 同一口径）
    private static func estimateGpa(_ score: Double) -> Double {
        if score < 60 { return 0 }
        if score >= 90 { return 4 }
        return (score - 50).rounded(.towardZero) / 10
    }

    // MARK: - JS 返回值解码

    /// WKWebView 的 evaluateJavaScript 可能直接给字符串，也可能给被再次编码的 JSON 字符串
    private static func decodeJSResult(_ raw: String) -> String? {
        let text = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        if text.isEmpty || text == "null" || text == "undefined" { return nil }
        if text.hasPrefix("\"") {
            return try? JSONDecoder().decode(String.self, from: Data(text.utf8))
        }
        return text
    }

    private static func jsonObject(_ raw: String) -> [String: Any]? {
        guard let decoded = decodeJSResult(raw) else { return nil }
        return (try? JSONSerialization.jsonObject(with: Data(decoded.utf8))) as? [String: Any]
    }

    private static func string(_ value: Any?) -> String {
        if let s = value as? String { return s.trimmingCharacters(in: .whitespacesAndNewlines) }
        if let n = value as? NSNumber { return n.stringValue }
        return ""
    }
}
