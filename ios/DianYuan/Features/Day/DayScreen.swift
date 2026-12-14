import SwiftUI

/// 日程 Tab：今天的课程时间轴 + 本地待办。
///
/// 课程来自课表数据（当前为示例数据），待办存在本机 UserDefaults，
/// 两者都不依赖网络。
struct DayScreen: View {

    @EnvironmentObject private var theme: ThemeManager
    @StateObject private var store = TodoStore()

    @State private var showAdd = false

    private let periodTimes = defaultPeriodTimes()

    var body: some View {
        NavigationStack {
            List {
                headerSection
                courseSection
                todoSection
            }
            .listStyle(.insetGrouped)
            .scrollContentBackground(.hidden)
            .background(theme.backgroundGradient.ignoresSafeArea())
            .navigationTitle("日程")
            .navigationBarTitleDisplayMode(.large)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button {
                        showAdd = true
                    } label: {
                        Image(systemName: "plus")
                            .fontWeight(.semibold)
                    }
                }
            }
        }
        .sheet(isPresented: $showAdd) {
            AddTodoSheet { store.add($0) }
                .environmentObject(theme)
        }
    }

    // MARK: - 顶部概览

    private var headerSection: some View {
        Section {
            VStack(alignment: .leading, spacing: 6) {
                Text(Self.headerFormatter.string(from: CampusCalendar.today()))
                    .font(.system(size: 22, weight: .bold))
                    .foregroundStyle(theme.inkDark)

                HStack(spacing: 10) {
                    Label("第 \(DemoSchedule.currentWeek()) 周", systemImage: "calendar")
                    Label("今天 \(todayCourses.count) 节课", systemImage: "clock")
                }
                .font(.system(size: 12))
                .foregroundStyle(theme.inkGray)
            }
            .padding(.vertical, 4)
            .listRowBackground(theme.card)
        }
    }

    // MARK: - 今日课程

    private var courseSection: some View {
        Section {
            if todayCourses.isEmpty {
                Text("今天没有课程安排")
                    .font(.system(size: 13))
                    .foregroundStyle(theme.inkGray)
                    .frame(maxWidth: .infinity, alignment: .center)
                    .padding(.vertical, 8)
                    .listRowBackground(theme.card)
            } else {
                ForEach(todayCourses) { course in
                    courseRow(course)
                }
            }
        } header: {
            Text("今日课程")
        }
    }

    private func courseRow(_ course: CourseBlock) -> some View {
        let palette = CourseColors.forName(course.name)
        let start = periodTimes.first { $0.period == course.startPeriod }
        let end = periodTimes.first { $0.period == course.endPeriod }
        let ongoing = isOngoing(course)
        let finished = isFinished(course)

        return HStack(alignment: .top, spacing: 10) {
            // 时间列
            VStack(alignment: .trailing, spacing: 2) {
                Text(start?.startText() ?? "--:--")
                    .font(.system(size: 13, weight: .semibold))
                    .foregroundStyle(ongoing ? theme.brand : theme.inkDark)
                Text(end?.endText() ?? "--:--")
                    .font(.system(size: 10))
                    .foregroundStyle(theme.inkGray)
            }
            .frame(width: 44, alignment: .trailing)

            // 竖轴圆点
            VStack(spacing: 0) {
                Circle()
                    .fill(ongoing ? theme.brand : palette.dot)
                    .frame(width: ongoing ? 9 : 7, height: ongoing ? 9 : 7)
                    .padding(.top, 5)
                Rectangle()
                    .fill(theme.hairline)
                    .frame(width: 1)
                    .frame(maxHeight: .infinity)
            }
            .frame(width: 10)

            // 课程信息
            VStack(alignment: .leading, spacing: 3) {
                HStack(spacing: 6) {
                    Text(course.name)
                        .font(.system(size: 14.5, weight: .semibold))
                        .foregroundStyle(palette.title)
                        .lineLimit(1)

                    if ongoing {
                        Text("进行中")
                            .font(.system(size: 9, weight: .semibold))
                            .foregroundStyle(.white)
                            .padding(.horizontal, 5)
                            .padding(.vertical, 1.5)
                            .background(theme.brand, in: Capsule())
                    }
                }

                Text(detailLine(course))
                    .font(.system(size: 11.5))
                    .foregroundStyle(palette.body)
                    .lineLimit(1)
            }
            .padding(.horizontal, 10)
            .padding(.vertical, 8)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(palette.container, in: RoundedRectangle(cornerRadius: 11, style: .continuous))
            .opacity(finished ? 0.6 : 1)
        }
        .padding(.vertical, 2)
        .listRowBackground(theme.card)
    }

    private func detailLine(_ course: CourseBlock) -> String {
        var parts: [String] = []
        if !course.place.isEmpty { parts.append(course.place) }
        parts.append("第 \(course.startPeriod)-\(course.endPeriod) 节")
        if !course.teacher.isEmpty { parts.append(course.teacher) }
        return parts.joined(separator: " · ")
    }

    // MARK: - 待办

    private var todoSection: some View {
        Section {
            if store.sorted.isEmpty {
                Text("还没有待办，点右上角 + 添加")
                    .font(.system(size: 13))
                    .foregroundStyle(theme.inkGray)
                    .frame(maxWidth: .infinity, alignment: .center)
                    .padding(.vertical, 8)
                    .listRowBackground(theme.card)
            } else {
                ForEach(store.sorted) { todo in
                    todoRow(todo)
                }
            }
        } header: {
            HStack {
                Text("待办")
                if store.pendingCount > 0 {
                    Text("\(store.pendingCount)")
                        .font(.system(size: 10, weight: .semibold))
                        .foregroundStyle(.white)
                        .padding(.horizontal, 5)
                        .padding(.vertical, 1)
                        .background(theme.brand, in: Capsule())
                }
            }
        }
    }

    private func todoRow(_ todo: CampusTodo) -> some View {
        HStack(spacing: 10) {
            Button {
                store.toggle(todo.id)
            } label: {
                Image(systemName: todo.done ? "checkmark.circle.fill" : "circle")
                    .font(.system(size: 18))
                    .foregroundStyle(todo.done ? theme.brand : theme.inkGray.opacity(0.6))
            }
            .buttonStyle(.plain)

            VStack(alignment: .leading, spacing: 2) {
                Text(todo.title)
                    .font(.system(size: 14))
                    .foregroundStyle(todo.done ? theme.inkGray : theme.inkDark)
                    .strikethrough(todo.done, color: theme.inkGray)

                HStack(spacing: 6) {
                    Label(todo.category.rawValue, systemImage: todo.category.symbol)
                    if let date = todo.deadlineDate {
                        Text(Self.deadlineFormatter.string(from: date))
                    }
                    if !todo.location.isEmpty {
                        Text(todo.location)
                    }
                }
                .font(.system(size: 10.5))
                .foregroundStyle(theme.inkGray)
                .lineLimit(1)
            }

            Spacer(minLength: 0)
        }
        .padding(.vertical, 2)
        .listRowBackground(theme.card)
        .swipeActions(edge: .trailing, allowsFullSwipe: true) {
            Button(role: .destructive) {
                store.remove(ids: [todo.id])
            } label: {
                Label("删除", systemImage: "trash")
            }
        }
    }

    // MARK: - 数据辅助

    /// 今天要上的课：按当前周过滤后取今天所在星期，按节次升序
    private var todayCourses: [CourseBlock] {
        let week = DemoSchedule.currentWeek()
        let weekday = CampusCalendar.calendar.component(.weekday, from: CampusCalendar.today())
        // Swift: 1=周日 … 7=周六  →  课表口径 1=周一 … 7=周日
        let day = weekday == 1 ? 7 : weekday - 1
        return DemoSchedule.courses(inWeek: week)
            .filter { $0.dayOfWeek == day }
            .sorted { $0.startPeriod < $1.startPeriod }
    }

    private var nowMinutes: Int {
        let c = CampusCalendar.calendar.dateComponents([.hour, .minute], from: Date())
        return (c.hour ?? 0) * 60 + (c.minute ?? 0)
    }

    private func isOngoing(_ course: CourseBlock) -> Bool {
        guard let start = periodTimes.first(where: { $0.period == course.startPeriod }),
              let end = periodTimes.first(where: { $0.period == course.endPeriod })
        else { return false }
        return nowMinutes >= start.startMinutes && nowMinutes < end.endMinutes
    }

    private func isFinished(_ course: CourseBlock) -> Bool {
        guard let end = periodTimes.first(where: { $0.period == course.endPeriod }) else { return false }
        return nowMinutes >= end.endMinutes
    }

    private static let headerFormatter: DateFormatter = {
        let f = DateFormatter()
        f.locale = Locale(identifier: "zh_Hans_CN")
        f.dateFormat = "M月d日 EEEE"
        return f
    }()

    private static let deadlineFormatter: DateFormatter = {
        let f = DateFormatter()
        f.locale = Locale(identifier: "zh_Hans_CN")
        f.dateFormat = "M月d日 HH:mm"
        return f
    }()
}

// MARK: - 添加待办

private struct AddTodoSheet: View {

    let onSave: (CampusTodo) -> Void

    @EnvironmentObject private var theme: ThemeManager
    @Environment(\.dismiss) private var dismiss

    @State private var title = ""
    @State private var category: TodoCategory = .todo
    @State private var location = ""
    @State private var hasDeadline = false
    @State private var deadline = Date()

    private var canSave: Bool {
        !title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    TextField("要做什么", text: $title)
                }

                Section {
                    Picker("分类", selection: $category) {
                        ForEach(TodoCategory.allCases) { c in
                            Label(c.rawValue, systemImage: c.symbol).tag(c)
                        }
                    }
                    TextField("地点（选填）", text: $location)
                }

                Section {
                    Toggle("设置截止时间", isOn: $hasDeadline)
                    if hasDeadline {
                        DatePicker("截止", selection: $deadline)
                            .datePickerStyle(.compact)
                    }
                }
            }
            .scrollContentBackground(.hidden)
            .background(theme.backgroundGradient.ignoresSafeArea())
            .navigationTitle("新建待办")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button("取消") { dismiss() }
                }
                ToolbarItem(placement: .topBarTrailing) {
                    Button("保存") {
                        onSave(makeTodo())
                        dismiss()
                    }
                    .fontWeight(.semibold)
                    .disabled(!canSave)
                }
            }
        }
        .presentationDetents([.medium, .large])
        .presentationDragIndicator(.visible)
    }

    private func makeTodo() -> CampusTodo {
        CampusTodo(
            title: title.trimmingCharacters(in: .whitespacesAndNewlines),
            detail: "",
            category: category,
            location: location.trimmingCharacters(in: .whitespacesAndNewlines),
            deadlineMillis: hasDeadline
                ? Int64(deadline.timeIntervalSince1970 * 1000)
                : nil,
            done: false,
            createdAt: Int64(Date().timeIntervalSince1970 * 1000)
        )
    }
}
