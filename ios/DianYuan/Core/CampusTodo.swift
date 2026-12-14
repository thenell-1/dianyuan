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
struct CampusTodo: Codable, Equatable, Identifiable {
    var id: String = UUID().uuidString
    var title: String
    var detail: String = ""
    var category: TodoCategory = .todo
    var location: String = ""
    /// 截止时间（毫秒时间戳，与 Android 口径一致）；nil 表示没有明确截止
    var deadlineMillis: Int64? = nil
    var done: Bool = false
    var createdAt: Int64 = 0

    /// 截止时间转成本地日期，便于按天分组与显示
    var deadlineDate: Date? {
        guard let deadlineMillis else { return nil }
        return Date(timeIntervalSince1970: Double(deadlineMillis) / 1000.0)
    }
}

/// 待办仓库：内存发布 + UserDefaults 持久化。
final class TodoStore: ObservableObject {

    private static let key = "dianyuan.todos"

    @Published private(set) var items: [CampusTodo] = []

    init() {
        items = AppStorage.load([CampusTodo].self, forKey: Self.key) ?? []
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

    var pendingCount: Int { items.filter { !$0.done }.count }

    func add(_ todo: CampusTodo) {
        var t = todo
        if t.createdAt == 0 {
            t.createdAt = Int64(Date().timeIntervalSince1970 * 1000)
        }
        items.append(t)
        persist()
    }

    func toggle(_ id: String) {
        guard let index = items.firstIndex(where: { $0.id == id }) else { return }
        items[index].done.toggle()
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
        AppStorage.save(items, forKey: Self.key)
    }
}
