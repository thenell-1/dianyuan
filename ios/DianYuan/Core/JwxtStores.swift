import Foundation
import Combine

/// 课表数据源。
///
/// 优先使用教务同步下来的缓存（Documents/schedule.json）；
/// 尚未同步时回落桌面内置示例课表，保证首启也能看到完整界面。
final class ScheduleStore: ObservableObject {

    private static let filename = "schedule.json"

    @Published private(set) var schedule: CachedSchedule?

    init() {
        let cached = AppStorage.loadFile(CachedSchedule.self, filename: Self.filename)
        schedule = (cached?.courses.isEmpty == false) ? cached : nil
    }

    /// 当前展示的是否为内置示例课表
    var isDemo: Bool { schedule == nil }

    var term: TermSpec {
        guard let schedule else { return DemoSchedule.term }
        return TermSpec(xnm: schedule.xnm, term: schedule.term)
    }

    /// 课件覆盖周数：真实课表按抓取到的最大周，示例课表固定 20 周
    var weekCount: Int {
        guard let schedule, schedule.importedWeekCount > 0 else { return DemoSchedule.weekCount }
        return min(max(schedule.importedWeekCount, 1), 40)
    }

    var termStart: Date {
        if let day = schedule?.firstWeekMonday, day > 0 {
            return CampusCalendar.date(fromEpochDay: day)
        }
        return DemoSchedule.termStart
    }

    var courseCount: Int { schedule?.courses.count ?? DemoSchedule.courses.count }

    var fetchedAt: Date? {
        guard let millis = schedule?.fetchedAt, millis > 0 else { return nil }
        return Date(timeIntervalSince1970: Double(millis) / 1000)
    }

    var practiceNotes: String { schedule?.practiceNotes ?? "" }

    // MARK: - 周次查询

    func currentWeek() -> Int {
        min(max(TermCalculator.weekOf(termStart: termStart), 1), weekCount)
    }

    func weekStart(of week: Int) -> Date {
        TermCalculator.weekStart(termStart: termStart, week: week)
    }

    func courses(inWeek week: Int) -> [CourseBlock] {
        guard let schedule else { return DemoSchedule.courses(inWeek: week) }
        return schedule.courses.filter { $0.coversWeek(week) }
    }

    // MARK: - 写入

    /// 写入一次教务同步结果；同学期的第一周周一沿用上一次设置，避免换设备后周次错位
    func apply(_ semester: DongdianSemester) {
        var cached = schedule ?? CachedSchedule(xnm: semester.term.xnm, term: semester.term.term)
        cached.xnm = semester.term.xnm
        cached.term = semester.term.term
        cached.fetchedAt = Int64(Date().timeIntervalSince1970 * 1000)
        cached.courses = semester.courses
        cached.firstWeekMonday = CampusCalendar.epochDay(suggestedMonday(for: semester.term))
        cached.importedWeekCount = semester.maxWeek
        cached.practiceNotes = semester.practiceNotes
        schedule = cached
        AppStorage.saveFile(cached, filename: Self.filename)
    }

    /// 写入一份分享课表：覆盖当前学期导入的课程，保留本机其他数据（自定义课程、笔记、调课记录独立存储）
    func apply(shared: SharedSchedule, term: TermSpec) {
        var cached = toLocalSchedule(data: shared, term: term, previous: schedule)
        cached.xnm = term.xnm
        cached.term = term.term
        cached.fetchedAt = Int64(Date().timeIntervalSince1970 * 1000)
        schedule = cached
        AppStorage.saveFile(cached, filename: Self.filename)
    }

    func clear() {
        schedule = nil
        AppStorage.removeFile(filename: Self.filename)
    }

    private func suggestedMonday(for term: TermSpec) -> Date {
        if let schedule, schedule.xnm == term.xnm, schedule.term == term.term,
           let day = schedule.firstWeekMonday, day > 0 {
            return CampusCalendar.date(fromEpochDay: day)
        }
        return CampusCalendar.nextOrSameMonday(
            after: TermCalculator.defaultTermStart(xnm: term.xnm, term: term.term)
        )
    }
}

/// 成绩数据源（本地缓存 + 教务同步结果）。
final class TranscriptStore: ObservableObject {

    private static let filename = "transcript.json"

    @Published private(set) var transcript: TranscriptData?

    init() {
        transcript = AppStorage.loadFile(TranscriptData.self, filename: Self.filename)
    }

    var totalCourses: Int { transcript?.totalCourses ?? 0 }
    var semesterCount: Int { transcript?.semesters.count ?? 0 }

    var latestSemester: SemesterTranscript? {
        transcript?.semesters.sorted { $0.spec.rank < $1.spec.rank }.last
    }

    var fetchedAt: Date? {
        guard let millis = transcript?.fetchedAt, millis > 0 else { return nil }
        return Date(timeIntervalSince1970: Double(millis) / 1000)
    }

    func apply(_ data: TranscriptData) {
        transcript = data
        AppStorage.saveFile(data, filename: Self.filename)
    }

    func clear() {
        transcript = nil
        AppStorage.removeFile(filename: Self.filename)
    }
}
