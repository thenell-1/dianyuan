import XCTest
@testable import DianYuan

final class LogicTests: XCTestCase {

    // MARK: - TermCalculator

    func testAutoTermAutumn() {
        let d = CampusCalendar.date(year: 2026, month: 9, day: 15)
        let t = TermCalculator.autoTerm(today: d)
        XCTAssertEqual(t.xnm, 2026)
        XCTAssertEqual(t.term, 1)
        XCTAssertEqual(t.label, "2026-2027学年 第1学期")
    }

    func testAutoTermSpring() {
        let d = CampusCalendar.date(year: 2027, month: 3, day: 5)
        let t = TermCalculator.autoTerm(today: d)
        XCTAssertEqual(t.xnm, 2026)
        XCTAssertEqual(t.term, 2)
    }

    func testAutoTermWinter() {
        let d = CampusCalendar.date(year: 2027, month: 1, day: 15)
        let t = TermCalculator.autoTerm(today: d)
        XCTAssertEqual(t.xnm, 2026)
        XCTAssertEqual(t.term, 1)
    }

    func testDefaultTermStartIsMonday() {
        let start = TermCalculator.defaultTermStart(xnm: 2025, term: 1)
        // 2025-08-26 后第一个周一 = 2025-09-01
        let expected = CampusCalendar.date(year: 2025, month: 9, day: 1)
        XCTAssertEqual(CampusCalendar.daysBetween(start, expected), 0)
        XCTAssertEqual(CampusCalendar.calendar.component(.weekday, from: start), 2)
    }

    func testWeekOfClampedTo1() {
        let start = CampusCalendar.date(year: 2025, month: 9, day: 1)
        let before = CampusCalendar.date(year: 2025, month: 8, day: 25)
        XCTAssertEqual(TermCalculator.weekOf(termStart: start, today: before), 1)
        let sameWeek = CampusCalendar.date(year: 2025, month: 9, day: 1)
        XCTAssertEqual(TermCalculator.weekOf(termStart: start, today: sameWeek), 1)
        let nextWeek = CampusCalendar.date(year: 2025, month: 9, day: 8)
        XCTAssertEqual(TermCalculator.weekOf(termStart: start, today: nextWeek), 2)
    }

    // MARK: - Models / Periods

    func testDefaultPeriodsValid() {
        XCTAssertTrue(validPeriodTimes(defaultPeriodTimes()))
        XCTAssertEqual(defaultPeriodTimes().count, 11)
    }

    func testInvalidPeriodStartAfterEnd() {
        var bad = defaultPeriodTimes()
        bad[0] = PeriodTime(period: 1, startHour: 9, startMinute: 0, endHour: 8, endMinute: 0)
        XCTAssertFalse(validPeriodTimes(bad))
    }

    func testCustomCourseToBlock() {
        let cc = CustomCourse(name: "自习", dayOfWeek: 3, startPeriod: 5, endPeriod: 6,
                              startWeek: 1, endWeek: 4, oddOnly: true)
        let block = cc.toCourseBlock()
        XCTAssertEqual(block.weeks, [1, 3])
        XCTAssertEqual(block.name, "自习")
    }

    func testScheduleAdjustmentCodableRoundtrip() throws {
        let adj: ScheduleAdjustment = .move(stableKey: "k", week: 3, newDay: 2,
                                             newStartPeriod: 1, newEndPeriod: 2, newPlace: "B201")
        let data = try JSONEncoder().encode(adj)
        let decoded = try JSONDecoder().decode(ScheduleAdjustment.self, from: data)
        XCTAssertEqual(adj, decoded)
    }

    // MARK: - 综测

    func testComprehensiveBasic() {
        var st = DEF_COMPREHENSIVE
        st.courses = [
            CourseRow(name: "数学", score: "90", credit: "3"),
            CourseRow(name: "英语", score: "80", credit: "2"),
        ]
        let r = calc(st)
        XCTAssertEqual(r.rows, 2)
        XCTAssertEqual(r.arith, 85, accuracy: 0.01)
        XCTAssertEqual(r.weight, 86, accuracy: 0.01) // (90*3+80*2)/5 = 86
        XCTAssertEqual(r.minV, 80, accuracy: 0.01)
        // 德育 80，达标线 80 → moralOK；总 80*0.3 + 85*0.4 + 0 = 58 → 不合格
        XCTAssertTrue(r.moralOK)
        XCTAssertEqual(r.grade, "不合格")
    }

    func testComprehensiveVeto() {
        var st = DEF_COMPREHENSIVE
        st.veto = true
        st.courses = [CourseRow(name: "x", score: "100", credit: "1")]
        let r = calc(st)
        XCTAssertEqual(r.grade, "不达标")
        XCTAssertEqual(r.gradeNote, "一票否决")
    }

    func testE42AllMet() {
        let e = E42Credits(thought: "1", work: "1", volunteer: "1",
                           culture: "1", skill: "1", other: "1")
        let r = calcE42(e)
        XCTAssertTrue(r.allOK)
        XCTAssertEqual(r.total, 6, accuracy: 0.001)
        XCTAssertTrue(r.miss.isEmpty)
    }

    func testE42Missing() {
        let e = E42Credits(thought: "0.5", work: "1", volunteer: "1",
                           culture: "1", skill: "0", other: "0")
        let r = calcE42(e)
        XCTAssertFalse(r.allOK)
        XCTAssertEqual(r.first4[0].ok, false)
    }

    func testFnFormatting() {
        XCTAssertEqual(fn(80.0), "80")
        XCTAssertEqual(fn(80.5), "80.5")
        XCTAssertEqual(f2(85.0), "85.00")
    }

    // MARK: - 二课

    func testErkeQualified() {
        let c = ErkeCredits(thought: 1, work: 1, volunteer: 1, sports: 1, skill: 1, other: 1)
        let r = calcErke(c)
        XCTAssertEqual(r.total, 6)
        XCTAssertEqual(r.grade, "合格")
        XCTAssertEqual(r.converted ?? -1, 60, accuracy: 0.001)
        XCTAssertTrue(r.fourTwoOk)
    }

    func testErkeConvertedScore() {
        XCTAssertEqual(erkeConvertedScore(6), 60, accuracy: 0.001)
        XCTAssertEqual(erkeConvertedScore(10), 70, accuracy: 0.001) // 60 + 4/0.4 = 70
        XCTAssertEqual(erkeConvertedScore(22), 100, accuracy: 0.001)
        XCTAssertEqual(erkeConvertedScore(30), 100, accuracy: 0.001) // 封顶
    }

    func testErkeGradeBands() {
        XCTAssertEqual(calcErke(ErkeCredits(total: 5)).grade, "不合格")
        XCTAssertEqual(calcErke(ErkeCredits(total: 12)).grade, "良好")
        XCTAssertEqual(calcErke(ErkeCredits(total: 22)).grade, "满分")
    }

    // MARK: - 体测

    func testBmiScoreBands() {
        XCTAssertEqual(bmiScore(22, male: true), 100)
        XCTAssertEqual(bmiScore(17, male: true), 80)   // < 17.9
        XCTAssertEqual(bmiScore(25, male: true), 80)
        XCTAssertEqual(bmiScore(30, male: true), 60)
        XCTAssertEqual(bmiScore(0, male: true), 0)
    }

    func testTizhiOverrideScore() {
        var input = TizhiInput()
        input.overrideScore = 85
        input.overrideSource = "2025-2026-1 体育I"
        let r = evaluateTizhi(input)
        XCTAssertEqual(r.total, 85)
        XCTAssertTrue(r.fromEdu)
        XCTAssertFalse(r.fromManual)
        XCTAssertEqual(r.grade, "良好")
        XCTAssertTrue(r.fromRecord)
    }

    func testTizhiManualTotal() {
        var input = TizhiInput()
        input.manualTotal = 55
        let r = evaluateTizhi(input)
        XCTAssertEqual(r.total, 55)
        XCTAssertTrue(r.fromManual)
        XCTAssertEqual(r.grade, "不及格")
        XCTAssertTrue(r.belowGraduation)
    }

    func testTizhiComputedFromItems() {
        var input = TizhiInput(gender: "male", stage: "lower")
        input.heightCm = 175; input.weightKg = 70  // BMI ≈ 22.86 → 100
        let r = evaluateTizhi(input)
        XCTAssertEqual(r.bmiScore, 100)
        XCTAssertFalse(r.fromRecord) // 七项全空，computedTotal=0 但无 override/manual
        XCTAssertEqual(r.computedTotal, 15, accuracy: 0.5) // 仅 BMI 项 100*0.15
    }

    // MARK: - ScheduleCodec

    func testScheduleCodecRoundtrip() throws {
        let monday = CampusCalendar.date(year: 2025, month: 9, day: 1) // 周一
        let courses = [
            CourseBlock(name: "高等数学", place: "A101", teacher: "张老师", campus: "",
                        dayOfWeek: 1, startPeriod: 1, endPeriod: 2, weeks: [1, 2, 3], weeksText: "")
        ]
        let data = ScheduleShareCodec.from(monday: monday, courses: courses)
        let json = try ScheduleShareCodec.encode(data)
        XCTAssertTrue(json.contains("\"format\" : \"gxdlxy-timetable-share\""))
        let decoded = try ScheduleShareCodec.decode(json)
        XCTAssertEqual(decoded.courses.count, 1)
        XCTAssertEqual(decoded.courses[0].name, "高等数学")
        XCTAssertEqual(decoded.monday, "2025-09-01")
    }

    func testScheduleCodecRejectsBadMonday() {
        let json = """
        {"format":"gxdlxy-timetable-share","version":1,"monday":"2025-09-02","courses":[{"name":"x","dayOfWeek":1,"startPeriod":1,"endPeriod":1,"weeks":[1]}]}
        """
        // 2025-09-02 是周二，应被拒绝
        XCTAssertThrowsError(try ScheduleShareCodec.decode(json))
    }

    func testToLocalSchedulePreservesClassName() {
        let monday = CampusCalendar.date(year: 2025, month: 9, day: 1)
        let data = ScheduleShareCodec.from(monday: monday, courses: [
            CourseBlock(name: "数学", place: "", teacher: "", campus: "",
                        dayOfWeek: 1, startPeriod: 1, endPeriod: 1, weeks: [1], weeksText: "")
        ])
        let previous = CachedSchedule(xnm: 2025, term: 1)
        let merged = toLocalSchedule(data: data, term: TermSpec(xnm: 2025, term: 1), previous: previous)
        XCTAssertEqual(merged.courses.count, 1)
        XCTAssertEqual(merged.firstWeekMonday, CampusCalendar.epochDay(monday))
        XCTAssertEqual(merged.importedWeekCount, 1)
    }

    // MARK: - Stores

    func testUserDefaultsCodableRoundtrip() {
        let key = "test.codable.\(UUID().uuidString)"
        let original = ErkeCredits(thought: 3, work: 2)
        AppStorage.save(original, forKey: key)
        let loaded = AppStorage.load(ErkeCredits.self, forKey: key)
        XCTAssertEqual(loaded, original)
    }

    // MARK: - 示例课表（阶段 C 课表数据源）

    func testDemoScheduleCoursesAreValid() {
        let periods = defaultPeriodTimes()
        XCTAssertFalse(DemoSchedule.courses.isEmpty)
        for c in DemoSchedule.courses {
            XCTAssertFalse(c.name.isEmpty, "课名不能为空")
            XCTAssertTrue((1...7).contains(c.dayOfWeek), "星期越界：\(c.name)")
            XCTAssertGreaterThanOrEqual(c.startPeriod, 1, "起始节次越界：\(c.name)")
            XCTAssertLessThanOrEqual(c.endPeriod, periods.count, "结束节次超出作息表：\(c.name)")
            XCTAssertLessThanOrEqual(c.startPeriod, c.endPeriod, "节次区间倒挂：\(c.name)")
            XCTAssertFalse(c.weeks.isEmpty, "周次不能为空：\(c.name)")
        }
    }

    func testDemoScheduleWeekFilter() {
        // 教学周（1–18 周）里任意一周都应有课，翻过去不会看到空白页
        for week in 1...18 {
            XCTAssertFalse(DemoSchedule.courses(inWeek: week).isEmpty, "第 \(week) 周无课")
        }
        // 第 19–20 周属期末周，最长的课也只到 18 周，应为空
        XCTAssertTrue(DemoSchedule.courses(inWeek: 19).isEmpty)
        // 只出现在 12 周内的课，第 13 周不应再出现
        XCTAssertFalse(DemoSchedule.courses(inWeek: 13).map(\.name).contains("工程制图"))
    }

    func testDemoScheduleCurrentWeekInRange() {
        let w = DemoSchedule.currentWeek()
        XCTAssertGreaterThanOrEqual(w, 1)
        XCTAssertLessThanOrEqual(w, DemoSchedule.weekCount)
    }

    func testDemoScheduleWeekStartIsMonday() {
        for week in [1, 5, 16] {
            let start = DemoSchedule.weekStart(of: week)
            // Swift weekday: 1=周日, 2=周一
            XCTAssertEqual(CampusCalendar.calendar.component(.weekday, from: start), 2,
                           "第 \(week) 周起点不是周一")
        }
    }

    func testDemoScheduleCoursesHaveDistinctStableKeys() {
        let keys = DemoSchedule.courses.map(\.stableKey)
        XCTAssertEqual(keys.count, Set(keys).count, "存在 stableKey 冲突的课程格子")
    }
}

/// 测试便捷构造：把 total 全部塞到 thought，便于按总分测等级线。
/// extension 必须放在文件作用域，不能嵌套在 XCTestCase 里。
private extension ErkeCredits {
    init(total: Double) {
        self.init(thought: total, work: 0, volunteer: 0, sports: 0, skill: 0, other: 0)
    }
}
