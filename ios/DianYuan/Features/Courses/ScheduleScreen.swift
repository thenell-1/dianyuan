import SwiftUI

/// 课程 Tab：课表周视图。
///
/// 顶部是周次切换条，主体是一张圆角课表卡片。
/// 左右滑动课表卡片切换上一周/下一周，点课程卡弹出详情。
struct ScheduleScreen: View {

    @EnvironmentObject private var theme: ThemeManager

    /// 当前查看的周次
    @State private var week: Int = DemoSchedule.currentWeek()

    /// 同一层级只能挂一个 sheet，用枚举统一管理
    private enum ActiveSheet: Identifiable {
        case course(CourseBlock)
        case weekPicker

        var id: String {
            switch self {
            case .course(let c): return "course-\(c.stableKey)"
            case .weekPicker:    return "week-picker"
            }
        }
    }

    @State private var activeSheet: ActiveSheet?

    private let periodTimes = defaultPeriodTimes()
    private let totalWeeks = DemoSchedule.weekCount

    /// 外层课表卡片圆角
    private static let cardCorner: CGFloat = 22

    private var weekCourses: [CourseBlock] {
        DemoSchedule.courses(inWeek: week)
    }

    private var weekStart: Date {
        DemoSchedule.weekStart(of: week)
    }

    private var todayWeek: Int {
        DemoSchedule.currentWeek()
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 12) {
                    weekBar
                    if weekCourses.isEmpty { emptyHint }
                    gridCard
                }
                .padding(.horizontal, 12)
                .padding(.bottom, 16)
            }
            .scrollIndicators(.hidden)
            .background(theme.backgroundGradient.ignoresSafeArea())
            .navigationTitle("课程")
            .navigationBarTitleDisplayMode(.large)
        }
        .sheet(item: $activeSheet) { sheet in
            switch sheet {
            case .course(let course):
                CourseDetailSheet(course: course, periodTimes: periodTimes, week: week)
                    .environmentObject(theme)
            case .weekPicker:
                weekPicker
                    .environmentObject(theme)
            }
        }
    }

    // MARK: - 周次切换条

    private var weekBar: some View {
        HStack(spacing: 8) {
            Button {
                activeSheet = .weekPicker
            } label: {
                HStack(spacing: 4) {
                    Text("第 \(week) 周")
                        .font(.system(size: 15, weight: .semibold))
                    Image(systemName: "chevron.down")
                        .font(.system(size: 10, weight: .semibold))
                }
                .foregroundStyle(theme.brand)
                .padding(.horizontal, 11)
                .padding(.vertical, 6)
                .background(theme.brandSoft.opacity(0.75), in: Capsule())
            }
            .buttonStyle(.plain)

            Text(termLabel)
                .font(.system(size: 11))
                .foregroundStyle(theme.inkGray)
                .lineLimit(1)
                .frame(maxWidth: .infinity, alignment: .leading)

            Button {
                step(to: todayWeek)
            } label: {
                Text("今天")
                    .font(.system(size: 12, weight: .medium))
                    .foregroundStyle(theme.inkDark)
                    .padding(.horizontal, 10)
                    .padding(.vertical, 5)
                    .background(theme.glassElevated, in: Capsule())
                    .overlay {
                        Capsule().strokeBorder(theme.hairline, lineWidth: 0.6)
                    }
            }
            .buttonStyle(.plain)
            .disabled(week == todayWeek)
            .opacity(week == todayWeek ? 0.45 : 1)
        }
        .padding(.horizontal, 4)
        .padding(.top, 2)
    }

    private var termLabel: String {
        let t = DemoSchedule.term
        return "\(t.xnm % 100)-\((t.xnm + 1) % 100) 学年 第\(t.term)学期"
    }

    /// 期末周 / 假期提示：网格照常显示，只在顶部给一句说明，不遮挡课表
    private var emptyHint: some View {
        HStack(spacing: 8) {
            Image(systemName: "moon.zzz")
                .font(.system(size: 13))
            Text("本周暂无课程安排")
                .font(.system(size: 12))
            Spacer(minLength: 0)
        }
        .foregroundStyle(theme.inkGray)
        .padding(.horizontal, 12)
        .padding(.vertical, 9)
        .background(theme.card, in: RoundedRectangle(cornerRadius: 12, style: .continuous))
        .overlay {
            RoundedRectangle(cornerRadius: 12, style: .continuous)
                .strokeBorder(theme.hairline, lineWidth: 0.6)
        }
    }

    // MARK: - 课表卡片

    private var gridCard: some View {
        ScheduleWeekGrid(
            courses: weekCourses,
            weekStart: weekStart,
            today: CampusCalendar.today(),
            periodTimes: periodTimes,
            onSelect: { activeSheet = .course($0) }
        )
        .id(week)
        .background(theme.glassSurface)
        .clipShape(RoundedRectangle(cornerRadius: Self.cardCorner, style: .continuous))
        .overlay {
            RoundedRectangle(cornerRadius: Self.cardCorner, style: .continuous)
                .strokeBorder(theme.glassEdge, lineWidth: 0.8)
        }
        .animation(.easeInOut(duration: 0.18), value: week)
        .simultaneousGesture(
            DragGesture(minimumDistance: 30)
                .onEnded { value in
                    // 只在明显水平滑动时切周，避免与纵向滚动打架
                    let dx = value.translation.width
                    let dy = value.translation.height
                    guard abs(dx) > 50, abs(dx) > abs(dy) * 1.5 else { return }
                    step(to: week + (dx < 0 ? 1 : -1))
                }
        )
    }

    private func step(to target: Int) {
        let next = min(max(target, 1), totalWeeks)
        guard next != week else { return }
        withAnimation(.easeInOut(duration: 0.18)) {
            week = next
        }
    }

    // MARK: - 周次选择

    private var weekPicker: some View {
        NavigationStack {
            ScrollView {
                LazyVGrid(
                    columns: Array(repeating: GridItem(.flexible(), spacing: 8), count: 5),
                    spacing: 8
                ) {
                    ForEach(1...totalWeeks, id: \.self) { w in
                        Button {
                            activeSheet = nil
                            step(to: w)
                        } label: {
                            VStack(spacing: 1) {
                                Text("\(w)")
                                    .font(.system(size: 15, weight: .semibold))
                                if w == todayWeek {
                                    Text("本周")
                                        .font(.system(size: 8))
                                }
                            }
                            .frame(maxWidth: .infinity)
                            .frame(height: 46)
                            .foregroundStyle(w == week ? Color.white : theme.inkDark)
                            .background(
                                w == week ? theme.brand : theme.card,
                                in: RoundedRectangle(cornerRadius: 12, style: .continuous)
                            )
                            .overlay {
                                if w != week {
                                    RoundedRectangle(cornerRadius: 12, style: .continuous)
                                        .strokeBorder(theme.hairline, lineWidth: 0.6)
                                }
                            }
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(16)
            }
            .background(theme.sheet)
            .navigationTitle("选择周次")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button("关闭") { activeSheet = nil }
                }
            }
        }
        .presentationDetents([.medium, .large])
        .presentationDragIndicator(.visible)
        .presentationBackground(theme.sheet)
    }
}
