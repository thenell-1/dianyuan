import Foundation

/// 一次教务课表抓取的解析结果，对应 Android 端 `DongdianSemester`。
struct DongdianSemester: Equatable {
    var term: TermSpec
    var maxWeek: Int
    var courses: [CourseBlock]
    var practiceNotes: String
}

enum JwxtParseError: Error, LocalizedError {
    case tooLarge(Int)
    case badJSON(String)
    case notReady(String)
    case tooManyCourses(Int)
    case badSemester(String)
    case notesTooLong
    case badField(String)
    case empty

    var errorDescription: String? {
        switch self {
        case .tooLarge(let n): return "课表数据过大（\(n) 字节），已拒绝解析"
        case .badJSON(let msg): return "课表数据结构异常：\(msg)"
        case .notReady(let status): return "课表页未就绪（status=\(status)）"
        case .tooManyCourses(let n): return "课程数量异常（\(n) 门），已拒绝解析"
        case .badSemester(let raw): return "学期标识无法识别：\(raw)"
        case .notesTooLong: return "实践备注过长，已拒绝解析"
        case .badField(let msg): return "课程字段异常：\(msg)"
        case .empty: return "课表为空"
        }
    }
}

/// 解析注入脚本 `timetable_extract.js` 返回的 JSON。
///
/// 与 Android 端 `DongdianSemester.parse` 保持同一套校验：结构、边界、
/// 周次与单双周、去重键（不含展示文案 `weeksText`）。
enum DongdianSemesterParser {

    /// 与 Android 常量一致：超过 24 万字符的 payload 直接拒绝
    static let maxPayloadLength = 240_000

    // MARK: - 状态探测

    /// 只读顶层 `status`，用于判断是否需要换地址重试，不做完整校验。
    static func status(_ payload: String) -> String? {
        guard payload.utf8.count <= maxPayloadLength else { return nil }
        guard let data = payload.data(using: .utf8),
              let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else { return nil }
        return root["status"] as? String
    }

    /// 解析并校验完整 payload；任何不合规都抛错，交由上层转成中文提示。
    static func parse(_ payload: String) throws -> DongdianSemester {
        guard payload.utf8.count <= maxPayloadLength else { throw JwxtParseError.tooLarge(payload.utf8.count) }
        let page: Page
        do {
            page = try JSONDecoder().decode(Page.self, from: Data(payload.utf8))
        } catch {
            throw JwxtParseError.badJSON(error.localizedDescription)
        }
        guard page.status == "ready" else { throw JwxtParseError.notReady(page.status) }
        guard page.courses.count <= 300 else { throw JwxtParseError.tooManyCourses(page.courses.count) }
        guard let term = parseSemesterId(page.semester) else {
            throw JwxtParseError.badSemester(page.semester)
        }
        let notes = (page.remarks ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        guard notes.count <= 4_000 else { throw JwxtParseError.notesTooLong }

        var seen = Set<String>()
        var courses: [CourseBlock] = []
        for entry in page.courses {
            let block = try parseCourse(entry)
            // 去重键与 Android 一致：weeksText 不参与身份判定
            let key = [
                block.name, block.place, block.teacher, block.campus,
                String(block.dayOfWeek), String(block.startPeriod), String(block.endPeriod),
                block.weeks.map(String.init).joined(separator: ","),
            ].joined(separator: "|")
            guard !seen.contains(key) else { continue }
            seen.insert(key)
            courses.append(block)
        }
        guard !courses.isEmpty || !notes.isEmpty else { throw JwxtParseError.empty }

        let lastWeek = courses.map { $0.weeks.last ?? 1 }.max() ?? 1
        let pageWeek = min(max(page.maxWeek, 1), 40)
        return DongdianSemester(
            term: term,
            maxWeek: max(pageWeek, lastWeek),
            courses: courses,
            practiceNotes: notes
        )
    }

    // MARK: - 字段解析

    private static let semesterRE = try! NSRegularExpression(pattern: "^(20[0-9]{2})-(20[0-9]{2})-([1-3])$")
    private static let weekRangeRE = try! NSRegularExpression(pattern: "^([0-9]{1,2})(?:\\s*[-~～–至]\\s*([0-9]{1,2}))?$")

    private static func parseSemesterId(_ raw: String) -> TermSpec? {
        guard let g = groups(semesterRE, raw), g.count == 4,
              let year = Int(g[1]), let following = Int(g[2]), let term = Int(g[3]),
              following == year + 1 else { return nil }
        return TermSpec(xnm: year, term: term)
    }

    private static func parseCourse(_ entry: Entry) throws -> CourseBlock {
        let name = entry.name.trimmingCharacters(in: .whitespacesAndNewlines)
        let room = entry.room.trimmingCharacters(in: .whitespacesAndNewlines)
        let teacher = entry.teacher.trimmingCharacters(in: .whitespacesAndNewlines)
        guard (1...160).contains(name.count), room.count <= 160, teacher.count <= 160 else {
            throw JwxtParseError.badField("name='\(name.prefix(40))' room='\(room.prefix(40))' teacher='\(teacher.prefix(20))'")
        }
        guard (1...7).contains(entry.day), (1...20).contains(entry.startNode) else {
            throw JwxtParseError.badField("day=\(entry.day) startNode=\(entry.startNode) course='\(name.prefix(30))'")
        }
        guard (entry.startNode...20).contains(entry.endNode), (0...2).contains(entry.parity) else {
            throw JwxtParseError.badField("startNode=\(entry.startNode) endNode=\(entry.endNode) parity=\(entry.parity) course='\(name.prefix(30))'")
        }
        guard (1...150).contains(entry.weeks.count) else {
            throw JwxtParseError.badField("weeks='\(entry.weeks.prefix(60))'")
        }

        let parts = entry.weeks.split(whereSeparator: { $0 == "," || $0 == "，" || $0 == "、" })
        var weeks: [Int] = []
        for part in parts {
            let text = String(part).trimmingCharacters(in: .whitespacesAndNewlines)
            guard let g = groups(weekRangeRE, text), let start = Int(g[1]) else {
                throw JwxtParseError.badField("周次无法解析：'\(text)' 原文='\(entry.weeks.prefix(60))'")
            }
            let end = Int(g[2]) ?? start
            guard (1...40).contains(start), (start...40).contains(end) else {
                throw JwxtParseError.badField("周次越界：'\(start)-\(end)'")
            }
            for week in start...end where entry.parity == 0 || week % 2 == entry.parity % 2 {
                if !weeks.contains(week) { weeks.append(week) }
            }
        }
        weeks.sort()
        guard !weeks.isEmpty else {
            throw JwxtParseError.badField("单双周过滤后无周次：'\(entry.weeks)' parity=\(entry.parity)")
        }

        let suffix: String
        switch entry.parity {
        case 1: suffix = "（单周）"
        case 2: suffix = "（双周）"
        default: suffix = ""
        }
        return CourseBlock(
            name: name,
            place: room,
            teacher: teacher,
            campus: "",
            dayOfWeek: entry.day,
            startPeriod: entry.startNode,
            endPeriod: entry.endNode,
            weeks: weeks,
            weeksText: "\(entry.weeks.trimmingCharacters(in: .whitespacesAndNewlines))周\(suffix)"
        )
    }

    // MARK: - 正则取值

    /// 整串匹配后返回各分组（0 为整串）；不匹配返回 nil
    private static func groups(_ re: NSRegularExpression, _ text: String) -> [String]? {
        let ns = text as NSString
        guard let m = re.firstMatch(in: text, range: NSRange(location: 0, length: ns.length)),
              m.range == NSRange(location: 0, length: ns.length) else { return nil }
        return (0..<m.numberOfRanges).map { idx in
            let r = m.range(at: idx)
            return r.location == NSNotFound ? "" : ns.substring(with: r)
        }
    }

    // MARK: - 载荷结构

    private struct Page: Decodable {
        let status: String
        let semester: String
        let maxWeek: Int
        let remarks: String?
        let courses: [Entry]
    }

    private struct Entry: Decodable {
        let name: String
        let teacher: String
        let room: String
        let day: Int
        let startNode: Int
        let endNode: Int
        let weeks: String
        let parity: Int
    }
}
