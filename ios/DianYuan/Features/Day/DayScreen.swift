import SwiftUI

/// 日程 Tab：今天的课程时间轴 + 本地待办。
///
/// 课程来自课表数据（当前为示例数据），待办存在本机 UserDefaults，
/// 两者都不依赖网络。
struct DayScreen: View {

    @EnvironmentObject private var theme: ThemeManager
    @EnvironmentObject private var todoStore: TodoStore

    @SwiftUI.AppStorage("dianyuan.day.newLayout") private var dayNewLayout = true
    @State private var showAdd = false

    private let periodTimes = defaultPeriodTimes()

    var body: some View {
        NavigationStack {
            Group {
                if dayNewLayout {
                    dashboardBody
                } else {
                    legacyList
                }
            }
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
            TodoEditorSheet(existing: nil) { todoStore.add($0) }
                .environmentObject(theme)
        }
    }

    // MARK: - 经典列表布局（可在设置中切换回来）

    private var legacyList: some View {
        List {
            headerSection
            courseSection
            todoSection
        }
        .listStyle(.insetGrouped)
        .scrollContentBackground(.hidden)
    }

    // MARK: - 新版 dashboard 布局

    private var dashboardBody: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                dashboardHeader
                overviewCard
                dashboardCourseCard
                dashboardTodoCard
            }
            .padding(.horizontal, 16)
            .padding(.top, 4)
            .padding(.bottom, 24)
        }
    }

    private var dashboardHeader: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(Self.headerFormatter.string(from: CampusCalendar.today()))
                .font(.system(size: 26, weight: .bold))
                .foregroundStyle(theme.inkDark)
            Text("第 \(DemoSchedule.currentWeek()) 周 · 今天 \(todayCourses.count) 节课")
                .font(.system(size: 12, weight: .medium))
                .monospacedDigit()
                .foregroundStyle(theme.inkGray)
        }
        .padding(.horizontal, 2)
    }

    private var pendingExams: [CampusTodo] {
        todoStore.pending.filter { $0.category == .exam }
    }

    private var overviewCard: some View {
        VStack(spacing: 0) {
            HStack(spacing: 0) {
                kpiTile(value: todayCourses.count, label: "今日课程", accent: theme.brand)
                Rectangle().fill(theme.hairline).frame(width: 1, height: 34)
                kpiTile(value: todoStore.pendingCount, label: "待办", accent: theme.inkDark)
                Rectangle().fill(theme.hairline).frame(width: 1, height: 34)
                kpiTile(value: pendingExams.count, label: "考试", accent: theme.danger)
            }
            Rectangle().fill(theme.hairline).frame(height: 0.5)
            nextUpPanel
        }
        .background(theme.card, in: RoundedRectangle(cornerRadius: 20, style: .continuous))
    }

    private func kpiTile(value: Int, label: String, accent: Color) -> some View {
        VStack(spacing: 2) {
            Text("\(value)")
                .font(.system(size: 26, weight: .bold))
                .monospacedDigit()
                .foregroundStyle(accent)
            Text(label)
                .font(.system(size: 12))
                .foregroundStyle(theme.inkGray)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 14)
    }

    private var nextUpPanel: some View {
        VStack(alignment: .leading, spacing: 6) {
            if let next = nextItem {
                let active = nowMinutes >= next.start.startMinutes
                let palette = CourseColors.forName(next.course.name)

                HStack {
                    Text(active ? "正在进行" : "下一节课")
                        .font(.system(size: 12, weight: .semibold))
                        .foregroundStyle(active ? theme.brand : theme.inkGray)
                    Spacer()
                    Text(active ? "至 \(next.end.endText())" : countdownText(to: next.start.startMinutes))
                        .font(.system(size: 12, weight: .bold))
                        .monospacedDigit()
                        .foregroundStyle(active ? theme.brand : theme.inkGray)
                }

                Text(next.course.name)
                    .font(.system(size: 19, weight: .bold))
                    .foregroundStyle(palette.title)
                    .lineLimit(1)

                HStack(spacing: 8) {
                    Text("\(next.start.startText()) – \(next.end.endText())")
                        .font(.system(size: 13, weight: .semibold))
                        .monospacedDigit()
                        .foregroundStyle(theme.inkMid)
                    Text(detailLine(next.course))
                        .font(.system(size: 12))
                        .foregroundStyle(theme.inkGray)
                        .lineLimit(1)
                }

                if active {
                    let total = max(next.end.endMinutes - next.start.startMinutes, 1)
                    let elapsed = min(max(nowMinutes - next.start.startMinutes, 0), total)
                    GeometryReader { geo in
                        ZStack(alignment: .leading) {
                            Capsule().fill(theme.brand.opacity(0.15))
                            Capsule()
                                .fill(theme.brand)
                                .frame(width: geo.size.width * CGFloat(elapsed) / CGFloat(total))
                        }
                    }
                    .frame(height: 6)
                    .padding(.top, 2)
                }
            } else {
                HStack(spacing: 8) {
                    Image(systemName: "checkmark.circle")
                        .foregroundStyle(theme.inkGray)
                    Text("今日课程均已结束")
                        .font(.system(size: 14))
                        .foregroundStyle(theme.inkGray)
                }
            }
        }
        .padding(14)
    }

    private func countdownText(to startMinutes: Int) -> String {
        let diff = startMinutes - nowMinutes
        if diff <= 0 { return "即将开始" }
        if diff >= 60 {
            let h = diff / 60
            let m = diff % 60
            return m == 0 ? "\(h) 小时后" : "\(h) 小时 \(m) 分后"
        }
        return "\(diff) 分钟后"
    }

    private var dashboardCourseCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text("今日课程")
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundStyle(theme.inkDark)
                Spacer()
                Text("\(timedCourses.count) 节")
                    .font(.system(size: 12, weight: .semibold))
                    .monospacedDigit()
                    .foregroundStyle(theme.inkGray)
            }

            if timedCourses.isEmpty {
                Text("今天没有课程安排")
                    .font(.system(size: 13))
                    .foregroundStyle(theme.inkGray)
                    .frame(maxWidth: .infinity, alignment: .center)
                    .padding(.vertical, 8)
            } else {
                VStack(spacing: 0) {
                    ForEach(timedCourses) { item in
                        if item.id != timedCourses.first?.id {
                            Rectangle().fill(theme.hairline).frame(height: 0.5)
                        }
                        dashboardCourseRow(item)
                    }
                }
            }
        }
        .padding(14)
        .background(theme.card, in: RoundedRectangle(cornerRadius: 20, style: .continuous))
    }

    private func dashboardCourseRow(_ item: TimedCourse) -> some View {
        let course = item.course
        let palette = CourseColors.forName(course.name)
        let ongoing = nowMinutes >= item.start.startMinutes && nowMinutes < item.end.endMinutes
        let finished = nowMinutes >= item.end.endMinutes

        return HStack(alignment: .center, spacing: 10) {
            VStack(alignment: .trailing, spacing: 1) {
                Text(item.start.startText())
                    .font(.system(size: 13, weight: .semibold))
                    .monospacedDigit()
                    .foregroundStyle(ongoing ? theme.brand : theme.inkDark)
                Text(item.end.endText())
                    .font(.system(size: 10))
                    .monospacedDigit()
                    .foregroundStyle(theme.inkGray)
            }
            .frame(width: 44, alignment: .trailing)

            RoundedRectangle(cornerRadius: 2, style: .continuous)
                .fill(ongoing ? theme.brand : palette.dot)
                .frame(width: 3, height: 30)

            VStack(alignment: .leading, spacing: 2) {
                HStack(spacing: 6) {
                    Text(course.name)
                        .font(.system(size: 14, weight: .semibold))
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
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .padding(.vertical, 8)
        .opacity(finished ? 0.55 : 1)
    }

    private var dashboardTodoCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 6) {
                Text("待办")
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundStyle(theme.inkDark)
                if todoStore.pendingCount > 0 {
                    Text("\(todoStore.pendingCount)")
                        .font(.system(size: 10, weight: .semibold))
                        .monospacedDigit()
                        .foregroundStyle(.white)
                        .padding(.horizontal, 5)
                        .padding(.vertical, 1)
                        .background(theme.brand, in: Capsule())
                }
                Spacer()
                NavigationLink {
                    TodoListView()
                        .environmentObject(theme)
                        .environmentObject(todoStore)
                } label: {
                    Text(todoStore.items.isEmpty ? "查看全部 ›" : "查看全部（\(todoStore.items.count)）›")
                        .font(.system(size: 12.5, weight: .semibold))
                        .foregroundStyle(theme.brand)
                }
            }

            if todoStore.pending.isEmpty {
                Button {
                    showAdd = true
                } label: {
                    HStack {
                        Text("还没有待办，点此添加")
                            .font(.system(size: 13))
                            .foregroundStyle(theme.inkGray)
                        Spacer()
                        Text("+ 添加")
                            .font(.system(size: 13, weight: .semibold))
                            .foregroundStyle(theme.brand)
                    }
                    .padding(.vertical, 6)
                }
                .buttonStyle(.plain)
            } else {
                let shown = Array(todoStore.pending.prefix(3))
                VStack(spacing: 0) {
                    ForEach(shown) { todo in
                        if todo.id != shown.first?.id {
                            Rectangle().fill(theme.hairline).frame(height: 0.5)
                        }
                        TodoRowView(todo: todo) { todoStore.toggle(todo.id) }
                            .padding(.vertical, 4)
                            .contextMenu {
                                Button(role: .destructive) {
                                    todoStore.remove(ids: [todo.id])
                                } label: {
                                    Label("删除", systemImage: "trash")
                                }
                            }
                    }
                }
            }
        }
        .padding(14)
        .background(theme.card, in: RoundedRectangle(cornerRadius: 20, style: .continuous))
    }

    private var timedCourses: [TimedCourse] {
        todayCourses.compactMap { course in
            guard let start = periodTimes.first(where: { $0.period == course.startPeriod }),
                  let end = periodTimes.first(where: { $0.period == course.endPeriod })
            else { return nil }
            return TimedCourse(course: course, start: start, end: end)
        }
    }

    private var nextItem: TimedCourse? {
        timedCourses.first { $0.end.endMinutes > nowMinutes }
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
            if todoStore.pending.isEmpty {
                Text("还没有待办，点右上角 + 添加")
                    .font(.system(size: 13))
                    .foregroundStyle(theme.inkGray)
                    .frame(maxWidth: .infinity, alignment: .center)
                    .padding(.vertical, 8)
                    .listRowBackground(theme.card)
            } else {
                ForEach(Array(todoStore.pending.prefix(5))) { todo in
                    TodoRowView(todo: todo) { todoStore.toggle(todo.id) }
                        .listRowBackground(theme.card)
                        .swipeActions(edge: .trailing, allowsFullSwipe: true) {
                            Button(role: .destructive) {
                                todoStore.remove(ids: [todo.id])
                            } label: {
                                Label("删除", systemImage: "trash")
                            }
                        }
                }
            }

            NavigationLink {
                TodoListView()
                    .environmentObject(theme)
                    .environmentObject(todoStore)
            } label: {
                HStack {
                    Text(todoStore.items.isEmpty ? "查看全部待办" : "查看全部待办（\(todoStore.items.count)）")
                        .font(.system(size: 13.5, weight: .medium))
                        .foregroundStyle(theme.brand)
                    Spacer()
                }
            }
            .listRowBackground(theme.card)
        } header: {
            HStack {
                Text("待办")
                if todoStore.pendingCount > 0 {
                    Text("\(todoStore.pendingCount)")
                        .font(.system(size: 10, weight: .semibold))
                        .foregroundStyle(.white)
                        .padding(.horizontal, 5)
                        .padding(.vertical, 1)
                        .background(theme.brand, in: Capsule())
                }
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
}

private struct TimedCourse: Identifiable {
    let course: CourseBlock
    let start: PeriodTime
    let end: PeriodTime
    var id: String { course.id }
}

