import Foundation

/// 课表分享数据（标准 JSON 格式），跨设备跨系统解析。
/// 新导出一律为 JSON 文件；旧版「电院口令 / .ddkb」兼容导入暂未实现（iOS 新端无历史数据）。

struct SharedSchedule: Codable, Equatable {
    var format: String = Self.FORMAT
    var version: Int = Self.VERSION
    var monday: String          // "yyyy-MM-dd"
    var courses: [SharedCourse]

    static let FORMAT = "gxdlxy-timetable-share"
    static let VERSION = 1

    var mondayDate: Date { ScheduleShareCodec.parseMonday(monday) ?? Date() }

    /// 推断该课表所属学期（取与周一日期最接近的默认学期起始日）
    func suggestedTerm() -> TermSpec {
        let md = mondayDate
        var best = TermSpec(xnm: CampusCalendar.calendar.component(.year, from: md) - 1, term: 1)
        var bestDiff = Int.max
        let year = CampusCalendar.calendar.component(.year, from: md)
        for xnm in (year - 1)...year {
            for term in 1...3 {
                let start = TermCalculator.defaultTermStart(xnm: xnm, term: term)
                let diff = abs(CampusCalendar.daysBetween(start, md))
                if diff < bestDiff { bestDiff = diff; best = TermSpec(xnm: xnm, term: term) }
            }
        }
        return best
    }

    func toCourseBlocks() -> [CourseBlock] {
        courses.map { course in
            CourseBlock(
                name: course.name, place: course.place, teacher: course.teacher,
                campus: course.campus, dayOfWeek: course.dayOfWeek,
                startPeriod: course.startPeriod, endPeriod: course.endPeriod,
                weeks: course.weeks, weeksText: "\(course.weeks.map(String.init).joined(separator: ","))周"
            )
        }
    }
}

struct SharedCourse: Codable, Equatable {
    var name: String
    var dayOfWeek: Int
    var startPeriod: Int
    var endPeriod: Int
    var weeks: [Int]
    var place: String = ""
    var teacher: String = ""
    var campus: String = ""
}

enum ScheduleShareCodec {
    private static let maxInput = 400_000
    private static let maxJson = 256_000

    private static let isoMonday: DateFormatter = {
        let f = DateFormatter()
        f.calendar = CampusCalendar.calendar
        f.timeZone = CampusCalendar.calendar.timeZone
        f.locale = Locale(identifier: "en_US_POSIX")
        f.dateFormat = "yyyy-MM-dd"
        return f
    }()

    static func parseMonday(_ s: String) -> Date? {
        isoMonday.date(from: s.trimmingCharacters(in: .whitespaces))
    }

    static func formatMonday(_ date: Date) -> String {
        isoMonday.string(from: date)
    }

    /// 从周一日期与课程块构造分享数据
    static func from(monday: Date, courses: [CourseBlock]) -> SharedSchedule {
        let seen = NSMutableOrderedSet()
        var shared: [SharedCourse] = []
        for c in courses {
            let key = "\(c.name)|\(c.dayOfWeek)|\(c.startPeriod)|\(c.endPeriod)|\(c.teacher)|\(c.place)|\(c.campus)"
            if seen.contains(key) { continue }
            seen.add(key)
            let weeks = Array(Set(c.weeks)).sorted()
            shared.append(SharedCourse(
                name: c.name, dayOfWeek: c.dayOfWeek, startPeriod: c.startPeriod,
                endPeriod: c.endPeriod, weeks: weeks, place: c.place, teacher: c.teacher, campus: c.campus
            ))
        }
        let data = SharedSchedule(monday: formatMonday(monday), courses: shared)
        try! validate(data) // from() 由本端数据构造，应恒合法
        return data
    }

    /// 导出为标准 JSON 文本（UTF-8，可直接保存为 .json 文件）
    static func encode(_ data: SharedSchedule) throws -> String {
        try validate(data)
        let encoder = JSONEncoder()
        encoder.outputFormatting = [.prettyPrinted, .sortedKeys]
        let encoded = try encoder.encode(data)
        let text = String(data: encoded, encoding: .utf8) ?? ""
        guard text.utf8.count <= maxJson else { throw CodecError.tooLarge }
        return text
    }

    /// 解析 JSON 文本为分享数据（仅支持标准 JSON；旧版口令未实现）
    static func decode(_ input: String) throws -> SharedSchedule {
        var text = input.trimmingCharacters(in: .whitespacesAndNewlines)
        text = text.removingPrefix("\u{FEFF}")
        guard !text.isEmpty, text.utf8.count <= maxInput else { throw CodecError.invalidInput }
        for prefix in ["电院口令 DDKB1:", "东电课表口令 DDKB1:", "Lianx校园口令 DDKB1:", "DDKB1:"] {
            if text.hasPrefix(prefix) { throw CodecError.legacyNotSupported }
        }
        guard text.hasPrefix("{") else { throw CodecError.notJson }
        guard text.utf8.count <= maxJson else { throw CodecError.tooLarge }
        let decoder = JSONDecoder()
        let data = try decoder.decode(SharedSchedule.self, from: Data(text.utf8))
        guard data.format == SharedSchedule.FORMAT else { throw CodecError.unknownFormat }
        guard data.version == SharedSchedule.VERSION else { throw CodecError.unknownVersion }
        try validate(data)
        return data
    }

    private static func validate(_ data: SharedSchedule) throws {
        let monday = parseMonday(data.monday)
        guard let monday else { throw CodecError.invalidMonday }
        let comps = CampusCalendar.calendar.dateComponents([.year, .weekday], from: monday)
        guard let year = comps.year, (2000...2100).contains(year) else { throw CodecError.invalidMonday }
        guard comps.weekday == 2 else { throw CodecError.mondayNotMonday } // 2 = Monday
        guard (1...400).contains(data.courses.count) else { throw CodecError.invalidCourseCount }
        for c in data.courses {
            guard !c.name.isEmpty else { throw CodecError.invalidCourseField }
            for v in [c.name, c.place, c.teacher, c.campus] {
                guard v.utf8.count <= 160, !hasControlChar(v) else {
                    throw CodecError.invalidCourseField
                }
            }
            guard (1...7).contains(c.dayOfWeek),
                  (1...20).contains(c.startPeriod),
                  (c.startPeriod...20).contains(c.endPeriod),
                  (1...40).contains(c.weeks.count),
                  c.weeks.allSatisfy({ (1...40).contains($0) })
            else { throw CodecError.invalidCourseField }
        }
    }

    enum CodecError: Error, LocalizedError {
        case invalidInput, notJson, tooLarge, unknownFormat, unknownVersion
        case invalidMonday, mondayNotMonday, invalidCourseCount, invalidCourseField
        case legacyNotSupported

        var errorDescription: String? {
            switch self {
            case .invalidInput: return "课表内容为空或超过大小限制"
            case .notJson: return "不是课表 JSON"
            case .tooLarge: return "课表 JSON 超过大小限制"
            case .unknownFormat: return "不是电院课表分享文件"
            case .unknownVersion: return "不支持的课表版本"
            case .invalidMonday: return "课表起始周一日期无效"
            case .mondayNotMonday: return "课表起始日不是周一"
            case .invalidCourseCount: return "课程数量不在 1..400 范围内"
            case .invalidCourseField: return "课程字段不合法"
            case .legacyNotSupported: return "旧版口令导入暂不支持，请使用标准 JSON 课表文件"
            }
        }
    }
}

private func hasControlChar(_ s: String) -> Bool {
    s.rangeOfCharacter(from: CharacterSet.controlCharacters) != nil
}

private extension String {
    func removingPrefix(_ prefix: String) -> String {
        hasPrefix(prefix) ? String(dropFirst(prefix.count)) : self
    }
}

/// 把分享数据转为本地 CachedSchedule；复用 previous 中同格子课程的 className
func toLocalSchedule(data: SharedSchedule, term: TermSpec, previous: CachedSchedule?) -> CachedSchedule {
    var oldBySlot: [String: CourseBlock] = [:]
    for c in previous?.courses ?? [] {
        let key = "\(c.name)|\(c.dayOfWeek)|\(c.startPeriod)|\(c.endPeriod)|\(c.teacher)|\(c.place)"
        oldBySlot[key] = c
    }
    var seen = Set<String>()
    var incoming: [CourseBlock] = []
    for course in data.toCourseBlocks() {
        let key = "\(course.name)|\(course.dayOfWeek)|\(course.startPeriod)|\(course.endPeriod)|\(course.teacher)|\(course.place)"
        guard !seen.contains(key) else { continue }
        seen.insert(key)
        var block = course
        block.className = oldBySlot[key]?.className ?? ""
        incoming.append(block)
    }
    var base = previous ?? CachedSchedule(xnm: term.xnm, term: term.term)
    base.courses = incoming
    base.firstWeekMonday = CampusCalendar.epochDay(data.mondayDate)
    base.importedWeekCount = incoming.flatMap { $0.weeks }.max() ?? 0
    return base
}
