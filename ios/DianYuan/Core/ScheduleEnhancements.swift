import Foundation
import Combine

// MARK: - 自定义课程存储

/// 自定义课程（手动添加的课程），持久化为 Documents 下的 JSON 文件。
final class CustomCourseStore: ObservableObject {
    @Published private(set) var courses: [CustomCourse]
    private let filename: String

    init(filename: String = "custom_courses.json") {
        self.filename = filename
        self.courses = AppStorage.loadFile([CustomCourse].self, filename: filename) ?? []
    }

    func add(_ course: CustomCourse) {
        courses.append(course)
        persist()
    }

    func update(at index: Int, with course: CustomCourse) {
        guard courses.indices.contains(index) else { return }
        courses[index] = course
        persist()
    }

    func remove(at index: Int) {
        guard courses.indices.contains(index) else { return }
        courses.remove(at: index)
        persist()
    }

    func remove(atOffsets offsets: IndexSet) {
        for index in offsets.sorted(by: >) where courses.indices.contains(index) {
            courses.remove(at: index)
        }
        persist()
    }

    func reload() {
        courses = AppStorage.loadFile([CustomCourse].self, filename: filename) ?? []
    }

    private func persist() {
        _ = AppStorage.saveFile(courses, filename: filename)
    }
}

// MARK: - 临时调课存储

/// 临时调课记录（停课 / 调整 / 加临时课），按周生效，不修改原始课表。
final class AdjustmentStore: ObservableObject {
    @Published private(set) var adjustments: [ScheduleAdjustment]
    private let filename: String

    init(filename: String = "schedule_adjustments.json") {
        self.filename = filename
        self.adjustments = AppStorage.loadFile([ScheduleAdjustment].self, filename: filename) ?? []
    }

    func forWeek(_ week: Int) -> [ScheduleAdjustment] {
        adjustments.filter { $0.week == week }
    }

    func add(_ adjustment: ScheduleAdjustment) {
        adjustments.append(adjustment)
        persist()
    }

    func remove(_ adjustment: ScheduleAdjustment) {
        adjustments.removeAll { $0 == adjustment }
        persist()
    }

    func reload() {
        adjustments = AppStorage.loadFile([ScheduleAdjustment].self, filename: filename) ?? []
    }

    private func persist() {
        _ = AppStorage.saveFile(adjustments, filename: filename)
    }
}

// MARK: - 课程笔记存储

/// 课程笔记（作业 / 笔记 / 考点），持久化为 Documents 下的 JSON 文件。
final class CourseNoteStore: ObservableObject {
    @Published private(set) var notes: [CourseNote]
    private let filename: String

    init(filename: String = "course_notes.json") {
        self.filename = filename
        self.notes = AppStorage.loadFile([CourseNote].self, filename: filename) ?? []
    }

    /// 排序规则：有提醒且未完成的排前面，其次按提醒时间升序，再按更新时间降序。
    static func sorted(_ list: [CourseNote]) -> [CourseNote] {
        list.sorted { a, b in
            let pa = (!a.done && a.remindAt != nil) ? 0 : 1
            let pb = (!b.done && b.remindAt != nil) ? 0 : 1
            if pa != pb { return pa < pb }
            let ra = a.remindAt ?? Int64.max
            let rb = b.remindAt ?? Int64.max
            if ra != rb { return ra < rb }
            return a.updatedAt > b.updatedAt
        }
    }

    func notes(forCourse course: String) -> [CourseNote] {
        Self.sorted(notes.filter { $0.course == course })
    }

    func note(id: String) -> CourseNote? {
        notes.first { $0.id == id }
    }

    func upsert(_ note: CourseNote) {
        if let index = notes.firstIndex(where: { $0.id == note.id }) {
            notes[index] = note
        } else {
            notes.append(note)
        }
        persist()
    }

    func delete(id: String) {
        notes.removeAll { $0.id == id }
        persist()
    }

    func setDone(id: String, done: Bool, now: Int64 = Int64(Date().timeIntervalSince1970 * 1000)) {
        guard let index = notes.firstIndex(where: { $0.id == id }) else { return }
        notes[index].done = done
        notes[index].updatedAt = now
        persist()
    }

    func reload() {
        notes = AppStorage.loadFile([CourseNote].self, filename: filename) ?? []
    }

    private func persist() {
        _ = AppStorage.saveFile(notes, filename: filename)
    }
}

// MARK: - 课表合并

/// 将当周的临时调课叠加到课程列表：先停课，再调换，最后追加临时课。
enum AdjustmentMerge {
    static func apply(courses: [CourseBlock], week: Int, adjustments: [ScheduleAdjustment]) -> [CourseBlock] {
        let weekAdjustments = adjustments.filter { $0.week == week }
        if weekAdjustments.isEmpty { return courses }

        var result = courses

        for adjustment in weekAdjustments {
            if case let .cancel(stableKey, _) = adjustment {
                result.removeAll { $0.stableKey == stableKey }
            }
        }

        for adjustment in weekAdjustments {
            if case let .move(stableKey, _, _, _, _, _) = adjustment {
                guard let index = result.firstIndex(where: { $0.stableKey == stableKey }) else { continue }
                result[index] = adjustment.toCourseBlock(original: result[index])
            }
        }

        for adjustment in weekAdjustments {
            if case let .addExtra(_, name, place, teacher, dayOfWeek, startPeriod, endPeriod) = adjustment {
                result.append(
                    CourseBlock(
                        name: name,
                        place: place,
                        teacher: teacher,
                        campus: "",
                        dayOfWeek: dayOfWeek,
                        startPeriod: startPeriod,
                        endPeriod: endPeriod,
                        weeks: [week],
                        weeksText: "临时课（第\(week)周）",
                        className: "tmp_adj_\(week)_\(dayOfWeek)"
                    )
                )
            }
        }

        return result
    }
}

// MARK: - 调课匹配

/// 判断一条调课记录是否对应当前课程（与 Android 端口径一致）。
enum CourseAdjustmentMatch {
    static func matches(_ adjustment: ScheduleAdjustment, course: CourseBlock, week: Int) -> Bool {
        guard adjustment.week == week else { return false }
        switch adjustment {
        case let .cancel(stableKey, _):
            return stableKey == course.stableKey
        case let .move(stableKey, _, newDay, newStartPeriod, newEndPeriod, _):
            if stableKey == course.stableKey { return true }
            return course.weeksText.hasPrefix("临时调课")
                && newDay == course.dayOfWeek
                && newStartPeriod == course.startPeriod
                && newEndPeriod == course.endPeriod
        case let .addExtra(_, name, _, _, dayOfWeek, startPeriod, endPeriod):
            return course.className.hasPrefix("tmp_adj_")
                && name == course.name
                && dayOfWeek == course.dayOfWeek
                && startPeriod == course.startPeriod
                && endPeriod == course.endPeriod
        }
    }

    static func matching(_ adjustments: [ScheduleAdjustment], course: CourseBlock, week: Int) -> [ScheduleAdjustment] {
        adjustments.filter { matches($0, course: course, week: week) }
    }
}

// MARK: - 文案与提醒时间辅助

func weekdayName(_ day: Int) -> String {
    guard (1...7).contains(day) else { return "周—" }
    return ["周一", "周二", "周三", "周四", "周五", "周六", "周日"][day - 1]
}

func periodSpanText(_ start: Int, _ end: Int) -> String {
    end <= start ? "第\(start)节" : "\(start)-\(end)节"
}

func adjustmentDesc(_ adjustment: ScheduleAdjustment) -> String {
    switch adjustment {
    case let .cancel(_, week):
        return "第\(week)周停课"
    case let .move(_, week, newDay, newStartPeriod, newEndPeriod, newPlace):
        let head = "第\(week)周调至 \(weekdayName(newDay)) \(periodSpanText(newStartPeriod, newEndPeriod))"
        return newPlace.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? head : "\(head) · \(newPlace)"
    case let .addExtra(week, name, place, _, dayOfWeek, startPeriod, endPeriod):
        let head = "第\(week)周加临时课「\(name)」 \(weekdayName(dayOfWeek)) \(periodSpanText(startPeriod, endPeriod))"
        return place.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? head : "\(head) · \(place)"
    }
}

/// 提醒时间展示格式：`M/d HH:mm`。
func formatRemind(_ at: Int64) -> String {
    let date = Date(timeIntervalSince1970: Double(at) / 1000)
    let comps = Calendar.current.dateComponents([.month, .day, .hour, .minute], from: date)
    return String(format: "%d/%d %02d:%02d", comps.month ?? 0, comps.day ?? 0, comps.hour ?? 0, comps.minute ?? 0)
}

func quickRemindLabel(_ index: Int) -> String {
    switch index {
    case 0: return "今晚 20:00"
    case 1: return "明天 8:00"
    case 2: return "后天 8:00"
    default: return "本周末"
    }
}

/// 快捷提醒时间：0 今晚 20:00、1 明天 8:00、2 后天 8:00、3 本周日 20:00。
func quickRemind(_ which: Int, now: Date = Date()) -> Int64 {
    let calendar = Calendar.current
    let today = calendar.startOfDay(for: now)

    func millis(day: Date, hour: Int, minute: Int) -> Int64 {
        let target = calendar.date(bySettingHour: hour, minute: minute, second: 0, of: day) ?? day
        return Int64(target.timeIntervalSince1970 * 1000)
    }

    switch which {
    case 0:
        let tonight = calendar.date(bySettingHour: 20, minute: 0, second: 0, of: today) ?? today
        let base = now > tonight ? (calendar.date(byAdding: .day, value: 1, to: today) ?? today) : today
        return millis(day: base, hour: 20, minute: 0)
    case 1:
        let day = calendar.date(byAdding: .day, value: 1, to: today) ?? today
        return millis(day: day, hour: 8, minute: 0)
    case 2:
        let day = calendar.date(byAdding: .day, value: 2, to: today) ?? today
        return millis(day: day, hour: 8, minute: 0)
    default:
        let weekday = calendar.component(.weekday, from: today) // 1 = 周日
        let offset = (8 - weekday) % 7
        var day = calendar.date(byAdding: .day, value: offset, to: today) ?? today
        let sundayTonight = calendar.date(bySettingHour: 20, minute: 0, second: 0, of: day) ?? day
        if sundayTonight <= now {
            day = calendar.date(byAdding: .day, value: 7, to: day) ?? day
        }
        return millis(day: day, hour: 20, minute: 0)
    }
}
