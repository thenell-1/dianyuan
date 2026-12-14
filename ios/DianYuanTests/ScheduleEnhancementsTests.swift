import XCTest
@testable import DianYuan

/// 课表增强三件套单测：自定义课程 / 临时调课 / 课程笔记
final class ScheduleEnhancementsTests: XCTestCase {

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

    // MARK: - 自定义课程

    func testCustomCourseWeeksExpansion() {
        let all = CustomCourse(
            name: "班会", place: "B201", teacher: "辅导员",
            dayOfWeek: 3, startPeriod: 5, endPeriod: 6,
            startWeek: 1, endWeek: 6
        )
        let allBlock = all.toCourseBlock()
        XCTAssertEqual(allBlock.weeks, [1, 2, 3, 4, 5, 6])
        XCTAssertTrue(allBlock.coversWeek(4))
        XCTAssertFalse(allBlock.coversWeek(7))

        var odd = all
        odd.oddOnly = true
        XCTAssertEqual(odd.toCourseBlock().weeks, [1, 3, 5])

        var even = all
        even.evenOnly = true
        XCTAssertEqual(even.toCourseBlock().weeks, [2, 4, 6])
    }

    func testCustomCourseStoreCrud() {
        let filename = "test_custom_courses_\(UUID().uuidString).json"
        defer { AppStorage.removeFile(filename: filename) }

        let store = CustomCourseStore(filename: filename)
        XCTAssertTrue(store.courses.isEmpty)

        let first = CustomCourse(
            name: "班会", place: "", teacher: "",
            dayOfWeek: 1, startPeriod: 1, endPeriod: 1,
            startWeek: 1, endWeek: 16
        )
        store.add(first)
        XCTAssertEqual(store.courses.count, 1)

        var edited = first
        edited.name = "主题班会"
        store.update(at: 0, with: edited)
        XCTAssertEqual(store.courses[0].name, "主题班会")

        // 重新加载应从文件恢复
        let reloaded = CustomCourseStore(filename: filename)
        XCTAssertEqual(reloaded.courses.count, 1)
        XCTAssertEqual(reloaded.courses[0].name, "主题班会")

        store.remove(at: 0)
        XCTAssertTrue(store.courses.isEmpty)
    }

    // MARK: - 临时调课合并

    func testMergeCancelRemovesCourseOnlyInThatWeek() {
        let course = block("高等数学")
        let adjusted = AdjustmentMerge.apply(
            courses: [course],
            week: 2,
            adjustments: [.cancel(stableKey: course.stableKey, week: 2)]
        )
        XCTAssertTrue(adjusted.isEmpty)

        let otherWeek = AdjustmentMerge.apply(
            courses: [course],
            week: 3,
            adjustments: [.cancel(stableKey: course.stableKey, week: 2)]
        )
        XCTAssertEqual(otherWeek.count, 1)
    }

    func testMergeMoveReplacesTimeAndPlace() {
        let course = block("高等数学")
        let adjustments: [ScheduleAdjustment] = [
            .move(stableKey: course.stableKey, week: 2, newDay: 4, newStartPeriod: 3, newEndPeriod: 4, newPlace: "B303")
        ]
        let adjusted = AdjustmentMerge.apply(courses: [course], week: 2, adjustments: adjustments)
        XCTAssertEqual(adjusted.count, 1)
        let moved = adjusted[0]
        XCTAssertEqual(moved.dayOfWeek, 4)
        XCTAssertEqual(moved.startPeriod, 3)
        XCTAssertEqual(moved.endPeriod, 4)
        XCTAssertEqual(moved.place, "B303")
        XCTAssertEqual(moved.weeks, [2])
        XCTAssertTrue(moved.weeksText.hasPrefix("临时调课"))

        // 原教室留空时沿用原值
        let keepPlace = AdjustmentMerge.apply(
            courses: [course],
            week: 2,
            adjustments: [.move(stableKey: course.stableKey, week: 2, newDay: 2, newStartPeriod: 1, newEndPeriod: 2)]
        )
        XCTAssertEqual(keepPlace[0].place, course.place)
    }

    func testMergeAddExtraAppendsOnce() {
        let course = block("高等数学")
        let adjustments: [ScheduleAdjustment] = [
            .addExtra(week: 2, name: "安全讲座", place: "报告厅", teacher: "", dayOfWeek: 5, startPeriod: 7, endPeriod: 8)
        ]
        let adjusted = AdjustmentMerge.apply(courses: [course], week: 2, adjustments: adjustments)
        XCTAssertEqual(adjusted.count, 2)
        let extra = adjusted[1]
        XCTAssertEqual(extra.name, "安全讲座")
        XCTAssertEqual(extra.place, "报告厅")
        XCTAssertEqual(extra.weeks, [2])
        XCTAssertEqual(extra.weeksText, "临时课（第2周）")
        XCTAssertEqual(extra.className, "tmp_adj_2_5")

        // 其他周不追加
        XCTAssertEqual(
            AdjustmentMerge.apply(courses: [course], week: 3, adjustments: adjustments).count,
            1
        )
    }

    // MARK: - 调课匹配

    func testAdjustmentMatch() {
        let course = block("高等数学")
        let week = 2

        XCTAssertTrue(CourseAdjustmentMatch.matches(
            .cancel(stableKey: course.stableKey, week: week), course: course, week: week
        ))
        XCTAssertFalse(CourseAdjustmentMatch.matches(
            .cancel(stableKey: course.stableKey, week: 3), course: course, week: week
        ))

        let move = ScheduleAdjustment.move(
            stableKey: course.stableKey, week: week,
            newDay: 4, newStartPeriod: 3, newEndPeriod: 4
        )
        XCTAssertTrue(CourseAdjustmentMatch.matches(move, course: course, week: week))

        // 调课后的临时课程块也能通过「临时调课」前缀 + 新时间匹配
        let movedBlock = move.toCourseBlock(original: course)
        XCTAssertTrue(CourseAdjustmentMatch.matches(move, course: movedBlock, week: week))

        let extra = ScheduleAdjustment.addExtra(
            week: week, name: "安全讲座", place: "", teacher: "",
            dayOfWeek: 5, startPeriod: 7, endPeriod: 8
        )
        let extraBlock = CourseBlock(
            name: "安全讲座", place: "", teacher: "", campus: "",
            dayOfWeek: 5, startPeriod: 7, endPeriod: 8,
            weeks: [week], weeksText: "临时课（第2周）", className: "tmp_adj_2_5"
        )
        XCTAssertTrue(CourseAdjustmentMatch.matches(extra, course: extraBlock, week: week))
        XCTAssertFalse(CourseAdjustmentMatch.matches(extra, course: course, week: week))

        let list: [ScheduleAdjustment] = [
            move,
            .cancel(stableKey: course.stableKey, week: 3),
            extra,
        ]
        XCTAssertEqual(CourseAdjustmentMatch.matching(list, course: course, week: week), [move])
    }

    func testAdjustmentStoreAddRemove() {
        let filename = "test_adjustments_\(UUID().uuidString).json"
        defer { AppStorage.removeFile(filename: filename) }

        let store = AdjustmentStore(filename: filename)
        let adj = ScheduleAdjustment.cancel(stableKey: "k", week: 1)
        store.add(adj)
        XCTAssertEqual(store.forWeek(1).count, 1)
        XCTAssertEqual(store.forWeek(2).count, 0)

        let reloaded = AdjustmentStore(filename: filename)
        XCTAssertEqual(reloaded.adjustments, [adj])

        store.remove(adj)
        XCTAssertTrue(store.adjustments.isEmpty)
    }

    // MARK: - 文案

    func testAdjustmentDescriptions() {
        XCTAssertEqual(
            adjustmentDesc(.cancel(stableKey: "k", week: 3)),
            "第3周停课"
        )
        XCTAssertEqual(
            adjustmentDesc(.move(stableKey: "k", week: 3, newDay: 4, newStartPeriod: 1, newEndPeriod: 2, newPlace: "B303")),
            "第3周调至 周四 1-2节 · B303"
        )
        XCTAssertEqual(
            adjustmentDesc(.move(stableKey: "k", week: 3, newDay: 4, newStartPeriod: 1, newEndPeriod: 1)),
            "第3周调至 周四 第1节"
        )
        XCTAssertEqual(
            adjustmentDesc(.addExtra(week: 3, name: "班会", place: "B201", teacher: "", dayOfWeek: 5, startPeriod: 5, endPeriod: 6)),
            "第3周加临时课「班会」 周五 5-6节 · B201"
        )
    }

    func testPeriodAndWeekdayText() {
        XCTAssertEqual(weekdayName(1), "周一")
        XCTAssertEqual(weekdayName(7), "周日")
        XCTAssertEqual(weekdayName(0), "周—")
        XCTAssertEqual(weekdayName(8), "周—")
        XCTAssertEqual(periodSpanText(3, 4), "3-4节")
        XCTAssertEqual(periodSpanText(3, 3), "第3节")
        XCTAssertEqual(periodSpanText(4, 3), "第4节")
    }

    func testRemindFormatAndQuickRemind() {
        let calendar = Calendar.current
        var comps = DateComponents()
        comps.year = 2026
        comps.month = 3
        comps.day = 5
        comps.hour = 9
        comps.minute = 5
        let date = calendar.date(from: comps)!
        let millis = Int64(date.timeIntervalSince1970 * 1000)
        XCTAssertEqual(formatRemind(millis), "3/5 09:05")

        for index in 0..<4 {
            let value = quickRemind(index, now: date)
            // 快捷时间必须是未来时间
            XCTAssertGreaterThan(value, millis)
        }
        XCTAssertEqual(quickRemindLabel(0), "今晚 20:00")
        XCTAssertEqual(quickRemindLabel(1), "明天 8:00")
        XCTAssertEqual(quickRemindLabel(2), "后天 8:00")
        XCTAssertEqual(quickRemindLabel(3), "本周末")

        // 明天 8:00 的时间分量正确
        let tomorrow = Date(timeIntervalSince1970: Double(quickRemind(1, now: date)) / 1000)
        let tc = calendar.dateComponents([.hour, .minute], from: tomorrow)
        XCTAssertEqual(tc.hour, 8)
        XCTAssertEqual(tc.minute, 0)
    }

    // MARK: - 课程笔记

    func testNoteSortingRules() {
        let pendingSoon = CourseNote(
            id: "a", course: "高数", kind: .homework, content: "交作业",
            remindAt: 2000, done: false, updatedAt: 10
        )
        let pendingLater = CourseNote(
            id: "b", course: "高数", kind: .note, content: "整理笔记",
            remindAt: 3000, done: false, updatedAt: 20
        )
        let noRemind = CourseNote(
            id: "c", course: "高数", kind: .point, content: "考点",
            remindAt: nil, done: false, updatedAt: 30
        )
        let doneSoon = CourseNote(
            id: "d", course: "高数", kind: .homework, content: "已完成",
            remindAt: 1000, done: true, updatedAt: 40
        )
        let sorted = CourseNoteStore.sorted([doneSoon, noRemind, pendingLater, pendingSoon])
        // 未完成且有提醒（按提醒时间升序）→ 其余（有提醒的按时间升序，无提醒的排最后）
        XCTAssertEqual(sorted.map { $0.id }, ["a", "b", "d", "c"])

        // 无提醒时按更新时间倒序
        let older = CourseNote(id: "e", course: "线代", kind: .note, content: "旧", remindAt: nil, done: false, updatedAt: 5)
        let newer = CourseNote(id: "f", course: "线代", kind: .note, content: "新", remindAt: nil, done: false, updatedAt: 50)
        let sortedNoRemind = CourseNoteStore.sorted([older, newer])
        XCTAssertEqual(sortedNoRemind.map { $0.id }, ["f", "e"])
    }

    func testNoteStoreCrudAndPersistence() {
        let filename = "test_course_notes_\(UUID().uuidString).json"
        defer { AppStorage.removeFile(filename: filename) }

        let store = CourseNoteStore(filename: filename)
        let note = CourseNote(
            id: "n1", course: "高数", kind: .homework, content: "第三章习题",
            images: [], remindAt: 5000, remindText: "自定义", done: false,
            createdAt: 100, updatedAt: 100
        )
        store.upsert(note)
        XCTAssertEqual(store.notes.count, 1)
        XCTAssertEqual(store.note(id: "n1")?.content, "第三章习题")
        XCTAssertEqual(store.notes(forCourse: "高数").count, 1)
        XCTAssertEqual(store.notes(forCourse: "英语").count, 0)

        // 更新不新增
        var edited = note
        edited.content = "第三章习题 1-5"
        store.upsert(edited)
        XCTAssertEqual(store.notes.count, 1)
        XCTAssertEqual(store.note(id: "n1")?.content, "第三章习题 1-5")

        // 勾选完成
        store.setDone(id: "n1", done: true, now: 999)
        XCTAssertEqual(store.note(id: "n1")?.done, true)
        XCTAssertEqual(store.note(id: "n1")?.updatedAt, 999)

        // 重新加载验证持久化
        let reloaded = CourseNoteStore(filename: filename)
        XCTAssertEqual(reloaded.notes.count, 1)
        XCTAssertEqual(reloaded.notes[0].done, true)

        store.delete(id: "n1")
        XCTAssertTrue(store.notes.isEmpty)
    }

    // MARK: - 调课编码兼容

    func testAdjustmentCodableRoundTrip() throws {
        let list: [ScheduleAdjustment] = [
            .cancel(stableKey: "k", week: 1),
            .move(stableKey: "k", week: 2, newDay: 3, newStartPeriod: 4, newEndPeriod: 5, newPlace: "C404"),
            .addExtra(week: 3, name: "班会", place: "B201", teacher: "辅导员", dayOfWeek: 6, startPeriod: 7, endPeriod: 8),
        ]
        let data = try JSONEncoder().encode(list)
        let decoded = try JSONDecoder().decode([ScheduleAdjustment].self, from: data)
        XCTAssertEqual(decoded, list)

        // type 鉴别符与 Android 多态类名一致
        let text = String(data: data, encoding: .utf8) ?? ""
        XCTAssertTrue(text.contains("\"Cancel\""))
        XCTAssertTrue(text.contains("\"Move\""))
        XCTAssertTrue(text.contains("\"AddExtra\""))
    }
}
