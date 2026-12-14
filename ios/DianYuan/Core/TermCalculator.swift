import Foundation

/// 学年 + 学期序号（xnm：如 2025 表示 2025-2026 学年；term：1/2/3）
struct TermSpec: Codable, Equatable {
    let xnm: Int
    let term: Int

    /// 学术序，与学期结束所在的自然年无关
    var rank: Int { xnm * 3 + term }
    var label: String { "\(xnm)-\(xnm + 1)学年 第\(term)学期" }

    init(xnm: Int, term: Int) {
        self.xnm = xnm
        self.term = term
    }
}

/// 全校统一的日期环境：北京时间（Asia/Shanghai），对齐 Android 的 CampusZone。
enum CampusCalendar {
    static let calendar: Calendar = {
        var c = Calendar(identifier: .gregorian)
        c.timeZone = TimeZone(identifier: "Asia/Shanghai") ?? .current
        return c
    }()

    static func today() -> Date {
        calendar.startOfDay(for: Date())
    }

    static func date(year: Int, month: Int, day: Int) -> Date {
        calendar.date(from: DateComponents(year: year, month: month, day: day))
            ?? calendar.startOfDay(for: Date())
    }

    static func startOfDay(_ date: Date) -> Date {
        calendar.startOfDay(for: date)
    }

    static func daysBetween(_ a: Date, _ b: Date) -> Int {
        calendar.dateComponents([.day], from: startOfDay(a), to: startOfDay(b)).day ?? 0
    }

    /// 找到不早于 date 的第一个周一（对齐 Java TemporalAdjusters.nextOrSame(MONDAY)）
    static func nextOrSameMonday(after date: Date) -> Date {
        // Swift weekday: 1=Sun, 2=Mon, ..., 7=Sat
        let weekday = calendar.component(.weekday, from: date)
        let offset = (2 - weekday + 7) % 7
        return calendar.date(byAdding: .day, value: offset, to: date) ?? date
    }
}

enum TermCalculator {
    static func shouldReplaceLatest(existing: TermSpec?, incoming: TermSpec) -> Bool {
        existing == nil || incoming.rank >= existing!.rank
    }

    static func automaticTarget(calendar: TermSpec, cached: TermSpec?) -> TermSpec {
        if let cached, cached.rank > calendar.rank { return cached }
        return calendar
    }

    /// 按校历规则推断「当前」学期：
    /// 9月起秋季学期（当年学年第1学期）；3月起春季学期（上学年第2学期）；1–2月归上学年秋季。
    static func autoTerm(today: Date = CampusCalendar.today()) -> TermSpec {
        let month = CampusCalendar.calendar.component(.month, from: today)
        let year = CampusCalendar.calendar.component(.year, from: today)
        switch month {
        case 9...12: return TermSpec(xnm: year, term: 1)
        case 3...8: return TermSpec(xnm: year - 1, term: 2)
        default: return TermSpec(xnm: year - 1, term: 1)
        }
    }

    /// 学期起始日默认推算：第1学期=8月末的第一个周一；第2学期=2月末的第一个周一
    static func defaultTermStart(xnm: Int, term: Int) -> Date {
        let anchor: Date
        switch term {
        case 2: anchor = CampusCalendar.date(year: xnm + 1, month: 2, day: 23)
        case 3: anchor = CampusCalendar.date(year: xnm + 1, month: 6, day: 1)
        default: anchor = CampusCalendar.date(year: xnm, month: 8, day: 26)
        }
        return CampusCalendar.nextOrSameMonday(after: anchor)
    }

    /// 今天处于第几周（寒假等超出范围时夹取到 1..30）
    static func weekOf(termStart: Date, today: Date = CampusCalendar.today()) -> Int {
        let days = CampusCalendar.daysBetween(termStart, today)
        if days < 0 { return 1 }
        return days / 7 + 1
    }

    static func weekStart(termStart: Date, week: Int) -> Date {
        let offset = max((week - 1) * 7, 0)
        return CampusCalendar.calendar.date(byAdding: .day, value: offset, to: termStart) ?? termStart
    }

    /// 学年学期下拉可选项
    static func selectableTerms(center: TermSpec) -> [TermSpec] {
        var result: [TermSpec] = []
        for xnm in (center.xnm - 1)...(center.xnm + 1) {
            result.append(TermSpec(xnm: xnm, term: 1))
            result.append(TermSpec(xnm: xnm, term: 2))
        }
        return result
    }
}
