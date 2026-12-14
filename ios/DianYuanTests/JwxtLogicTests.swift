import XCTest
@testable import DianYuan

/// 阶段 D 抓取层纯逻辑测试：只覆盖 payload 解析（不依赖网络与 WebKit）。
final class JwxtLogicTests: XCTestCase {

    // MARK: - 课表 payload 构造

    private func entry(
        _ name: String,
        teacher: String = "李明",
        room: String = "公共4-804",
        day: Int = 1,
        start: Int = 1,
        end: Int = 2,
        weeks: String = "1-16",
        parity: Int = 0
    ) -> String {
        """
        {"name":"\(name)","teacher":"\(teacher)","room":"\(room)","day":\(day),\
        "startNode":\(start),"endNode":\(end),"weeks":"\(weeks)","parity":\(parity)}
        """
    }

    private func timetablePayload(
        _ courses: [String],
        semester: String = "2025-2026-1",
        maxWeek: Int = 18,
        remarks: String = ""
    ) -> String {
        """
        {"status":"ready","semester":"\(semester)","maxWeek":\(maxWeek),\
        "remarks":"\(remarks)","courses":[\(courses.joined(separator: ","))]}
        """
    }

    // MARK: - 课表解析

    func testStatusDetection() {
        XCTAssertEqual(DongdianSemesterParser.status(timetablePayload([entry("高等数学")])), "ready")
        XCTAssertEqual(DongdianSemesterParser.status(#"{"status":"login"}"#), "login")
        XCTAssertNil(DongdianSemesterParser.status(#"{"messages":"不是课表"}"#))
        XCTAssertNil(DongdianSemesterParser.status("不是 JSON"))
    }

    func testParseBasicCourseFields() throws {
        let payload = timetablePayload([
            entry("高等数学", teacher: "李明", room: "公共4-804", day: 3, start: 3, end: 4, weeks: "1-8,10-16"),
        ])
        let semester = try DongdianSemesterParser.parse(payload)

        XCTAssertEqual(semester.term, TermSpec(xnm: 2025, term: 1))
        XCTAssertEqual(semester.courses.count, 1)
        XCTAssertEqual(semester.maxWeek, 18)

        let course = try XCTUnwrap(semester.courses.first)
        XCTAssertEqual(course.name, "高等数学")
        XCTAssertEqual(course.place, "公共4-804")
        XCTAssertEqual(course.teacher, "李明")
        XCTAssertEqual(course.dayOfWeek, 3)
        XCTAssertEqual(course.startPeriod, 3)
        XCTAssertEqual(course.endPeriod, 4)
        XCTAssertEqual(course.weeks, [1, 2, 3, 4, 5, 6, 7, 8, 10, 11, 12, 13, 14, 15, 16])
        XCTAssertEqual(course.weeksText, "1-8,10-16周")
        XCTAssertTrue(course.coversWeek(16))
        XCTAssertFalse(course.coversWeek(9))
    }

    func testMaxWeekUsesCourseWhenLonger() throws {
        let payload = timetablePayload([entry("体育", weeks: "1-20")], maxWeek: 16)
        let semester = try DongdianSemesterParser.parse(payload)
        XCTAssertEqual(semester.maxWeek, 20)
    }

    func testParitySuffixAndWeeksText() throws {
        // 单周课：JS 侧已把周次展开成数字列表，parity=1 参与身份校验
        let payload = timetablePayload([entry("单片机原理", weeks: "1,3,5,7", parity: 1)])
        let semester = try DongdianSemesterParser.parse(payload)
        let course = try XCTUnwrap(semester.courses.first)
        XCTAssertEqual(course.weeks, [1, 3, 5, 7])
        XCTAssertEqual(course.weeksText, "1,3,5,7周（单周）")
    }

    func testDuplicateCoursesAreMerged() throws {
        // weeksText 不参与去重：同一门课的重复条目只保留一条
        let payload = timetablePayload([
            entry("大学英语", weeks: "1-16"),
            entry("大学英语", weeks: "1-16"),
        ])
        let semester = try DongdianSemesterParser.parse(payload)
        XCTAssertEqual(semester.courses.count, 1)
    }

    func testSameCourseDifferentWeeksKeptSeparately() throws {
        let payload = timetablePayload([
            entry("电路分析", weeks: "1-8"),
            entry("电路分析", weeks: "10-16"),
        ])
        let semester = try DongdianSemesterParser.parse(payload)
        XCTAssertEqual(semester.courses.count, 2)
    }

    func testBadSemesterThrows() {
        let payload = timetablePayload([entry("高等数学")], semester: "2025-2027-1")
        XCTAssertThrowsError(try DongdianSemesterParser.parse(payload))
    }

    func testBadDayThrows() {
        let payload = timetablePayload([entry("高等数学", day: 0)])
        XCTAssertThrowsError(try DongdianSemesterParser.parse(payload))
    }

    func testBadWeeksThrows() {
        let payload = timetablePayload([entry("高等数学", weeks: "三十周")])
        XCTAssertThrowsError(try DongdianSemesterParser.parse(payload))
    }

    func testNotReadyStatusThrows() {
        XCTAssertThrowsError(try DongdianSemesterParser.parse(#"{"status":"login","semester":"","maxWeek":0,"remarks":"","courses":[]}"#))
    }

    // MARK: - 成绩 payload 构造

    private func gradeItem(
        _ course: String,
        score: String,
        credits: String = "3",
        gpa: String = "",
        type: String = "必修",
        regular: String = "",
        exam: String = "",
        semester: String = "2025-2026-1"
    ) -> String {
        """
        {"course":"\(course)","rawScore":"\(score)","credits":"\(credits)","gpa":"\(gpa)",\
        "type":"\(type)","regular":"\(regular)","finalExam":"\(exam)","semester":"\(semester)"}
        """
    }

    private func gradePayload(_ items: [String], status: String = "ready") -> String {
        """
        {"status":"\(status)","rows":\(items.count),"parsed":\(items.count),"dropped":0,\
        "items":[\(items.joined(separator: ","))]}
        """
    }

    // MARK: - 成绩解析

    func testGradeStatusAndStats() {
        let empty = #"{"status":"empty","rows":6,"parsed":0,"dropped":6}"#
        XCTAssertEqual(DongdianGradesParser.status(empty), "empty")
        XCTAssertEqual(DongdianGradesParser.stats(empty), DongdianGradesParser.ExtractStats(rows: 6, parsed: 0, dropped: 6))
        XCTAssertEqual(DongdianGradesParser.status(#"{"status":"login"}"#), "login")
        XCTAssertEqual(DongdianGradesParser.status("垃圾数据"), "error")
    }

    func testGradeParseNumericScore() throws {
        let payload = gradePayload([
            gradeItem("6666GB21 Linux操作系统应用", score: "88", credits: "3", regular: "90", exam: "86"),
        ])
        let term = TermSpec(xnm: 2025, term: 1)
        let data = try XCTUnwrap(DongdianGradesParser.parse(payload, fallbackTerm: term))

        XCTAssertEqual(data.totalCourses, 1)
        let course = try XCTUnwrap(data.semesters.first?.courses.first)
        XCTAssertEqual(course.course, "Linux操作系统应用")   // 课程代码已剥掉
        XCTAssertEqual(course.score, 88, accuracy: 0.001)
        XCTAssertEqual(course.credits, 3, accuracy: 0.001)
        XCTAssertEqual(course.gpa, 3.8, accuracy: 0.001)    // 无绩点时按 (88-50)/10 估算
        XCTAssertEqual(course.courseworkScore ?? 0, 90, accuracy: 0.001)
        XCTAssertEqual(course.finalScore ?? 0, 86, accuracy: 0.001)
    }

    func testGradeParseLetterGrades() throws {
        let payload = gradePayload([
            gradeItem("体育", score: "优"),
            gradeItem("形势与政策", score: "合格"),
            gradeItem("高等数学", score: "不合格"),
        ])
        let data = try XCTUnwrap(DongdianGradesParser.parse(payload, fallbackTerm: TermSpec(xnm: 2025, term: 1)))
        let scores = Dictionary(uniqueKeysWithValues: data.semesters[0].courses.map { ($0.course, $0.score) })
        XCTAssertEqual(scores["体育"] ?? 0, 95, accuracy: 0.001)
        XCTAssertEqual(scores["形势与政策"] ?? 0, 65, accuracy: 0.001)
        XCTAssertEqual(scores["高等数学"] ?? 0, 45, accuracy: 0.001)
    }

    func testGradeGroupsAndSortsSemesters() throws {
        let payload = gradePayload([
            gradeItem("大学英语", score: "90", semester: "2024-2025-2"),
            gradeItem("高等数学", score: "85", semester: "2024-2025-1"),
            gradeItem("线性代数", score: "78", semester: "2024-2025-1"),
        ])
        let data = try XCTUnwrap(DongdianGradesParser.parse(payload, fallbackTerm: TermSpec(xnm: 2025, term: 1)))
        XCTAssertEqual(data.semesters.count, 2)
        XCTAssertEqual(data.semesters[0].spec, TermSpec(xnm: 2024, term: 1))
        XCTAssertEqual(data.semesters[0].courses.count, 2)
        XCTAssertEqual(data.semesters[1].spec, TermSpec(xnm: 2024, term: 2))
    }

    func testGradeFallsBackToTermWhenSemesterMissing() throws {
        let payload = gradePayload([gradeItem("大学体育", score: "80", semester: "")])
        let fallback = TermSpec(xnm: 2025, term: 2)
        let data = try XCTUnwrap(DongdianGradesParser.parse(payload, fallbackTerm: fallback))
        XCTAssertEqual(data.semesters.first?.spec, fallback)
    }

    func testGradeEmptyPayloadReturnsNil() {
        XCTAssertNil(DongdianGradesParser.parse(#"{"status":"login"}"#, fallbackTerm: TermSpec(xnm: 2025, term: 1)))
        XCTAssertNil(DongdianGradesParser.parse(#"{"status":"ready","items":[]}"#, fallbackTerm: TermSpec(xnm: 2025, term: 1)))
        // 成绩列无法识别：课程名或分数缺失的行全部被丢弃
        let dropped = gradePayload([gradeItem("高等数学", score: "")])
        XCTAssertNil(DongdianGradesParser.parse(dropped, fallbackTerm: TermSpec(xnm: 2025, term: 1)))
    }
}
