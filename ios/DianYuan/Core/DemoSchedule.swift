import Foundation

/// 内置示例课表。
///
/// 教务尚未同步时（首启、退出登录后）用它撑起周视图，界面不至于空白；
/// 一旦同步到真实课表，`ScheduleStore` 会整体切换到 `CachedSchedule`，
/// 视图层无需任何改动。
enum DemoSchedule {

    /// 示例课表覆盖的总周数：比学期实际周数略宽，保证「本周」永远落在范围内
    static let weekCount = 20

    /// 当前所属学期（按校历规则推断）
    static var term: TermSpec { TermCalculator.autoTerm() }

    /// 本学期第一周周一
    static var termStart: Date {
        TermCalculator.defaultTermStart(xnm: term.xnm, term: term.term)
    }

    /// 今天所在的周次，夹取到示例课表范围内
    static func currentWeek() -> Int {
        let w = TermCalculator.weekOf(termStart: termStart)
        return min(max(w, 1), weekCount)
    }

    /// 指定周的周一日期
    static func weekStart(of week: Int) -> Date {
        TermCalculator.weekStart(termStart: termStart, week: week)
    }

    /// 指定周实际要显示的课程（示例数据不含临时调课，直接按 weeks 过滤）
    static func courses(inWeek week: Int) -> [CourseBlock] {
        courses.filter { $0.coversWeek(week) }
    }

    // MARK: - 示例数据

    private static func course(
        _ name: String,
        _ place: String,
        _ teacher: String,
        day: Int,
        from: Int,
        to: Int,
        weeks: ClosedRange<Int>
    ) -> CourseBlock {
        CourseBlock(
            name: name,
            place: place,
            teacher: teacher,
            campus: "本部",
            dayOfWeek: day,
            startPeriod: from,
            endPeriod: to,
            weeks: Array(weeks),
            weeksText: "\(weeks.lowerBound)-\(weeks.upperBound)周"
        )
    }

    /// 专业方向取自学校电力类专业；节次与官方作息表（1–11 节）严格对应。
    /// 同一门课在一周内出现多次时，课名相同即可自动获得同一配色，验证配色逻辑。
    static let courses: [CourseBlock] = [
        // 周一
        course("高等数学", "1-201", "李明", day: 1, from: 1, to: 2, weeks: 1...16),
        course("大学英语", "3-105", "王芳", day: 1, from: 3, to: 4, weeks: 1...16),
        course("大学物理", "2-301", "陈志强", day: 1, from: 5, to: 6, weeks: 1...14),

        // 周二
        course("电路分析基础", "4-202", "黄海涛", day: 2, from: 1, to: 2, weeks: 1...18),
        course("电子技术基础", "4-305", "刘伟", day: 2, from: 3, to: 4, weeks: 1...18),
        course("工程制图", "5-101", "周敏", day: 2, from: 7, to: 8, weeks: 1...12),

        // 周三
        course("思想道德与法治", "1-401", "张红", day: 3, from: 1, to: 2, weeks: 1...16),
        course("高等数学", "1-201", "李明", day: 3, from: 3, to: 4, weeks: 1...16),
        course("体育", "体育馆", "赵强", day: 3, from: 7, to: 8, weeks: 1...16),

        // 周四
        course("电力系统基础", "6-201", "孙建国", day: 4, from: 1, to: 2, weeks: 1...16),
        course("大学英语", "3-105", "王芳", day: 4, from: 5, to: 6, weeks: 1...16),
        course("单片机原理及应用", "4-401", "吴磊", day: 4, from: 9, to: 10, weeks: 1...14),

        // 周五
        course("电路分析基础", "4-202", "黄海涛", day: 5, from: 3, to: 4, weeks: 1...18),
        course("电力系统基础", "6-201", "孙建国", day: 5, from: 5, to: 6, weeks: 1...16),
    ]

    /// 打包成与教务同步同构的缓存对象，方便后续直接替换数据源
    static func cachedSchedule() -> CachedSchedule {
        CachedSchedule(
            xnm: term.xnm,
            term: term.term,
            fetchedAt: Int64(Date().timeIntervalSince1970),
            student: StudentInfo(name: "示例同学", studentId: "2025000000", className: "电力2501班"),
            courses: courses,
            firstWeekMonday: CampusCalendar.epochDay(termStart),
            importedWeekCount: weekCount,
            practiceNotes: ""
        )
    }
}
