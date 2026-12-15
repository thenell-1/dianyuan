import XCTest
@testable import DianYuan

/// 课表分享 JSON 单测：编解码、校验、导入落库口径
final class ScheduleShareTests: XCTestCase {

    private let monday = CampusCalendar.date(year: 2026, month: 3, day: 2)

    private func block(
        _ name: String,
        day: Int = 1,
        start: Int = 1,
        end: Int = 2,
        weeks: [Int] = [1, 2, 3],
        place: String = "教学楼 A101",
        teacher: String = "张老师",
        className: String = "电气2301"
    ) -> CourseBlock {
        CourseBlock(
            name: name, place: place, teacher: teacher, campus: "",
            dayOfWeek: day, startPeriod: start, endPeriod: end,
            weeks: weeks, weeksText: "", className: className
        )
    }

    // MARK: - 编解码

    func testEncodeDecodeRoundTrip() throws {
        let courses = [
            block("高等数学", day: 1, start: 1, end: 2, weeks: [1, 2, 3]),
            block("大学英语", day: 3, start: 5, end: 6, weeks: [2, 4], place: "B202", teacher: "李老师"),
        ]
        let shared = ScheduleShareCodec.from(monday: monday, courses: courses)
        let text = try ScheduleShareCodec.encode(shared)

        XCTAssertTrue(text.hasPrefix("{"))
        let decoded = try ScheduleShareCodec.decode(text)
        XCTAssertEqual(decoded.format, SharedSchedule.FORMAT)
        XCTAssertEqual(decoded.version, SharedSchedule.VERSION)
        XCTAssertEqual(decoded.monday, "2026-03-02")
        XCTAssertEqual(decoded.courses.count, 2)
        XCTAssertEqual(decoded.courses[0].name, "高等数学")
        XCTAssertEqual(decoded.courses[0].weeks, [1, 2, 3])
        XCTAssertEqual(decoded.courses[1].place, "B202")
        XCTAssertEqual(decoded.courses[1].teacher, "李老师")
    }

    func testFromDeduplicatesSameSlot() throws {
        let courses = [block("高等数学"), block("高等数学"), block("大学英语", day: 2)]
        let shared = ScheduleShareCodec.from(monday: monday, courses: courses)
        XCTAssertEqual(shared.courses.count, 2)
    }

    func testDecodeIgnoresUnknownKeys() throws {
        let text = """
        {"format":"gxdlxy-timetable-share","version":1,"monday":"2026-03-02","extra":1,\
        "courses":[{"name":"高等数学","dayOfWeek":1,"startPeriod":1,"endPeriod":2,\
        "weeks":[1,2],"place":"A101","teacher":"张老师","campus":"","foo":"bar"}]}
        """
        let data = try ScheduleShareCodec.decode(text)
        XCTAssertEqual(data.courses.count, 1)
        XCTAssertEqual(data.courses[0].name, "高等数学")
    }

    // MARK: - 非法输入

    func testDecodeRejectsLegacyToken() {
        let messages = ["电院口令 DDKB1:abc", "DDKB1:abc", "东电课表口令 DDKB1:abc"]
        for text in messages {
            XCTAssertThrowsError(try ScheduleShareCodec.decode(text)) { error in
                XCTAssertEqual((error as? LocalizedError)?.errorDescription,
                               "旧版口令导入暂不支持，请使用标准 JSON 课表文件")
            }
        }
    }

    func testDecodeRejectsPlainText() {
        XCTAssertThrowsError(try ScheduleShareCodec.decode("hello world")) { error in
            XCTAssertEqual((error as? LocalizedError)?.errorDescription, "不是课表 JSON")
        }
    }

    func testDecodeRejectsUnknownFormat() throws {
        var data = ScheduleShareCodec.from(monday: monday, courses: [block("高等数学")])
        data.format = "other-app-schedule"
        let text = String(data: try JSONEncoder().encode(data), encoding: .utf8) ?? ""
        XCTAssertThrowsError(try ScheduleShareCodec.decode(text)) { error in
            XCTAssertEqual((error as? LocalizedError)?.errorDescription, "不是电院课表分享文件")
        }
    }

    func testDecodeRejectsUnknownVersion() throws {
        var data = ScheduleShareCodec.from(monday: monday, courses: [block("高等数学")])
        data.version = 99
        let text = String(data: try JSONEncoder().encode(data), encoding: .utf8) ?? ""
        XCTAssertThrowsError(try ScheduleShareCodec.decode(text)) { error in
            XCTAssertEqual((error as? LocalizedError)?.errorDescription, "不支持的课表版本")
        }
    }

    func testDecodeRejectsNonMonday() throws {
        let data = SharedSchedule(
            monday: "2026-03-03",
            courses: [SharedCourse(name: "高等数学", dayOfWeek: 1, startPeriod: 1, endPeriod: 2, weeks: [1])]
        )
        let text = String(data: try JSONEncoder().encode(data), encoding: .utf8) ?? ""
        XCTAssertThrowsError(try ScheduleShareCodec.decode(text)) { error in
            XCTAssertEqual((error as? LocalizedError)?.errorDescription, "课表起始日不是周一")
        }
    }

    func testEncodeRejectsEmptyCourses() {
        let data = SharedSchedule(monday: "2026-03-02", courses: [])
        XCTAssertThrowsError(try ScheduleShareCodec.encode(data)) { error in
            XCTAssertEqual((error as? LocalizedError)?.errorDescription, "课程数量不在 1..400 范围内")
        }
    }

    func testEncodeRejectsInvalidCourseField() {
        var data = ScheduleShareCodec.from(monday: monday, courses: [block("高等数学")])
        data.courses[0].dayOfWeek = 9
        XCTAssertThrowsError(try ScheduleShareCodec.encode(data)) { error in
            XCTAssertEqual((error as? LocalizedError)?.errorDescription, "课程字段不合法")
        }
    }

    // MARK: - 导入落库

    func testToLocalScheduleKeepsClassNameAndMonday() {
        let previousCourse = block("高等数学")
        var previous = CachedSchedule(xnm: 2025, term: 2)
        previous.courses = [previousCourse]

        let shared = ScheduleShareCodec.from(
            monday: monday,
            courses: [
                block("高等数学", weeks: [1, 2, 4]),
                block("大学英语", day: 3, start: 5, end: 6, weeks: [1, 6]),
            ]
        )
        let local = toLocalSchedule(
            data: shared,
            term: TermSpec(xnm: 2026, term: 1),
            previous: previous
        )

        XCTAssertEqual(local.courses.count, 2)
        XCTAssertEqual(local.courses[0].className, "电气2301") // 同格子课程沿用原班级
        XCTAssertEqual(local.courses[1].className, "")
        XCTAssertEqual(local.firstWeekMonday, CampusCalendar.epochDay(monday))
        XCTAssertEqual(local.importedWeekCount, 6)
        XCTAssertTrue(local.courses[0].weeksText.contains("周"))
    }

    func testToLocalScheduleWithoutPrevious() {
        let shared = ScheduleShareCodec.from(monday: monday, courses: [block("高等数学", weeks: [1, 2, 3])])
        let local = toLocalSchedule(
            data: shared,
            term: TermSpec(xnm: 2026, term: 1),
            previous: nil
        )
        XCTAssertEqual(local.xnm, 2026)
        XCTAssertEqual(local.term, 1)
        XCTAssertEqual(local.courses.count, 1)
        XCTAssertEqual(local.importedWeekCount, 3)
        XCTAssertEqual(local.firstWeekMonday, CampusCalendar.epochDay(monday))
    }
}
