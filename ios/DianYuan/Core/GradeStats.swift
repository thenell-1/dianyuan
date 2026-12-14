import Foundation

/// 成绩统计与筛选口径。
///
/// 指标统一按「学分加权」，与 Android 端 `Academics.kt` 的 averageGpa / weightedScore 同口径；
/// 等级制成绩在解析阶段已折算为分数，所以这里统一用 60 分作为及格线。
enum GradeStats {

    static let passLine: Double = 60

    /// 加权绩点：Σ(gpa × 学分) / Σ学分
    static func averageGpa(_ rows: [GradeEntry]) -> Double {
        let total = credits(rows)
        guard total > 0 else { return 0 }
        return rows.reduce(0) { $0 + $1.gpa * max($1.credits, 0) } / total
    }

    /// 加权均分：Σ(分数 × 学分) / Σ学分
    static func weightedScore(_ rows: [GradeEntry]) -> Double {
        let total = credits(rows)
        guard total > 0 else { return 0 }
        return rows.reduce(0) { $0 + $1.score * max($1.credits, 0) } / total
    }

    /// 总学分（负学分视为 0，避免脏数据把统计拉偏）
    static func credits(_ rows: [GradeEntry]) -> Double {
        rows.reduce(0) { $0 + max($1.credits, 0) }
    }

    static func isFailed(_ entry: GradeEntry) -> Bool { entry.score < passLine }

    static func failedCount(_ rows: [GradeEntry]) -> Int {
        rows.reduce(0) { $0 + (isFailed($1) ? 1 : 0) }
    }

    static func passedCount(_ rows: [GradeEntry]) -> Int {
        rows.count - failedCount(rows)
    }

    /// 关键字 + 只看不及格，两者叠加；关键字忽略大小写，匹配课程名与课程类型
    static func filter(_ rows: [GradeEntry], query: String = "", onlyFailed: Bool = false) -> [GradeEntry] {
        let keyword = query.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        return rows.filter { entry in
            if onlyFailed && !isFailed(entry) { return false }
            guard !keyword.isEmpty else { return true }
            return entry.course.lowercased().contains(keyword)
                || entry.type.lowercased().contains(keyword)
        }
    }

    /// 按学期倒序分组：最新学期在最前
    static func grouped(_ data: TranscriptData?) -> [SemesterGroup] {
        guard let data else { return [] }
        return data.semesters
            .sorted { $0.spec.rank > $1.spec.rank }
            .map { SemesterGroup(spec: $0.spec, courses: $0.courses) }
    }
}

/// 一个学期的成绩分组（列表渲染单元）
struct SemesterGroup: Identifiable, Equatable {
    let spec: TermSpec
    let courses: [GradeEntry]

    var id: Int { spec.rank }
}
