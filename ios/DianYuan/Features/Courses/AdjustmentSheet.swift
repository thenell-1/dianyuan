import SwiftUI

private enum AdjustmentMode {
    case cancel
    case move
    case addExtra
}

/// 临时调课 Sheet：停课 / 调整时间地点 / 加一节临时课。
struct AdjustmentSheet: View {
    let course: CourseBlock
    let week: Int
    let maxPeriod: Int

    @EnvironmentObject private var theme: ThemeManager
    @EnvironmentObject private var store: AdjustmentStore
    @Environment(\.dismiss) private var dismiss

    @State private var mode: AdjustmentMode? = nil

    // 调整时间地点
    @State private var moveDay: Int
    @State private var moveStart: Int
    @State private var moveEnd: Int
    @State private var movePlace: String = ""

    // 加临时课
    @State private var extraName: String = ""
    @State private var extraPlace: String = ""
    @State private var extraDay: Int
    @State private var extraStart: Int
    @State private var extraEnd: Int

    init(course: CourseBlock, week: Int, maxPeriod: Int) {
        let total = max(maxPeriod, 1)
        let clampedStart = min(max(course.startPeriod, 1), total)
        let clampedEnd = min(max(course.endPeriod, clampedStart), total)
        let extraS = min(clampedEnd + 1, total)
        let extraE = min(extraS + 1, total)

        self.course = course
        self.week = week
        self.maxPeriod = total
        _moveDay = State(initialValue: min(max(course.dayOfWeek, 1), 7))
        _moveStart = State(initialValue: clampedStart)
        _moveEnd = State(initialValue: clampedEnd)
        _extraDay = State(initialValue: min(max(course.dayOfWeek, 1), 7))
        _extraStart = State(initialValue: extraS)
        _extraEnd = State(initialValue: extraE)
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    header
                    if let mode {
                        modeContent(mode)
                    } else {
                        optionList
                    }
                }
                .padding(.horizontal, 20)
                .padding(.top, 10)
                .padding(.bottom, 30)
            }
            .background(theme.sheet)
            .navigationTitle("临时调课 · 第 \(week) 周")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    if mode != nil {
                        Button("重新选择") { self.mode = nil }
                    } else {
                        Button("关闭") { dismiss() }
                    }
                }
            }
        }
        .presentationDetents([.large])
        .presentationDragIndicator(.visible)
        .presentationBackground(theme.sheet)
    }

    // MARK: - 头部与选项

    private var header: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(course.name)
                .font(.system(size: 17, weight: .semibold))
                .foregroundStyle(theme.inkDark)
            Text(headerSubtitle)
                .font(.system(size: 12.5))
                .foregroundStyle(theme.inkGray)
        }
    }

    private var headerSubtitle: String {
        let base = "原时间 \(weekdayName(course.dayOfWeek)) \(periodSpanText(course.startPeriod, course.endPeriod))"
        return course.place.isEmpty ? base : "\(base) · \(course.place)"
    }

    private var optionList: some View {
        VStack(spacing: 10) {
            optionCard(icon: "xmark.circle", title: "停课", subtitle: "这周这门课不上了") {
                mode = .cancel
            }
            optionCard(icon: "clock.arrow.circlepath", title: "调整时间 / 地点", subtitle: "换到别的星期、节次或教室") {
                mode = .move
            }
            optionCard(icon: "plus.circle", title: "加一节临时课", subtitle: "讲座、班会等额外安排") {
                mode = .addExtra
            }
        }
    }

    private func optionCard(icon: String, title: String, subtitle: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 12) {
                Image(systemName: icon)
                    .font(.system(size: 18))
                    .foregroundStyle(theme.brand)
                    .frame(width: 36, height: 36)
                    .background(theme.brandSoft.opacity(0.8), in: RoundedRectangle(cornerRadius: 11, style: .continuous))
                VStack(alignment: .leading, spacing: 2) {
                    Text(title)
                        .font(.system(size: 14.5, weight: .semibold))
                        .foregroundStyle(theme.inkDark)
                    Text(subtitle)
                        .font(.system(size: 11.5))
                        .foregroundStyle(theme.inkGray)
                }
                Spacer(minLength: 0)
                Image(systemName: "chevron.right")
                    .font(.system(size: 11, weight: .semibold))
                    .foregroundStyle(theme.inkGray)
            }
            .padding(12)
            .background(theme.card, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
            .overlay {
                RoundedRectangle(cornerRadius: 16, style: .continuous)
                    .strokeBorder(theme.hairline, lineWidth: 0.6)
            }
        }
        .buttonStyle(.plain)
    }

    @ViewBuilder
    private func modeContent(_ mode: AdjustmentMode) -> some View {
        switch mode {
        case .cancel:
            cancelContent
        case .move:
            moveContent
        case .addExtra:
            extraContent
        }
    }

    private var cancelContent: some View {
        VStack(alignment: .leading, spacing: 14) {
            Text("确定《\(course.name)》第 \(week) 周停课？\n该周课表将不再显示这节课，原始课表不受影响。")
                .font(.system(size: 13.5))
                .foregroundStyle(theme.inkMid)
                .lineSpacing(3)
            Button {
                store.add(.cancel(stableKey: course.stableKey, week: week))
                dismiss()
            } label: {
                Text("确定停课")
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundStyle(Color.white)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 13)
                    .background(theme.danger, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
            }
            .buttonStyle(.plain)
        }
    }

    private var moveContent: some View {
        VStack(alignment: .leading, spacing: 14) {
            weekdaySelector(selected: $moveDay)
            periodSelector(title: "起始节", selected: moveStart) { newValue in
                moveStart = newValue
                if moveEnd < newValue { moveEnd = newValue }
            }
            periodSelector(title: "结束节", selected: moveEnd) { newValue in
                moveEnd = newValue
                if moveStart > newValue { moveStart = newValue }
            }
            inputField("新教室（留空保持不变）", text: $movePlace)
            Button {
                let place = movePlace.trimmingCharacters(in: .whitespacesAndNewlines)
                store.add(
                    .move(
                        stableKey: course.stableKey,
                        week: week,
                        newDay: moveDay,
                        newStartPeriod: moveStart,
                        newEndPeriod: moveEnd,
                        newPlace: place
                    )
                )
                dismiss()
            } label: {
                primaryLabel("确认调整")
            }
            .buttonStyle(.plain)
        }
    }

    private var extraContent: some View {
        VStack(alignment: .leading, spacing: 14) {
            inputField("课程 / 活动名称（如：班会）", text: $extraName)
            weekdaySelector(selected: $extraDay)
            periodSelector(title: "起始节", selected: extraStart) { newValue in
                extraStart = newValue
                if extraEnd < newValue { extraEnd = newValue }
            }
            periodSelector(title: "结束节", selected: extraEnd) { newValue in
                extraEnd = newValue
                if extraStart > newValue { extraStart = newValue }
            }
            inputField("地点（可选）", text: $extraPlace)
            Button {
                let name = extraName.trimmingCharacters(in: .whitespacesAndNewlines)
                guard !name.isEmpty else { return }
                let place = extraPlace.trimmingCharacters(in: .whitespacesAndNewlines)
                store.add(
                    .addExtra(
                        week: week,
                        name: name,
                        place: place,
                        teacher: "",
                        dayOfWeek: extraDay,
                        startPeriod: extraStart,
                        endPeriod: extraEnd
                    )
                )
                dismiss()
            } label: {
                primaryLabel("添加临时课")
            }
            .buttonStyle(.plain)
            .disabled(extraName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
            .opacity(extraName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? 0.5 : 1)
        }
    }

    // MARK: - 表单组件

    private func primaryLabel(_ title: String) -> some View {
        Text(title)
            .font(.system(size: 15, weight: .semibold))
            .foregroundStyle(Color.white)
            .frame(maxWidth: .infinity)
            .padding(.vertical, 13)
            .background(theme.brand, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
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

    private func weekdaySelector(selected: Binding<Int>) -> some View {
        HStack(spacing: 4) {
            ForEach(1...7, id: \.self) { day in
                Button {
                    selected.wrappedValue = day
                } label: {
                    Text(String(weekdayName(day).suffix(1)))
                        .font(.system(size: 12.5, weight: selected.wrappedValue == day ? .semibold : .regular))
                        .foregroundStyle(selected.wrappedValue == day ? Color.white : theme.inkDark)
                        .frame(maxWidth: .infinity)
                        .frame(height: 34)
                        .background(
                            selected.wrappedValue == day ? theme.brand : theme.card,
                            in: RoundedRectangle(cornerRadius: 10, style: .continuous)
                        )
                        .overlay {
                            if selected.wrappedValue != day {
                                RoundedRectangle(cornerRadius: 10, style: .continuous)
                                    .strokeBorder(theme.hairline, lineWidth: 0.6)
                            }
                        }
                }
                .buttonStyle(.plain)
            }
        }
    }

    private func periodSelector(title: String, selected: Int, onSelect: @escaping (Int) -> Void) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(spacing: 6) {
                Text(title)
                    .font(.system(size: 12))
                    .foregroundStyle(theme.inkGray)
                Text(periodSpanText(selected, selected))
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
}

/// 从课程页右上角「临时调课」进入：选择当周课程，并管理当周调课记录。
struct AdjustmentPickerSheet: View {
    let courses: [CourseBlock]
    let week: Int
    let maxPeriod: Int

    @EnvironmentObject private var theme: ThemeManager
    @EnvironmentObject private var store: AdjustmentStore
    @Environment(\.dismiss) private var dismiss

    @State private var selectedCourse: CourseBlock?
    @State private var revokedAlert = false

    private var weekAdjustments: [ScheduleAdjustment] {
        store.forWeek(week)
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    if !weekAdjustments.isEmpty {
                        recordsSection
                    }

                    Text("选择要调整的课程")
                        .font(.system(size: 12, weight: .semibold))
                        .foregroundStyle(theme.inkGray)

                    if courses.isEmpty {
                        Text("第 \(week) 周没有课程可调整。")
                            .font(.system(size: 12.5))
                            .foregroundStyle(theme.inkGray)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 22)
                            .background(theme.card, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                    } else {
                        ForEach(courses.indices, id: \.self) { index in
                            courseRow(courses[index])
                        }
                    }
                }
                .padding(.horizontal, 18)
                .padding(.top, 10)
                .padding(.bottom, 30)
            }
            .background(theme.sheet)
            .navigationTitle("临时调课 · 第 \(week) 周")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button("关闭") { dismiss() }
                }
            }
            .sheet(item: $selectedCourse) { course in
                AdjustmentSheet(course: course, week: week, maxPeriod: maxPeriod)
                    .environmentObject(theme)
                    .environmentObject(store)
            }
            .alert("已撤销该调整", isPresented: $revokedAlert) {
                Button("好", role: .cancel) {}
            }
        }
        .presentationDetents([.large])
        .presentationDragIndicator(.visible)
        .presentationBackground(theme.sheet)
    }

    private var recordsSection: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text("本周调课记录")
                .font(.system(size: 12, weight: .semibold))
                .foregroundStyle(theme.inkGray)
            VStack(spacing: 0) {
                ForEach(weekAdjustments.indices, id: \.self) { index in
                    let adjustment = weekAdjustments[index]
                    HStack(spacing: 8) {
                        Text(adjustmentDesc(adjustment))
                            .font(.system(size: 12.5))
                            .foregroundStyle(theme.inkDark)
                            .frame(maxWidth: .infinity, alignment: .leading)
                        Button("撤销") {
                            store.remove(adjustment)
                            revokedAlert = true
                        }
                        .font(.system(size: 12, weight: .semibold))
                        .foregroundStyle(theme.brand)
                        .buttonStyle(.plain)
                    }
                    .padding(.horizontal, 12)
                    .padding(.vertical, 10)
                    if index < weekAdjustments.count - 1 {
                        Divider().overlay(theme.hairline)
                    }
                }
            }
            .background(theme.card, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
            .overlay {
                RoundedRectangle(cornerRadius: 16, style: .continuous)
                    .strokeBorder(theme.hairline, lineWidth: 0.6)
            }
        }
    }

    private func courseRow(_ course: CourseBlock) -> some View {
        let palette = CourseColors.forName(course.name)

        return Button {
            selectedCourse = course
        } label: {
            HStack(spacing: 11) {
                Text(String(course.name.prefix(1)))
                    .font(.system(size: 14, weight: .bold))
                    .foregroundStyle(palette.title)
                    .frame(width: 32, height: 32)
                    .background(palette.container, in: RoundedRectangle(cornerRadius: 10, style: .continuous))

                VStack(alignment: .leading, spacing: 2) {
                    Text(course.name)
                        .font(.system(size: 14, weight: .semibold))
                        .foregroundStyle(theme.inkDark)
                        .lineLimit(1)
                    Text(rowSubtitle(course))
                        .font(.system(size: 11.5))
                        .foregroundStyle(theme.inkGray)
                        .lineLimit(1)
                }
                Spacer(minLength: 0)
                Image(systemName: "chevron.right")
                    .font(.system(size: 11, weight: .semibold))
                    .foregroundStyle(theme.inkGray)
            }
            .padding(12)
            .background(theme.card, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
            .overlay {
                RoundedRectangle(cornerRadius: 16, style: .continuous)
                    .strokeBorder(theme.hairline, lineWidth: 0.6)
            }
        }
        .buttonStyle(.plain)
    }

    private func rowSubtitle(_ course: CourseBlock) -> String {
        let time = "\(weekdayName(course.dayOfWeek)) \(periodSpanText(course.startPeriod, course.endPeriod))"
        return course.place.isEmpty ? time : "\(time) · \(course.place)"
    }
}
