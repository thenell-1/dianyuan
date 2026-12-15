import SwiftUI

// MARK: - 待办行

/// 单条待办的行样式，日程页与待办列表页共用。
struct TodoRowView: View {

    let todo: CampusTodo
    var onToggle: (() -> Void)? = nil

    @EnvironmentObject private var theme: ThemeManager

    var body: some View {
        let now = CampusTodo.nowMillis
        let overdue = todo.isOverdue(nowMillis: now)
        let urgent = todo.isUrgent(nowMillis: now)
        let countdown = todo.countdownText(nowMillis: now)
        let palette = CourseColors.forName(todo.title)

        HStack(alignment: .top, spacing: 10) {
            if let onToggle {
                Button(action: onToggle) {
                    Image(systemName: todo.done ? "checkmark.circle.fill" : "circle")
                        .font(.system(size: 19))
                        .foregroundStyle(todo.done ? theme.brand : theme.inkGray.opacity(0.6))
                }
                .buttonStyle(.plain)
            } else {
                Image(systemName: todo.done ? "checkmark.circle.fill" : "circle")
                    .font(.system(size: 19))
                    .foregroundStyle(todo.done ? theme.brand : theme.inkGray.opacity(0.6))
            }

            VStack(alignment: .leading, spacing: 4) {
                Text(todo.title)
                    .font(.system(size: 14.5, weight: .medium))
                    .foregroundStyle(todo.done ? theme.inkGray : theme.inkDark)
                    .strikethrough(todo.done, color: theme.inkGray)
                    .lineLimit(2)
                    .frame(maxWidth: .infinity, alignment: .leading)

                HStack(spacing: 6) {
                    Text(todo.category.rawValue)
                        .font(.system(size: 10, weight: .medium))
                        .foregroundStyle(palette.title)
                        .padding(.horizontal, 6)
                        .padding(.vertical, 2)
                        .background(palette.container, in: Capsule())

                    if todo.deadlineMillis != nil {
                        Text(todo.deadlineText())
                            .font(.system(size: 10.5))
                            .foregroundStyle(overdue ? theme.danger : theme.inkGray)
                            .lineLimit(1)
                    }

                    if !countdown.isEmpty {
                        Text(countdown)
                            .font(.system(size: 10.5, weight: urgent || overdue ? .semibold : .regular))
                            .foregroundStyle(overdue ? theme.danger : (urgent ? theme.brand : theme.inkGray))
                            .lineLimit(1)
                    }
                }

                let footer = footerText
                if !footer.isEmpty {
                    Text(footer)
                        .font(.system(size: 10.5))
                        .foregroundStyle(theme.inkGray)
                        .lineLimit(1)
                }
            }
        }
        .padding(.vertical, 3)
        .opacity(todo.done ? 0.72 : 1)
    }

    private var footerText: String {
        var parts: [String] = []
        if !todo.location.isEmpty { parts.append(todo.location) }
        let reminder = todo.reminderText()
        if !reminder.isEmpty { parts.append(reminder) }
        return parts.joined(separator: " · ")
    }
}

// MARK: - 待办列表页

/// 完整待办列表：按今天 / 本周 / 以后 / 无截止时间 / 已完成分组。
/// 点行进入编辑，左滑删除，右滑切换完成状态。
struct TodoListView: View {

    @EnvironmentObject private var theme: ThemeManager
    @EnvironmentObject private var store: TodoStore

    private enum ActiveSheet: Identifiable {
        case new
        case edit(CampusTodo)

        var id: String {
            switch self {
            case .new:              return "new"
            case .edit(let todo):   return "edit-\(todo.id)"
            }
        }
    }

    @State private var activeSheet: ActiveSheet?

    private var sections: [TodoSection] {
        TodoGrouping.sections(store.items)
    }

    var body: some View {
        List {
            if sections.isEmpty {
                Section {
                    Text("还没有待办，点右上角 + 新建一条。")
                        .font(.system(size: 13))
                        .foregroundStyle(theme.inkGray)
                        .frame(maxWidth: .infinity, alignment: .center)
                        .padding(.vertical, 10)
                        .listRowBackground(theme.card)
                }
            } else {
                ForEach(sections) { section in
                    Section {
                        ForEach(section.items) { todo in
                            row(todo)
                        }
                    } header: {
                        HStack {
                            Text(section.title)
                            Spacer()
                            Text("\(section.items.count)")
                                .font(.system(size: 11))
                                .foregroundStyle(theme.inkGray)
                        }
                    }
                }
            }
        }
        .listStyle(.insetGrouped)
        .scrollContentBackground(.hidden)
        .background(theme.backgroundGradient.ignoresSafeArea())
        .navigationTitle("待办")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                Button {
                    activeSheet = .new
                } label: {
                    Image(systemName: "plus")
                        .fontWeight(.semibold)
                }
                .foregroundStyle(theme.brand)
            }
        }
        .sheet(item: $activeSheet) { sheet in
            switch sheet {
            case .new:
                TodoEditorSheet(existing: nil) { store.add($0) }
                    .environmentObject(theme)
            case .edit(let todo):
                TodoEditorSheet(existing: todo) { store.update($0) }
                    .environmentObject(theme)
            }
        }
    }

    private func row(_ todo: CampusTodo) -> some View {
        TodoRowView(todo: todo) { store.toggle(todo.id) }
            .contentShape(Rectangle())
            .onTapGesture { activeSheet = .edit(todo) }
            .listRowBackground(theme.card)
            .swipeActions(edge: .trailing, allowsFullSwipe: true) {
                Button(role: .destructive) {
                    store.remove(ids: [todo.id])
                } label: {
                    Label("删除", systemImage: "trash")
                }
            }
            .swipeActions(edge: .leading) {
                Button {
                    store.setDone(todo.id, done: !todo.done)
                } label: {
                    Label(todo.done ? "未完成" : "完成",
                          systemImage: todo.done ? "arrow.uturn.backward.circle" : "checkmark.circle")
                }
                .tint(theme.brand)
            }
    }
}

// MARK: - 待办编辑器

/// 新建 / 编辑待办。提醒时间只做记录与展示，不发送系统通知。
struct TodoEditorSheet: View {

    let existing: CampusTodo?
    let onSave: (CampusTodo) -> Void

    @EnvironmentObject private var theme: ThemeManager
    @Environment(\.dismiss) private var dismiss

    @State private var title: String
    @State private var detail: String
    @State private var category: TodoCategory
    @State private var location: String
    @State private var hasDeadline: Bool
    @State private var deadline: Date
    @State private var hasEnd: Bool
    @State private var endTime: Date
    @State private var hasReminder: Bool
    @State private var remindAt: Date

    init(existing: CampusTodo? = nil, onSave: @escaping (CampusTodo) -> Void) {
        self.existing = existing
        self.onSave = onSave

        let deadlineDate = existing?.deadlineDate ?? Self.defaultDeadline()
        let endDate: Date = {
            guard let millis = existing?.endTimeMillis else {
                return deadlineDate.addingTimeInterval(3600)
            }
            return Date(timeIntervalSince1970: Double(millis) / 1000.0)
        }()
        let remindDate: Date = {
            guard let millis = existing?.remindAtMillis else {
                return deadlineDate.addingTimeInterval(-1800)
            }
            return Date(timeIntervalSince1970: Double(millis) / 1000.0)
        }()

        _title = State(initialValue: existing?.title ?? "")
        _detail = State(initialValue: existing?.detail ?? "")
        _category = State(initialValue: existing?.category ?? .todo)
        _location = State(initialValue: existing?.location ?? "")
        _hasDeadline = State(initialValue: existing?.deadlineMillis != nil)
        _deadline = State(initialValue: deadlineDate)
        _hasEnd = State(initialValue: existing?.endTimeMillis != nil)
        _endTime = State(initialValue: endDate)
        _hasReminder = State(initialValue: existing?.remindAtMillis != nil)
        _remindAt = State(initialValue: remindDate)
    }

    private var trimmedTitle: String {
        title.trimmingCharacters(in: .whitespacesAndNewlines)
    }

    private var canSave: Bool {
        guard !trimmedTitle.isEmpty else { return false }
        if hasDeadline && hasEnd && endTime <= deadline { return false }
        if hasReminder && hasDeadline && remindAt > deadline { return false }
        return true
    }

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    TextField("要做什么", text: $title)
                    TextField("补充说明（选填）", text: $detail, axis: .vertical)
                        .lineLimit(2...5)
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
                    Toggle("设置截止时间", isOn: $hasDeadline.animation())
                    if hasDeadline {
                        DatePicker("截止", selection: $deadline)
                            .datePickerStyle(.compact)

                        Toggle("设置结束时间", isOn: $hasEnd.animation())
                        if hasEnd {
                            DatePicker("结束", selection: $endTime, in: deadline.addingTimeInterval(60)...)
                                .datePickerStyle(.compact)
                        }
                    }
                } header: {
                    Text("时间")
                } footer: {
                    if hasDeadline && hasEnd && endTime <= deadline {
                        Text("结束时间要晚于截止时间。")
                            .foregroundStyle(theme.danger)
                    }
                }

                Section {
                    Toggle("设置提醒时间", isOn: $hasReminder.animation())
                    if hasReminder {
                        DatePicker("提醒", selection: $remindAt)
                            .datePickerStyle(.compact)
                        if hasDeadline && remindAt > deadline {
                            Text("提醒时间已晚于截止时间，请调整。")
                                .font(.system(size: 12))
                                .foregroundStyle(theme.danger)
                        }
                    }
                } header: {
                    Text("提醒")
                } footer: {
                    Text("仅记录提醒时间并显示在待办上，不发送系统通知。")
                }
            }
            .scrollContentBackground(.hidden)
            .background(theme.backgroundGradient.ignoresSafeArea())
            .navigationTitle(existing == nil ? "新建待办" : "编辑待办")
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
        .presentationDetents([.large])
        .presentationDragIndicator(.visible)
        .presentationBackground(theme.sheet)
    }

    private func makeTodo() -> CampusTodo {
        var todo = existing ?? CampusTodo(title: "")
        todo.title = trimmedTitle
        todo.detail = detail.trimmingCharacters(in: .whitespacesAndNewlines)
        todo.category = category
        todo.location = location.trimmingCharacters(in: .whitespacesAndNewlines)
        todo.deadlineMillis = hasDeadline ? Self.millis(deadline) : nil
        todo.endTimeMillis = (hasDeadline && hasEnd) ? Self.millis(endTime) : nil
        todo.remindAtMillis = hasReminder ? Self.millis(remindAt) : nil
        if todo.createdAt == 0 {
            todo.createdAt = CampusTodo.nowMillis
        }
        return todo
    }

    // MARK: 时间工具

    private static func millis(_ date: Date) -> Int64 {
        Int64(date.timeIntervalSince1970 * 1000)
    }

    /// 新建时默认截止时间：下一个整点
    private static func defaultDeadline() -> Date {
        let calendar = CampusCalendar.calendar
        let now = Date()
        let nextHour = calendar.date(bySetting: .minute, value: 0, of: now.addingTimeInterval(3600)) ?? now
        return nextHour
    }
}
