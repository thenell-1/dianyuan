import Foundation
import Combine

/// 待办分类。分类只影响图标与配色，不参与任何计算。
enum TodoCategory: String, Codable, CaseIterable, Identifiable {
    case todo = "待办"
    case homework = "作业"
    case exam = "考试"
    case activity = "活动"

    var id: String { rawValue }

    var symbol: String {
        switch self {
        case .todo:     return "checklist"
        case .homework: return "pencil.and.list.clipboard"
        case .exam:     return "doc.text.magnifyingglass"
        case .activity: return "flag"
        }
    }
}

/// 一条本地待办。全部存在本机，不联网、不涉及账号。
///
/// 时间口径与 Android 端一致：毫秒时间戳；`deadlineMillis` 是截止时刻（考试为开考时刻），
/// `endTimeMillis` 是可选结束时刻（考试段/活动时段），`remindAtMillis` 只记录提醒时间，不发送系统通知。
struct CampusTodo: Codable, Equatable, Identifiable {
    var id: String = UUID().uuidString
    var title: String
    var detail: String = ""
    var category: TodoCategory = .todo
    var location: String = ""
    /// 截止时间（毫秒时间戳）；nil 表示没有明确截止
    var deadlineMillis: Int64? = nil
    /// 结束时间（毫秒时间戳）；仅当不早于截止时间时生效
    var endTimeMillis: Int64? = nil
    /// 提醒时间（毫秒时间戳）；只做记录与展示，不发系统通知
    var remindAtMillis: Int64? = nil
    var done: Bool = false
    var createdAt: Int64 = 0

    /// 截止时间转成本地日期，便于按天分组与显示
    var deadlineDate: Date? {
        guard let deadlineMillis else { return nil }
        return Date(timeIntervalSince1970: Double(deadlineMillis) / 1000.0)
    }

    /// 实际结束时刻：显式结束时间优先，否则等于截止时间
    var effectiveEndMillis: Int64? {
        guard let deadlineMillis else { return nil }
        if let endTimeMillis, endTimeMillis > deadlineMillis { return endTimeMillis }
        return deadlineMillis
    }

    /// 已逾期：未完成且结束时刻已过
    func isOverdue(nowMillis: Int64 = CampusTodo.nowMillis) -> Bool {
        guard !done, let end = effectiveEndMillis else { return false }
        return end < nowMillis
    }

    /// 即将截止：未完成且 24 小时内到期
    func isUrgent(nowMillis: Int64 = CampusTodo.nowMillis) -> Bool {
        guard !done, let deadline = deadlineMillis, deadline >= nowMillis else { return false }
        return deadline - nowMillis <= Self.dayMillis
    }

    /// "14:00–16:00"；无截止时间返回空串
    func timeRangeText() -> String {
        guard let deadlineMillis else { return "" }
        let start = Self.timeFormatter.string(from: Date(timeIntervalSince1970: Double(deadlineMillis) / 1000.0))
        guard let end = effectiveEndMillis, end != deadlineMillis else { return start }
        let endText = Self.timeFormatter.string(from: Date(timeIntervalSince1970: Double(end) / 1000.0))
        return "\(start)–\(endText)"
    }

    /// "10月20日 14:00–16:00"；无截止时间返回"未设截止时间"
    func deadlineText() -> String {
        guard let date = deadlineDate else { return "未设截止时间" }
        let day = Self.dayFormatter.string(from: date)
        return "\(day) \(timeRangeText())"
    }

    /// 提醒文案；没设置提醒返回空串
    func reminderText() -> String {
        guard let remindAtMillis else { return "" }
        let date = Date(timeIntervalSince1970: Double(remindAtMillis) / 1000.0)
        return "提醒 " + Self.dayTimeFormatter.string(from: date)
    }

    /// 倒计时文案："剩 2 天" / "剩 3 小时" / "已逾期 1 天"；已完成或无截止时间返回空串
    func countdownText(nowMillis: Int64 = CampusTodo.nowMillis) -> String {
        guard !done, let target = effectiveEndMillis else { return "" }
        let diff = target - nowMillis
        if diff <= 0 {
            let overdue = -diff
            if overdue >= Self.dayMillis { return "已逾期 \(overdue / Self.dayMillis) 天" }
            if overdue >= Self.hourMillis { return "已逾期 \(overdue / Self.hourMillis) 小时" }
            return "已逾期"
        }
        if diff >= Self.dayMillis { return "剩 \(diff / Self.dayMillis) 天" }
        if diff >= Self.hourMillis { return "剩 \(diff / Self.hourMillis) 小时" }
        return "剩 \(max(diff / Self.minuteMillis, 1)) 分钟"
    }

    // MARK: 常量与格式器

    static var nowMillis: Int64 { Int64(Date().timeIntervalSince1970 * 1000) }

    static let minuteMillis: Int64 = 60_000
    static let hourMillis: Int64 = 3_600_000
    static let dayMillis: Int64 = 86_400_000

    private static let timeFormatter: DateFormatter = {
        let f = DateFormatter()
        f.locale = Locale(identifier: "zh_Hans_CN")
        f.dateFormat = "HH:mm"
        return f
    }()

    private static let dayFormatter: DateFormatter = {
        let f = DateFormatter()
        f.locale = Locale(identifier: "zh_Hans_CN")
        f.dateFormat = "M月d日"
        return f
    }()

    private static let dayTimeFormatter: DateFormatter = {
        let f = DateFormatter()
        f.locale = Locale(identifier: "zh_Hans_CN")
        f.dateFormat = "M月d日 HH:mm"
        return f
    }()
}

// MARK: - 分组

/// 待办列表分组：今天（含已逾期）、本周、以后、无截止时间、已完成。
struct TodoSection: Identifiable {
    let id: String
    let title: String
    let items: [CampusTodo]
}

enum TodoGrouping {

    /// 按时间把待办分成若干组；空组不返回
    static func sections(_ todos: [CampusTodo], now: Date = Date()) -> [TodoSection] {
        let calendar = CampusCalendar.calendar
        let today = calendar.startOfDay(for: now)
        let mondayOffset = (calendar.component(.weekday, from: now) + 5) % 7
        let weekStart = calendar.date(byAdding: .day, value: -mondayOffset, to: today) ?? today
        let weekEnd = calendar.date(byAdding: .day, value: 7, to: weekStart) ?? weekStart

        var todayItems: [CampusTodo] = []
        var weekItems: [CampusTodo] = []
        var laterItems: [CampusTodo] = []
        var noDeadlineItems: [CampusTodo] = []
        var doneItems: [CampusTodo] = []

        for todo in todos {
            if todo.done {
                doneItems.append(todo)
                continue
            }
            guard let date = todo.deadlineDate else {
                noDeadlineItems.append(todo)
                continue
            }
            if date < today {
                todayItems.append(todo)          // 已逾期归到「今天」，优先处理
            } else if calendar.isDate(date, inSameDayAs: today) {
                todayItems.append(todo)
            } else if date >= weekStart && date < weekEnd {
                weekItems.append(todo)
            } else {
                laterItems.append(todo)
            }
        }

        func byDeadline(_ list: [CampusTodo]) -> [CampusTodo] {
            list.sorted { a, b in
                switch (a.deadlineMillis, b.deadlineMillis) {
                case let (x?, y?): return x < y
                case (nil, _?):    return false
                case (_?, nil):    return true
                default:           return a.createdAt > b.createdAt
                }
            }
        }

        let groups: [(String, [CampusTodo])] = [
            ("今天", byDeadline(todayItems)),
            ("本周", byDeadline(weekItems)),
            ("以后", byDeadline(laterItems)),
            ("无截止时间", byDeadline(noDeadlineItems)),
            ("已完成", doneItems.sorted { $0.createdAt > $1.createdAt }),
        ]
        return groups
            .filter { !$0.1.isEmpty }
            .map { TodoSection(id: $0.0, title: $0.0, items: $0.1) }
    }
}

/// 待办仓库：内存发布 + UserDefaults 持久化。
final class TodoStore: ObservableObject {

    static let defaultKey = "dianyuan.todos"

    private let key: String

    @Published private(set) var items: [CampusTodo] = []

    init(key: String = TodoStore.defaultKey) {
        self.key = key
        items = AppStorage.load([CampusTodo].self, forKey: key) ?? []
    }

    /// 未完成在前、按截止时间升序；没有截止时间的排在同类末尾
    var sorted: [CampusTodo] {
        items.sorted { a, b in
            if a.done != b.done { return !a.done }
            switch (a.deadlineMillis, b.deadlineMillis) {
            case let (x?, y?): return x < y
            case (nil, _?):    return false
            case (_?, nil):    return true
            default:           return a.createdAt > b.createdAt
            }
        }
    }

    /// 未完成的待办，供「日程」页概览使用
    var pending: [CampusTodo] {
        sorted.filter { !$0.done }
    }

    var pendingCount: Int { items.filter { !$0.done }.count }

    func add(_ todo: CampusTodo) {
        var t = todo
        if t.createdAt == 0 {
            t.createdAt = Int64(Date().timeIntervalSince1970 * 1000)
        }
        items.append(t)
        persist()
    }

    /// 整体替换一条待办（编辑保存）
    func update(_ todo: CampusTodo) {
        guard let index = items.firstIndex(where: { $0.id == todo.id }) else { return }
        items[index] = todo
        persist()
    }

    func toggle(_ id: String) {
        guard let index = items.firstIndex(where: { $0.id == id }) else { return }
        items[index].done.toggle()
        persist()
    }

    func setDone(_ id: String, done: Bool) {
        guard let index = items.firstIndex(where: { $0.id == id }) else { return }
        items[index].done = done
        persist()
    }

    func remove(ids: Set<String>) {
        items.removeAll { ids.contains($0.id) }
        persist()
    }

    func remove(atOffsets offsets: IndexSet, from source: [CampusTodo]) {
        let ids = Set(offsets.map { source[$0].id })
        remove(ids: ids)
    }

    private func persist() {
        AppStorage.save(items, forKey: key)
    }
}
