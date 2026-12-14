import Foundation

// MARK: - 日期工具（epochDay 与 Android LocalDate.toEpochDay 对齐）

extension CampusCalendar {
    static let epoch1970 = date(year: 1970, month: 1, day: 1)

    static func epochDay(_ date: Date) -> Int {
        daysBetween(epoch1970, date)
    }

    static func date(fromEpochDay day: Int) -> Date {
        calendar.date(byAdding: .day, value: day, to: epoch1970) ?? epoch1970
    }
}

// MARK: - 课表

/// 一门课程在课表中的一个「格子」：第 dayOfWeek 天的第 startPeriod..endPeriod 节，
/// 在 weeks 中的每一周上课。字段名与教务解析结果保持一致。
struct CourseBlock: Codable, Equatable, Identifiable {
    var name: String
    var place: String
    var teacher: String
    var campus: String
    var dayOfWeek: Int
    var startPeriod: Int
    var endPeriod: Int
    var weeks: [Int]
    var weeksText: String
    var className: String = ""

    var id: String { stableKey }

    func coversWeek(_ week: Int) -> Bool { weeks.contains(week) }

    /// 本地管理（隐藏/恢复）用的稳定标识：同一门课的同一格子
    var stableKey: String {
        [name, String(dayOfWeek), String(startPeriod), String(endPeriod), teacher, className].joined(separator: "|")
    }
}

struct StudentInfo: Codable, Equatable {
    var name: String = ""
    var studentId: String = ""
    var className: String = ""
    var department: String = ""
    var major: String = ""
    var grade: String = ""
}

/// 空闲时间块分析：用户手动添加的每周重复事务。startMin/endMin 为当日 0 点起分钟数。
struct BusyBlock: Codable, Equatable, Identifiable {
    let id: Int64
    var title: String
    var dayOfWeek: Int
    var startMin: Int
    var endMin: Int
}

struct CachedSchedule: Codable, Equatable {
    var xnm: Int = 0
    var term: Int = 1
    var fetchedAt: Int64 = 0
    var student: StudentInfo = StudentInfo()
    var courses: [CourseBlock] = []
    var firstWeekMonday: Int? = nil   // epochDay，与 Android LocalDate.toEpochDay 对齐
    var importedWeekCount: Int = 0
    var practiceNotes: String = ""

    var isEmpty: Bool { courses.isEmpty }
}

/// 单节课的作息时间（24 小时制）
struct PeriodTime: Codable, Equatable, Identifiable {
    var period: Int
    var startHour: Int
    var startMinute: Int
    var endHour: Int
    var endMinute: Int

    var id: Int { period }
    var startMinutes: Int { startHour * 60 + startMinute }
    var endMinutes: Int { endHour * 60 + endMinute }

    func startText() -> String { String(format: "%02d:%02d", startHour, startMinute) }
    func endText() -> String { String(format: "%02d:%02d", endHour, endMinute) }
}

/// 用户手动添加的课程（本地，独立于教务同步数据，合并进课表显示）
struct CustomCourse: Codable, Equatable {
    var name: String
    var place: String = ""
    var teacher: String = ""
    var dayOfWeek: Int
    var startPeriod: Int
    var endPeriod: Int
    var startWeek: Int
    var endWeek: Int
    var oddOnly: Bool = false
    var evenOnly: Bool = false

    func toCourseBlock() -> CourseBlock {
        var weeks: [Int] = []
        for w in startWeek...endWeek {
            if oddOnly {
                if w % 2 == 1 { weeks.append(w) }
            } else if evenOnly {
                if w % 2 == 0 { weeks.append(w) }
            } else {
                weeks.append(w)
            }
        }
        return CourseBlock(
            name: name, place: place, teacher: teacher, campus: "",
            dayOfWeek: dayOfWeek, startPeriod: startPeriod, endPeriod: endPeriod,
            weeks: weeks, weeksText: ""
        )
    }
}

// MARK: - 临时调课

/// 临时调课记录：独立于教务同步数据，渲染时在对应周生效，绝不覆盖原始课表。
/// Cancel=停课；Move=换时间；AddExtra=加临时课。
enum ScheduleAdjustment: Codable, Equatable {
    case cancel(stableKey: String, week: Int)
    case move(stableKey: String, week: Int, newDay: Int, newStartPeriod: Int, newEndPeriod: Int, newPlace: String = "")
    case addExtra(week: Int, name: String, place: String = "", teacher: String = "", dayOfWeek: Int, startPeriod: Int, endPeriod: Int)

    var week: Int {
        switch self {
        case .cancel(_, let w), .move(_, let w, _, _, _, _), .addExtra(let w, _, _, _, _, _, _):
            return w
        }
    }

    /// 生成一次性 CourseBlock（仅那一周）
    func toCourseBlock(original: CourseBlock) -> CourseBlock {
        let w = week
        switch self {
        case .cancel:
            var o = original
            o.weeks = o.weeks.filter { $0 != w }
            return o
        case .move(_, _, let newDay, let newStart, let newEnd, let newPlace):
            return CourseBlock(
                name: original.name,
                place: newPlace.isEmpty ? original.place : newPlace,
                teacher: original.teacher, campus: original.campus,
                dayOfWeek: newDay, startPeriod: newStart, endPeriod: newEnd,
                weeks: [w], weeksText: "临时调课（第\(w)周）", className: original.className
            )
        case .addExtra(_, let name, let place, let teacher, let dayOfWeek, let startPeriod, let endPeriod):
            return CourseBlock(
                name: name, place: place, teacher: teacher, campus: original.campus,
                dayOfWeek: dayOfWeek, startPeriod: startPeriod, endPeriod: endPeriod,
                weeks: [w], weeksText: "临时课（第\(w)周）", className: original.className
            )
        }
    }

    // —— 手动 Codable：type 鉴别符与 Android 多态序列化类名对齐（Cancel/Move/AddExtra）——
    private enum CodingKeys: String, CodingKey {
        case type, stableKey, week, newDay, newStartPeriod, newEndPeriod, newPlace,
             name, place, teacher, dayOfWeek, startPeriod, endPeriod
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        let type = try c.decode(String.self, forKey: .type)
        switch type {
        case "Cancel":
            self = .cancel(
                stableKey: try c.decode(String.self, forKey: .stableKey),
                week: try c.decode(Int.self, forKey: .week)
            )
        case "Move":
            self = .move(
                stableKey: try c.decode(String.self, forKey: .stableKey),
                week: try c.decode(Int.self, forKey: .week),
                newDay: try c.decode(Int.self, forKey: .newDay),
                newStartPeriod: try c.decode(Int.self, forKey: .newStartPeriod),
                newEndPeriod: try c.decode(Int.self, forKey: .newEndPeriod),
                newPlace: try c.decodeIfPresent(String.self, forKey: .newPlace) ?? ""
            )
        case "AddExtra":
            self = .addExtra(
                week: try c.decode(Int.self, forKey: .week),
                name: try c.decode(String.self, forKey: .name),
                place: try c.decodeIfPresent(String.self, forKey: .place) ?? "",
                teacher: try c.decodeIfPresent(String.self, forKey: .teacher) ?? "",
                dayOfWeek: try c.decode(Int.self, forKey: .dayOfWeek),
                startPeriod: try c.decode(Int.self, forKey: .startPeriod),
                endPeriod: try c.decode(Int.self, forKey: .endPeriod)
            )
        default:
            throw DecodingError.dataCorruptedError(forKey: .type, in: c, debugDescription: "未知调课类型: \(type)")
        }
    }

    func encode(to encoder: Encoder) throws {
        var c = encoder.container(keyedBy: CodingKeys.self)
        switch self {
        case .cancel(let stableKey, let week):
            try c.encode("Cancel", forKey: .type)
            try c.encode(stableKey, forKey: .stableKey)
            try c.encode(week, forKey: .week)
        case .move(let stableKey, let week, let newDay, let newStart, let newEnd, let newPlace):
            try c.encode("Move", forKey: .type)
            try c.encode(stableKey, forKey: .stableKey)
            try c.encode(week, forKey: .week)
            try c.encode(newDay, forKey: .newDay)
            try c.encode(newStart, forKey: .newStartPeriod)
            try c.encode(newEnd, forKey: .newEndPeriod)
            try c.encode(newPlace, forKey: .newPlace)
        case .addExtra(let week, let name, let place, let teacher, let dayOfWeek, let startPeriod, let endPeriod):
            try c.encode("AddExtra", forKey: .type)
            try c.encode(week, forKey: .week)
            try c.encode(name, forKey: .name)
            try c.encode(place, forKey: .place)
            try c.encode(teacher, forKey: .teacher)
            try c.encode(dayOfWeek, forKey: .dayOfWeek)
            try c.encode(startPeriod, forKey: .startPeriod)
            try c.encode(endPeriod, forKey: .endPeriod)
        }
    }
}

// MARK: - 课程笔记

enum NoteKind: String, Codable, CaseIterable {
    case homework = "作业"
    case note = "笔记"
    case point = "考点"
}

/// 课程笔记：一门课下用户记的作业/笔记/考点，同一张表按 kind 区分。
struct CourseNote: Codable, Equatable, Identifiable {
    let id: String
    var course: String
    var kind: NoteKind = .note
    var content: String = ""
    var images: [String] = []
    var remindAt: Int64? = nil
    var remindText: String = ""
    var done: Bool = false
    var createdAt: Int64 = 0
    var updatedAt: Int64 = 0
}

// MARK: - 作息

/// 默认作息（1–11 节），取自广西电力职业技术学院官方课表作息。
func defaultPeriodTimes() -> [PeriodTime] {
    [
        PeriodTime(period: 1, startHour: 8, startMinute: 30, endHour: 9, endMinute: 10),
        PeriodTime(period: 2, startHour: 9, startMinute: 20, endHour: 10, endMinute: 0),
        PeriodTime(period: 3, startHour: 10, startMinute: 20, endHour: 11, endMinute: 0),
        PeriodTime(period: 4, startHour: 11, startMinute: 10, endHour: 11, endMinute: 50),
        PeriodTime(period: 5, startHour: 14, startMinute: 30, endHour: 15, endMinute: 10),
        PeriodTime(period: 6, startHour: 15, startMinute: 20, endHour: 16, endMinute: 0),
        PeriodTime(period: 7, startHour: 16, startMinute: 10, endHour: 16, endMinute: 50),
        PeriodTime(period: 8, startHour: 16, startMinute: 51, endHour: 17, endMinute: 30),
        PeriodTime(period: 9, startHour: 19, startMinute: 40, endHour: 20, endMinute: 20),
        PeriodTime(period: 10, startHour: 20, startMinute: 30, endHour: 21, endMinute: 10),
        PeriodTime(period: 11, startHour: 21, startMinute: 20, endHour: 22, endMinute: 0),
    ]
}

/// 校验作息：非空、≤20 节、period 从 1 连续递增、每节 start<end、相邻节不重叠。
func validPeriodTimes(_ periods: [PeriodTime]) -> Bool {
    guard !periods.isEmpty, periods.count <= 20 else { return false }
    for (i, p) in periods.enumerated() {
        if p.period != i + 1 { return false }
    }
    for p in periods {
        if p.startMinutes >= p.endMinutes { return false }
    }
    for i in 0..<(periods.count - 1) {
        if periods[i].endMinutes > periods[i + 1].startMinutes { return false }
    }
    return true
}
