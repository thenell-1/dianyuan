import SwiftUI

/// 自定义课程新增 / 编辑表单。
struct CustomCourseEditorSheet: View {
    let original: CustomCourse?
    let weekCount: Int
    let maxPeriod: Int
    let onSave: (CustomCourse) -> Void

    @EnvironmentObject private var theme: ThemeManager
    @Environment(\.dismiss) private var dismiss

    @State private var name: String
    @State private var place: String
    @State private var teacher: String
    @State private var dayOfWeek: Int
    @State private var startPeriod: Int
    @State private var endPeriod: Int
    @State private var startWeek: Int
    @State private var endWeek: Int
    @State private var oddOnly: Bool
    @State private var evenOnly: Bool

    init(original: CustomCourse?, weekCount: Int, maxPeriod: Int, onSave: @escaping (CustomCourse) -> Void) {
        let totalWeeks = max(weekCount, 1)
        let totalPeriods = max(maxPeriod, 1)
        let initialStartWeek = min(max(original?.startWeek ?? 1, 1), totalWeeks)
        let initialEndWeek = min(max(original?.endWeek ?? totalWeeks, initialStartWeek), totalWeeks)
        let initialStartPeriod = min(max(original?.startPeriod ?? 1, 1), totalPeriods)
        let initialEndPeriod = min(max(original?.endPeriod ?? min(2, totalPeriods), initialStartPeriod), totalPeriods)

        self.original = original
        self.weekCount = totalWeeks
        self.maxPeriod = totalPeriods
        self.onSave = onSave
        _name = State(initialValue: original?.name ?? "")
        _place = State(initialValue: original?.place ?? "")
        _teacher = State(initialValue: original?.teacher ?? "")
        _dayOfWeek = State(initialValue: min(max(original?.dayOfWeek ?? 1, 1), 7))
        _startPeriod = State(initialValue: initialStartPeriod)
        _endPeriod = State(initialValue: initialEndPeriod)
        _startWeek = State(initialValue: initialStartWeek)
        _endWeek = State(initialValue: initialEndWeek)
        _oddOnly = State(initialValue: original?.oddOnly ?? false)
        _evenOnly = State(initialValue: original?.evenOnly ?? false)
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    section("课程名称") {
                        inputField("课程名称（必填）", text: $name)
                    }

                    section("上课时间") {
                        weekdayChips
                        periodRow(title: "起始节", selected: startPeriod) { period in
                            startPeriod = period
                            if endPeriod < period { endPeriod = period }
                        }
                        periodRow(title: "结束节", selected: endPeriod) { period in
                            endPeriod = period
                            if startPeriod > period { startPeriod = period }
                        }
                    }

                    section("上课周次") {
                        weekStepper(title: "起始周", value: startWeek) { newValue in
                            startWeek = newValue
                            if endWeek < newValue { endWeek = newValue }
                        }
                        weekStepper(title: "结束周", value: endWeek) { newValue in
                            endWeek = newValue
                            if startWeek > newValue { startWeek = newValue }
                        }
                        weekModePicker
                    }

                    section("地点与教师") {
                        inputField("地点（选填）", text: $place)
                        inputField("教师（选填）", text: $teacher)
                    }

                    if let hint = validationHint {
                        Text(hint)
                            .font(.system(size: 11.5))
                            .foregroundStyle(theme.inkGray)
                    }

                    Button {
                        onSave(draft)
                        dismiss()
                    } label: {
                        Text(original == nil ? "添加课程" : "保存修改")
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
                .padding(.horizontal, 20)
                .padding(.top, 10)
                .padding(.bottom, 30)
            }
            .background(theme.sheet)
            .navigationTitle(original == nil ? "添加自定义课程" : "编辑自定义课程")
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

    // MARK: - 数据

    private var trimmedName: String {
        name.trimmingCharacters(in: .whitespacesAndNewlines)
    }

    private var draft: CustomCourse {
        CustomCourse(
            name: trimmedName,
            place: place.trimmingCharacters(in: .whitespacesAndNewlines),
            teacher: teacher.trimmingCharacters(in: .whitespacesAndNewlines),
            dayOfWeek: dayOfWeek,
            startPeriod: startPeriod,
            endPeriod: endPeriod,
            startWeek: startWeek,
            endWeek: endWeek,
            oddOnly: oddOnly,
            evenOnly: evenOnly
        )
    }

    private var canSave: Bool {
        !trimmedName.isEmpty && !draft.toCourseBlock().weeks.isEmpty
    }

    private var validationHint: String? {
        if trimmedName.isEmpty { return "请填写课程名称。" }
        if draft.toCourseBlock().weeks.isEmpty {
            return "当前周次范围内没有符合单双周条件的周，请调整周次或单双周设置。"
        }
        return nil
    }

    private var weekMode: Int {
        if oddOnly { return 1 }
        if evenOnly { return 2 }
        return 0
    }

    // MARK: - 小组件

    private func section<Content: View>(_ title: String, @ViewBuilder content: () -> Content) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            Text(title)
                .font(.system(size: 12, weight: .semibold))
                .foregroundStyle(theme.inkGray)
            content()
        }
    }

    private func inputField(_ placeholder: String, text: Binding<String>) -> some View {
        TextField(placeholder, text: text)
            .textFieldStyle(.plain)
            .font(.system(size: 14))
            .foregroundStyle(theme.inkDark)
            .padding(.horizontal, 12)
            .padding(.vertical, 10)
            .background(theme.card, in: RoundedRectangle(cornerRadius: 12, style: .continuous))
            .overlay {
                RoundedRectangle(cornerRadius: 12, style: .continuous)
                    .strokeBorder(theme.hairline, lineWidth: 0.6)
            }
    }

    private var weekdayChips: some View {
        HStack(spacing: 4) {
            ForEach(1...7, id: \.self) { day in
                Button {
                    dayOfWeek = day
                } label: {
                    Text(String(weekdayName(day).suffix(1)))
                        .font(.system(size: 12.5, weight: day == dayOfWeek ? .semibold : .regular))
                        .foregroundStyle(day == dayOfWeek ? Color.white : theme.inkDark)
                        .frame(maxWidth: .infinity)
                        .frame(height: 34)
                        .background(
                            day == dayOfWeek ? theme.brand : theme.card,
                            in: RoundedRectangle(cornerRadius: 10, style: .continuous)
                        )
                        .overlay {
                            if day != dayOfWeek {
                                RoundedRectangle(cornerRadius: 10, style: .continuous)
                                    .strokeBorder(theme.hairline, lineWidth: 0.6)
                            }
                        }
                }
                .buttonStyle(.plain)
            }
        }
    }

    private func periodRow(title: String, selected: Int, onSelect: @escaping (Int) -> Void) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(spacing: 6) {
                Text(title)
                    .font(.system(size: 12))
                    .foregroundStyle(theme.inkGray)
                Text("第 \(selected) 节")
                    .font(.system(size: 11.5, weight: .medium))
                    .foregroundStyle(theme.brand)
            }
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 6) {
                    ForEach(1...maxPeriod, id: \.self) { period in
                        Button {
                            onSelect(period)
                        } label: {
                            Text("\(period)")
                                .font(.system(size: 12.5, weight: period == selected ? .semibold : .regular))
                                .foregroundStyle(period == selected ? Color.white : theme.inkDark)
                                .frame(width: 34, height: 34)
                                .background(
                                    period == selected ? theme.brand : theme.card,
                                    in: RoundedRectangle(cornerRadius: 10, style: .continuous)
                                )
                                .overlay {
                                    if period != selected {
                                        RoundedRectangle(cornerRadius: 10, style: .continuous)
                                            .strokeBorder(theme.hairline, lineWidth: 0.6)
                                    }
                                }
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
        }
    }

    private func weekStepper(title: String, value: Int, onChange: @escaping (Int) -> Void) -> some View {
        let binding = Binding<Int>(
            get: { value },
            set: { onChange(min(max($0, 1), weekCount)) }
        )
        return Stepper(value: binding, in: 1...weekCount) {
            HStack(spacing: 8) {
                Text(title)
                    .font(.system(size: 12))
                    .foregroundStyle(theme.inkGray)
                Text("第 \(value) 周")
                    .font(.system(size: 13.5, weight: .medium))
                    .foregroundStyle(theme.inkDark)
            }
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 8)
        .background(theme.card, in: RoundedRectangle(cornerRadius: 12, style: .continuous))
        .overlay {
            RoundedRectangle(cornerRadius: 12, style: .continuous)
                .strokeBorder(theme.hairline, lineWidth: 0.6)
        }
    }

    private var weekModePicker: some View {
        HStack(spacing: 6) {
            ForEach(0..<3, id: \.self) { mode in
                Button {
                    oddOnly = mode == 1
                    evenOnly = mode == 2
                } label: {
                    Text(modeTitle(mode))
                        .font(.system(size: 12.5, weight: weekMode == mode ? .semibold : .regular))
                        .foregroundStyle(weekMode == mode ? Color.white : theme.inkDark)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 8)
                        .background(
                            weekMode == mode ? theme.brand : theme.card,
                            in: RoundedRectangle(cornerRadius: 10, style: .continuous)
                        )
                        .overlay {
                            if weekMode != mode {
                                RoundedRectangle(cornerRadius: 10, style: .continuous)
                                    .strokeBorder(theme.hairline, lineWidth: 0.6)
                            }
                        }
                }
                .buttonStyle(.plain)
            }
        }
    }

    private func modeTitle(_ mode: Int) -> String {
        switch mode {
        case 1: return "单周"
        case 2: return "双周"
        default: return "每周"
        }
    }
}
