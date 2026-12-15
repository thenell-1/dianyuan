import XCTest
@testable import DianYuan

/// 待办模块单测：模型口径、分组、仓库读写、旧数据兼容
final class TodoTests: XCTestCase {

    private func millis(_ date: Date) -> Int64 {
        Int64(date.timeIntervalSince1970 * 1000)
    }

    private func todo(
        _ title: String,
        deadline: Date? = nil,
        end: Date? = nil,
        remind: Date? = nil,
        done: Bool = false,
        category: TodoCategory = .todo,
        createdAt: Int64 = 0
    ) -> CampusTodo {
        CampusTodo(
            title: title,
            category: category,
            deadlineMillis: deadline.map(millis),
            endTimeMillis: end.map(millis),
            remindAtMillis: remind.map(millis),
            done: done,
            createdAt: createdAt
        )
    }

    private var baseDate: Date {
        CampusCalendar.date(year: 2026, month: 3, day: 4) // 周三
    }

    // MARK: - 兼容与编解码

    func testLegacyJSONStillDecodes() throws {
        // 旧版本写入的字段集合（没有 endTimeMillis / remindAtMillis）
        let json = """
        [{"id":"old-1","title":"交作业","detail":"","category":"作业","location":"","done":false,"createdAt":100}]
        """
        let items = try JSONDecoder().decode([CampusTodo].self, from: Data(json.utf8))
        XCTAssertEqual(items.count, 1)
        XCTAssertEqual(items[0].title, "交作业")
        XCTAssertEqual(items[0].category, .homework)
        XCTAssertNil(items[0].deadlineMillis)
        XCTAssertNil(items[0].endTimeMillis)
        XCTAssertNil(items[0].remindAtMillis)
    }

    func testCodableRoundTrip() throws {
        let original = todo(
            "课程设计答辩",
            deadline: baseDate.addingTimeInterval(14 * 3600),
            end: baseDate.addingTimeInterval(16 * 3600),
            remind: baseDate.addingTimeInterval(13 * 3600),
            category: .exam,
            createdAt: 1000
        )
        let data = try JSONEncoder().encode(original)
        let decoded = try JSONDecoder().decode(CampusTodo.self, from: data)
        XCTAssertEqual(decoded, original)
    }

    // MARK: - 时间判定

    func testOverdueAndUrgent() {
        let now = millis(baseDate.addingTimeInterval(10 * 3600))

        let overdue = todo("已逾期", deadline: baseDate.addingTimeInterval(9 * 3600))
        XCTAssertTrue(overdue.isOverdue(nowMillis: now))
        XCTAssertFalse(overdue.isUrgent(nowMillis: now))

        let urgent = todo("马上截止", deadline: baseDate.addingTimeInterval(12 * 3600))
        XCTAssertTrue(urgent.isUrgent(nowMillis: now))
        XCTAssertFalse(urgent.isOverdue(nowMillis: now))

        let later = todo("以后再说", deadline: baseDate.addingTimeInterval(72 * 3600))
        XCTAssertFalse(later.isUrgent(nowMillis: now))
        XCTAssertFalse(later.isOverdue(nowMillis: now))

        let finished = todo("已做完", deadline: baseDate.addingTimeInterval(9 * 3600), done: true)
        XCTAssertFalse(finished.isOverdue(nowMillis: now))
        XCTAssertFalse(finished.isUrgent(nowMillis: now))

        let noDeadline = todo("随手记")
        XCTAssertFalse(noDeadline.isOverdue(nowMillis: now))
        XCTAssertFalse(noDeadline.isUrgent(nowMillis: now))
    }

    func testTimeRangeAndDeadlineText() {
        let start = baseDate.addingTimeInterval(14 * 3600 + 10 * 60)
        let end = start.addingTimeInterval(2 * 3600 + 20 * 60)
        let item = todo("答辩", deadline: start, end: end)
        XCTAssertEqual(item.timeRangeText(), "14:10–16:30")
        XCTAssertEqual(item.deadlineText(), "3月4日 14:10–16:30")
        XCTAssertEqual(item.effectiveEndMillis, millis(end))

        let single = todo("交作业", deadline: start)
        XCTAssertEqual(single.timeRangeText(), "14:10")

        let none = todo("随手记")
        XCTAssertEqual(none.timeRangeText(), "")
        XCTAssertEqual(none.deadlineText(), "未设截止时间")
        XCTAssertEqual(none.reminderText(), "")
    }

    func testCountdownText() {
        let now = millis(baseDate.addingTimeInterval(10 * 3600))
        XCTAssertEqual(todo("两天后", deadline: baseDate.addingTimeInterval(58 * 3600)).countdownText(nowMillis: now), "剩 2 天")
        XCTAssertEqual(todo("三小时后", deadline: baseDate.addingTimeInterval(13 * 3600)).countdownText(nowMillis: now), "剩 3 小时")
        XCTAssertEqual(todo("已逾期", deadline: baseDate.addingTimeInterval(7 * 3600)).countdownText(nowMillis: now), "已逾期 3 小时")
        XCTAssertEqual(todo("已做完", deadline: baseDate.addingTimeInterval(13 * 3600), done: true).countdownText(nowMillis: now), "")
        XCTAssertEqual(todo("随手记").countdownText(nowMillis: now), "")
    }

    // MARK: - 分组

    func testGroupingSections() {
        let now = baseDate.addingTimeInterval(10 * 3600)
        let items = [
            todo("今天下午", deadline: baseDate.addingTimeInterval(13 * 3600)),
            todo("昨天逾期", deadline: baseDate.addingTimeInterval(-10 * 3600)),
            todo("本周五", deadline: baseDate.addingTimeInterval(2 * 24 * 3600)),
            todo("下周之后", deadline: baseDate.addingTimeInterval(10 * 24 * 3600)),
            todo("没截止"),
            todo("已完成", deadline: baseDate.addingTimeInterval(13 * 3600), done: true),
        ]
        let sections = TodoGrouping.sections(items, now: now)
        XCTAssertEqual(sections.map { $0.id }, ["今天", "本周", "以后", "无截止时间", "已完成"])

        let today = sections[0].items.map { $0.title }
        XCTAssertEqual(today, ["昨天逾期", "今天下午"]) // 逾期优先，再按截止时间升序
        XCTAssertEqual(sections[1].items.map { $0.title }, ["本周五"])
        XCTAssertEqual(sections[2].items.map { $0.title }, ["下周之后"])
        XCTAssertEqual(sections[3].items.map { $0.title }, ["没截止"])
        XCTAssertEqual(sections[4].items.map { $0.title }, ["已完成"])
    }

    func testGroupingSkipsEmptySections() {
        let sections = TodoGrouping.sections([todo("只有一件", deadline: baseDate.addingTimeInterval(13 * 3600))],
                                             now: baseDate.addingTimeInterval(10 * 3600))
        XCTAssertEqual(sections.map { $0.id }, ["今天"])
        XCTAssertTrue(TodoGrouping.sections([]).isEmpty)
    }

    // MARK: - 仓库

    func testStoreCRUDAndPersistence() {
        let key = "test.todos.\(UUID().uuidString)"
        defer { UserDefaults.standard.removeObject(forKey: key) }

        let store = TodoStore(key: key)
        XCTAssertTrue(store.items.isEmpty)

        store.add(todo("写实验报告", deadline: baseDate.addingTimeInterval(13 * 3600)))
        XCTAssertEqual(store.items.count, 1)
        XCTAssertGreaterThan(store.items[0].createdAt, 0)
        XCTAssertEqual(store.pendingCount, 1)

        store.toggle(store.items[0].id)
        XCTAssertTrue(store.items[0].done)
        XCTAssertEqual(store.pendingCount, 0)

        var edited = store.items[0]
        edited.title = "写实验报告（修订）"
        edited.done = false
        store.update(edited)
        XCTAssertEqual(store.items[0].title, "写实验报告（修订）")
        XCTAssertFalse(store.items[0].done)

        store.setDone(store.items[0].id, done: true)
        XCTAssertTrue(store.items[0].done)

        // 重新加载应从 UserDefaults 恢复
        let reloaded = TodoStore(key: key)
        XCTAssertEqual(reloaded.items.count, 1)
        XCTAssertEqual(reloaded.items[0].title, "写实验报告（修订）")

        reloaded.remove(ids: [reloaded.items[0].id])
        XCTAssertTrue(reloaded.items.isEmpty)
    }
}
