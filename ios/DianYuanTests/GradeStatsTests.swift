import XCTest
@testable import DianYuan

/// 成绩统计口径单测：加权绩点 / 加权均分 / 及格线 / 筛选 / 学期分组
final class GradeStatsTests: XCTestCase {

    private func entry(
        _ course: String,
        _ score: Double,
        _ gpa: Double,
        _ credits: Double,
        type: String = "必修"
    ) -> GradeEntry {
        GradeEntry(course: course, type: type, credits: credits, score: score, gpa: gpa)
    }

    // MARK: - 统计

    func testWeightedMetrics() {
        let rows = [entry("电力系统分析", 90, 4.0, 4), entry("电机学", 80, 3.0, 2)]
        XCTAssertEqual(GradeStats.averageGpa(rows), (4.0 * 4 + 3.0 * 2) / 6, accuracy: 1e-9)
        XCTAssertEqual(GradeStats.weightedScore(rows), (90 * 4 + 80 * 2) / 6, accuracy: 1e-9)
        XCTAssertEqual(GradeStats.credits(rows), 6, accuracy: 1e-9)
    }

    func testEmptyRowsGiveZero() {
        XCTAssertEqual(GradeStats.averageGpa([]), 0, accuracy: 1e-9)
        XCTAssertEqual(GradeStats.weightedScore([]), 0, accuracy: 1e-9)
        XCTAssertEqual(GradeStats.credits([]), 0, accuracy: 1e-9)
    }

    func testZeroCreditsDoesNotDivideByZero() {
        let rows = [entry("体育", 88, 3.8, 0)]
        XCTAssertEqual(GradeStats.averageGpa(rows), 0, accuracy: 1e-9)
        XCTAssertEqual(GradeStats.weightedScore(rows), 0, accuracy: 1e-9)
        XCTAssertEqual(GradeStats.credits(rows), 0, accuracy: 1e-9)
    }

    // MARK: - 及格线

    func testPassLineIs60() {
        let rows = [entry("A", 59.9, 0, 2), entry("B", 60, 1, 2), entry("C", 100, 4, 2)]
        XCTAssertTrue(GradeStats.isFailed(rows[0]))
        XCTAssertFalse(GradeStats.isFailed(rows[1]))
        XCTAssertEqual(GradeStats.failedCount(rows), 1)
        XCTAssertEqual(GradeStats.passedCount(rows), 2)
    }

    // MARK: - 筛选

    func testFilterCombinesQueryAndFailed() {
        let rows = [
            entry("高电压技术", 58, 0, 2.5, type: "专业选修"),
            entry("电路原理", 86, 3.5, 4, type: "专业必修"),
            entry("电工电子技术", 55, 0, 3, type: "必修"),
        ]
        XCTAssertEqual(GradeStats.filter(rows, onlyFailed: true).map(\.course), ["高电压技术", "电工电子技术"])
        XCTAssertEqual(GradeStats.filter(rows, query: "电路").map(\.course), ["电路原理"])
        // 关键字也能命中课程类型
        XCTAssertEqual(GradeStats.filter(rows, query: "选修").map(\.course), ["高电压技术"])
        // 两者叠加时取交集
        XCTAssertEqual(GradeStats.filter(rows, query: "电工", onlyFailed: true).map(\.course), ["电工电子技术"])
        // 空白关键字与中文以外的输入不应误伤
        XCTAssertEqual(GradeStats.filter(rows, query: "   ").count, 3)
        XCTAssertTrue(GradeStats.filter(rows, query: "zzz").isEmpty)
    }

    func testFilterIsCaseInsensitive() {
        let rows = [entry("PLC 控制技术", 82, 3.3, 2)]
        XCTAssertEqual(GradeStats.filter(rows, query: "plc").count, 1)
        XCTAssertEqual(GradeStats.filter(rows, query: "PLC").count, 1)
    }

    // MARK: - 分组

    func testGroupedLatestFirst() {
        let data = TranscriptData(fetchedAt: 0, semesters: [
            SemesterTranscript(xnm: 2024, term: 2, courses: [entry("A", 80, 3.0, 2)]),
            SemesterTranscript(xnm: 2025, term: 1, courses: [entry("B", 90, 4.0, 3)]),
            SemesterTranscript(xnm: 2024, term: 1, courses: [entry("C", 70, 2.0, 2)]),
        ])
        let specs = GradeStats.grouped(data).map(\.spec)
        XCTAssertEqual(specs.map { "\($0.xnm)-\($0.term)" }, ["2025-1", "2024-2", "2024-1"])
        XCTAssertNil(
            GradeStats.grouped(nil).first,
            "无缓存时不应产生分组"
        )
    }
}
