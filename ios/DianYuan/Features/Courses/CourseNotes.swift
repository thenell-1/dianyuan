import SwiftUI

/// 笔记类型胶囊（作业 / 笔记 / 考点）。
struct NoteKindChip: View {
    let kind: NoteKind

    var body: some View {
        Text(kind.rawValue)
            .font(.system(size: 10.5, weight: .semibold))
            .foregroundStyle(foreground)
            .padding(.horizontal, 7)
            .padding(.vertical, 3)
            .background(background, in: Capsule())
    }

    private var foreground: Color {
        switch kind {
        case .homework: return Color(red: 0.72, green: 0.47, blue: 0.12)
        case .note: return Color(red: 0.17, green: 0.42, blue: 0.69)
        case .point: return Color(red: 0.50, green: 0.35, blue: 0.84)
        }
    }

    private var background: Color {
        switch kind {
        case .homework: return Color(red: 1.0, green: 0.953, blue: 0.78)
        case .note: return Color(red: 0.92, green: 0.973, blue: 1.0)
        case .point: return Color(red: 0.953, green: 0.91, blue: 1.0)
        }
    }
}

/// 课程详情内的「课程笔记」区块：展示前 4 条，支持勾选完成、新增与查看。
struct CourseNotesSection: View {
    let courseName: String

    @EnvironmentObject private var theme: ThemeManager
    @EnvironmentObject private var store: CourseNoteStore

    @State private var sheet: NoteSheet?

    private enum NoteSheet: Identifiable {
        case view(String)
        case new

        var id: String {
            switch self {
            case .view(let noteId): return "view-\(noteId)"
            case .new: return "new"
            }
        }
    }

    private var notes: [CourseNote] {
        store.notes(forCourse: courseName)
    }

    private var visibleNotes: [CourseNote] {
        Array(notes.prefix(4))
    }

    private var pending: Int {
        notes.filter { !$0.done }.count
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            header

            if notes.isEmpty {
                Text("还没有记录。可以记作业、课堂笔记或考点。")
                    .font(.system(size: 12.5))
                    .foregroundStyle(theme.inkGray)
                    .padding(14)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(theme.card, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                    .overlay {
                        RoundedRectangle(cornerRadius: 16, style: .continuous)
                            .strokeBorder(theme.hairline, lineWidth: 0.6)
                    }
            } else {
                VStack(spacing: 0) {
                    ForEach(visibleNotes.indices, id: \.self) { index in
                        noteRow(visibleNotes[index])
                        if index < visibleNotes.count - 1 || notes.count > visibleNotes.count {
                            Divider()
                                .overlay(theme.hairline)
                                .padding(.leading, 12)
                        }
                    }
                    if notes.count > visibleNotes.count {
                        Text("还有 \(notes.count - visibleNotes.count) 条…")
                            .font(.system(size: 11.5))
                            .foregroundStyle(theme.inkGray)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 9)
                    }
                }
                .background(theme.card, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                .overlay {
                    RoundedRectangle(cornerRadius: 16, style: .continuous)
                        .strokeBorder(theme.hairline, lineWidth: 0.6)
                }
            }
        }
        .sheet(item: $sheet) { target in
            switch target {
            case .view(let noteId):
                NoteViewSheet(courseName: courseName, noteID: noteId)
                    .environmentObject(theme)
                    .environmentObject(store)
            case .new:
                NoteEditorSheet(courseName: courseName, existing: nil)
                    .environmentObject(theme)
                    .environmentObject(store)
            }
        }
    }

    private var header: some View {
        HStack(spacing: 8) {
            Text("课程笔记")
                .font(.system(size: 14, weight: .semibold))
                .foregroundStyle(theme.inkDark)
            Text("\(pending)/\(notes.count)")
                .font(.system(size: 11.5))
                .foregroundStyle(theme.inkGray)
            Spacer(minLength: 0)
            Button {
                sheet = .new
            } label: {
                HStack(spacing: 3) {
                    Image(systemName: "plus")
                        .font(.system(size: 10, weight: .bold))
                    Text("添加")
                        .font(.system(size: 12, weight: .semibold))
                }
                .foregroundStyle(theme.brand)
                .padding(.horizontal, 10)
                .padding(.vertical, 5)
                .background(theme.brandSoft.opacity(0.75), in: Capsule())
            }
            .buttonStyle(.plain)
        }
    }

    private func noteRow(_ note: CourseNote) -> some View {
        HStack(alignment: .top, spacing: 8) {
            Button {
                store.setDone(id: note.id, done: !note.done)
            } label: {
                Image(systemName: note.done ? "checkmark.circle.fill" : "circle")
                    .font(.system(size: 18))
                    .foregroundStyle(note.done ? theme.inkGray : theme.brand)
                    .frame(width: 28, height: 28)
            }
            .buttonStyle(.plain)

            VStack(alignment: .leading, spacing: 5) {
                HStack(spacing: 6) {
                    NoteKindChip(kind: note.kind)
                    if let at = note.remindAt {
                        HStack(spacing: 3) {
                            Image(systemName: "bell")
                                .font(.system(size: 10))
                            Text(note.remindText.isEmpty ? formatRemind(at) : note.remindText)
                                .font(.system(size: 10.5))
                                .lineLimit(1)
                        }
                        .foregroundStyle(note.done ? theme.inkGray : theme.brand)
                    }
                    Spacer(minLength: 0)
                }
                Text(note.content.isEmpty ? "（空）" : note.content)
                    .font(.system(size: 13.5))
                    .foregroundStyle(note.done ? theme.inkGray : theme.inkDark)
                    .strikethrough(note.done)
                    .lineLimit(2)
                    .multilineTextAlignment(.leading)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .contentShape(Rectangle())
            .onTapGesture {
                sheet = .view(note.id)
            }
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 10)
    }
}

/// 笔记查看页：只读展示全文与提醒时间，右上角可编辑或删除。
struct NoteViewSheet: View {
    let courseName: String
    let noteID: String

    @EnvironmentObject private var theme: ThemeManager
    @EnvironmentObject private var store: CourseNoteStore
    @Environment(\.dismiss) private var dismiss

    @State private var showEditor = false
    @State private var confirmDelete = false

    private var note: CourseNote? {
        store.note(id: noteID)
    }

    var body: some View {
        let palette = CourseColors.forName(courseName)

        NavigationStack {
            ScrollView {
                if let note {
                    VStack(alignment: .leading, spacing: 14) {
                        HStack(spacing: 9) {
                            Text(String(courseName.prefix(1)))
                                .font(.system(size: 15, weight: .bold))
                                .foregroundStyle(palette.title)
                                .frame(width: 34, height: 34)
                                .background(palette.container, in: RoundedRectangle(cornerRadius: 11, style: .continuous))

                            VStack(alignment: .leading, spacing: 3) {
                                HStack(spacing: 6) {
                                    NoteKindChip(kind: note.kind)
                                    Text(note.done ? "已完成" : "未完成")
                                        .font(.system(size: 10.5, weight: .medium))
                                        .foregroundStyle(note.done ? theme.inkGray : theme.brand)
                                }
                                Text(courseName)
                                    .font(.system(size: 11.5))
                                    .foregroundStyle(theme.inkGray)
                                    .lineLimit(1)
                            }
                            Spacer(minLength: 0)
                        }

                        if let at = note.remindAt {
                            HStack(spacing: 7) {
                                Image(systemName: "bell")
                                    .font(.system(size: 12))
                                Text(remindLine(at: at, text: note.remindText))
                                    .font(.system(size: 12.5, weight: .medium))
                                Spacer(minLength: 0)
                            }
                            .foregroundStyle(theme.brand)
                            .padding(.horizontal, 11)
                            .padding(.vertical, 9)
                            .background(theme.brandSoft.opacity(0.7), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                        }

                        Text(note.content.isEmpty ? "（空）" : note.content)
                            .font(.system(size: 14.5))
                            .foregroundStyle(theme.inkDark)
                            .lineSpacing(4)
                            .frame(maxWidth: .infinity, alignment: .leading)
                    }
                    .padding(.horizontal, 18)
                    .padding(.top, 8)
                    .padding(.bottom, 26)
                } else {
                    Text("这条笔记已删除。")
                        .font(.system(size: 13))
                        .foregroundStyle(theme.inkGray)
                        .padding(.top, 40)
                }
            }
            .background(theme.sheet)
            .navigationTitle("笔记")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button("关闭") { dismiss() }
                }
                ToolbarItem(placement: .topBarTrailing) {
                    HStack(spacing: 14) {
                        if note != nil {
                            Button("编辑") { showEditor = true }
                            Button(role: .destructive) {
                                confirmDelete = true
                            } label: {
                                Image(systemName: "trash")
                            }
                        }
                    }
                }
            }
            .sheet(isPresented: $showEditor) {
                if let note {
                    NoteEditorSheet(courseName: courseName, existing: note)
                        .environmentObject(theme)
                        .environmentObject(store)
                }
            }
            .alert("删除这条笔记？", isPresented: $confirmDelete) {
                Button("删除", role: .destructive) {
                    store.delete(id: noteID)
                    dismiss()
                }
                Button("取消", role: .cancel) {}
            } message: {
                Text("删除后无法恢复。")
            }
        }
        .presentationDetents([.medium, .large])
        .presentationDragIndicator(.visible)
        .presentationBackground(theme.sheet)
    }

    private func remindLine(at: Int64, text: String) -> String {
        let base = "提醒 \(formatRemind(at))"
        if text.isEmpty || text == "自定义" { return base }
        return "\(base) · \(text)"
    }
}

/// 笔记新建 / 编辑表单（仅文字；提醒只记录时间，不发送系统通知）。
struct NoteEditorSheet: View {
    let courseName: String
    let existing: CourseNote?

    @EnvironmentObject private var theme: ThemeManager
    @EnvironmentObject private var store: CourseNoteStore
    @Environment(\.dismiss) private var dismiss

    @State private var kind: NoteKind
    @State private var content: String
    @State private var remindEnabled: Bool
    @State private var remindAt: Int64
    @State private var remindText: String
    @State private var showPicker = false
    @State private var pickerDate: Date

    init(courseName: String, existing: CourseNote?) {
        self.courseName = courseName
        self.existing = existing
        let hasRemind = existing?.remindAt != nil
        let initialAt = existing?.remindAt ?? quickRemind(0)
        _kind = State(initialValue: existing?.kind ?? .note)
        _content = State(initialValue: existing?.content ?? "")
        _remindEnabled = State(initialValue: hasRemind)
        _remindAt = State(initialValue: initialAt)
        _remindText = State(initialValue: existing?.remindText ?? "")
        _pickerDate = State(initialValue: Date(timeIntervalSince1970: Double(initialAt) / 1000))
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    kindPicker
                    contentEditor
                    remindSection
                    saveButton
                }
                .padding(.horizontal, 18)
                .padding(.top, 10)
                .padding(.bottom, 30)
            }
            .background(theme.sheet)
            .navigationTitle(existing == nil ? "新建笔记" : "编辑笔记")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button("取消") { dismiss() }
                }
            }
        }
        .presentationDetents([.large])
        .presentationDragIndicator(.visible)
        .presentationBackground(theme.sheet)
    }

    private var canSave: Bool {
        !content.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty || !(existing?.images.isEmpty ?? true)
    }

    private func save() {
        let now = Int64(Date().timeIntervalSince1970 * 1000)
        let note = CourseNote(
            id: existing?.id ?? UUID().uuidString,
            course: courseName,
            kind: kind,
            content: content.trimmingCharacters(in: .whitespacesAndNewlines),
            images: existing?.images ?? [],
            remindAt: remindEnabled ? remindAt : nil,
            remindText: remindEnabled ? remindText : "",
            done: existing?.done ?? false,
            createdAt: existing?.createdAt ?? now,
            updatedAt: now
        )
        store.upsert(note)
        dismiss()
    }

    private var kindPicker: some View {
        HStack(spacing: 8) {
            ForEach(NoteKind.allCases, id: \.self) { item in
                Button {
                    kind = item
                } label: {
                    Text(item.rawValue)
                        .font(.system(size: 13, weight: kind == item ? .semibold : .regular))
                        .foregroundStyle(kind == item ? Color.white : theme.inkDark)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 9)
                        .background(
                            kind == item ? theme.brand : theme.card,
                            in: RoundedRectangle(cornerRadius: 11, style: .continuous)
                        )
                        .overlay {
                            if kind != item {
                                RoundedRectangle(cornerRadius: 11, style: .continuous)
                                    .strokeBorder(theme.hairline, lineWidth: 0.6)
                            }
                        }
                }
                .buttonStyle(.plain)
            }
        }
    }

    private var contentEditor: some View {
        ZStack(alignment: .topLeading) {
            if content.isEmpty {
                Text("记点什么…")
                    .font(.system(size: 14))
                    .foregroundStyle(theme.inkGray)
                    .padding(.top, 8)
                    .padding(.leading, 5)
                    .allowsHitTesting(false)
            }
            TextEditor(text: $content)
                .scrollContentBackground(.hidden)
                .font(.system(size: 14))
                .foregroundStyle(theme.inkDark)
                .frame(minHeight: 150)
                .background(Color.clear)
        }
        .padding(8)
        .background(theme.card, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
        .overlay {
            RoundedRectangle(cornerRadius: 14, style: .continuous)
                .strokeBorder(theme.hairline, lineWidth: 0.6)
        }
    }

    private var remindSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 8) {
                Image(systemName: "bell")
                    .font(.system(size: 13))
                    .foregroundStyle(remindEnabled ? theme.brand : theme.inkGray)
                Text(remindEnabled ? "提醒：\(formatRemind(remindAt))" : "不提醒")
                    .font(.system(size: 13.5, weight: .medium))
                    .foregroundStyle(theme.inkDark)
                Spacer(minLength: 0)
                Button(remindEnabled ? "关闭" : "加提醒") {
                    if remindEnabled {
                        remindEnabled = false
                        showPicker = false
                    } else {
                        remindEnabled = true
                        if remindAt == 0 {
                            remindAt = quickRemind(0)
                            pickerDate = Date(timeIntervalSince1970: Double(remindAt) / 1000)
                        }
                    }
                }
                .font(.system(size: 12.5, weight: .semibold))
                .foregroundStyle(theme.brand)
                .buttonStyle(.plain)
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 11)
            .background(theme.card, in: RoundedRectangle(cornerRadius: 12, style: .continuous))
            .overlay {
                RoundedRectangle(cornerRadius: 12, style: .continuous)
                    .strokeBorder(theme.hairline, lineWidth: 0.6)
            }

            if remindEnabled {
                LazyVGrid(columns: [GridItem(.adaptive(minimum: 84), spacing: 6)], spacing: 6) {
                    ForEach(0..<4, id: \.self) { index in
                        remindChip(
                            title: quickRemindLabel(index),
                            selected: remindText == quickRemindLabel(index)
                        ) {
                            remindAt = quickRemind(index)
                            remindText = quickRemindLabel(index)
                            pickerDate = Date(timeIntervalSince1970: Double(remindAt) / 1000)
                            showPicker = false
                        }
                    }
                    remindChip(title: "自定义…", selected: remindText == "自定义") {
                        pickerDate = Date(timeIntervalSince1970: Double(remindAt) / 1000)
                        showPicker = true
                    }
                }

                if showPicker {
                    VStack(spacing: 8) {
                        DatePicker("提醒时间", selection: $pickerDate, displayedComponents: [.date, .hourAndMinute])
                            .font(.system(size: 13))
                            .datePickerStyle(.compact)
                        Button("确定自定义时间") {
                            remindAt = Int64(pickerDate.timeIntervalSince1970 * 1000)
                            remindText = "自定义"
                            showPicker = false
                        }
                        .font(.system(size: 12.5, weight: .semibold))
                        .foregroundStyle(theme.brand)
                        .buttonStyle(.plain)
                    }
                    .padding(12)
                    .frame(maxWidth: .infinity)
                    .background(theme.card, in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                    .overlay {
                        RoundedRectangle(cornerRadius: 12, style: .continuous)
                            .strokeBorder(theme.hairline, lineWidth: 0.6)
                    }
                }

                Text("仅记录提醒时间，不发送系统通知")
                    .font(.system(size: 11))
                    .foregroundStyle(theme.inkGray)
            }
        }
    }

    private func remindChip(title: String, selected: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(title)
                .font(.system(size: 11.5, weight: selected ? .semibold : .regular))
                .foregroundStyle(selected ? theme.brand : theme.inkDark)
                .frame(maxWidth: .infinity)
                .padding(.vertical, 8)
                .background(
                    selected ? theme.brandSoft.opacity(0.85) : theme.card,
                    in: RoundedRectangle(cornerRadius: 10, style: .continuous)
                )
                .overlay {
                    RoundedRectangle(cornerRadius: 10, style: .continuous)
                        .strokeBorder(theme.hairline, lineWidth: 0.6)
                }
        }
        .buttonStyle(.plain)
    }

    private var saveButton: some View {
        Button {
            save()
        } label: {
            Text("保存")
                .font(.system(size: 15, weight: .semibold))
                .foregroundStyle(Color.white)
                .frame(maxWidth: .infinity)
                .padding(.vertical, 13)
                .background(
                    (canSave ? theme.brand : theme.inkGray.opacity(0.45)),
                    in: RoundedRectangle(cornerRadius: 14, style: .continuous)
                )
        }
        .buttonStyle(.plain)
        .disabled(!canSave)
    }
}
