import SwiftUI

/// 课表周视图网格。
///
/// 布局口径与 Android `ScheduleGrid` 一致（行高、左列宽、表头高、按节次绝对定位），
/// 视觉按 iOS 原生风格重做：更柔和的网格线、连续圆角课程卡、系统字体层级。
struct ScheduleWeekGrid: View {

    // MARK: 布局常量（改这里即可整体缩放课表密度）
    /// 单节行高
    static let rowHeight: CGFloat = 46
    /// 左侧节次轴宽度
    static let leftColumn: CGFloat = 44
    /// 顶部星期表头高度
    static let headerHeight: CGFloat = 52
    /// 课程卡圆角：独立使用的形状，不受外层容器圆角约束
    private static let cardCorner: CGFloat = 9

    let courses: [CourseBlock]
    /// 本视图呈现的那一周的周一
    let weekStart: Date
    /// 今天（不在本周时为 nil，由父视图传入）
    let today: Date?
    let periodTimes: [PeriodTime]
    let onSelect: (CourseBlock) -> Void

    @EnvironmentObject private var theme: ThemeManager

    /// 网格至少铺满作息表全部节次；有课程占用更靠后的节次时自动延长
    private var maxPeriod: Int {
        max(periodTimes.count, courses.map(\.endPeriod).max() ?? 0, 11)
    }

    private static let dayNames = ["一", "二", "三", "四", "五", "六", "日"]
    private static let monthEN = ["JAN", "FEB", "MAR", "APR", "MAY", "JUN",
                                  "JUL", "AUG", "SEP", "OCT", "NOV", "DEC"]

    var body: some View {
        VStack(spacing: 0) {
            header
            grid
        }
    }

    // MARK: - 表头：月份交叉角 + 星期日期行

    private var header: some View {
        HStack(spacing: 0) {
            // 交叉角：月份数字叠英文缩写，强调色
            VStack(spacing: -1) {
                Text("\(monthOf(weekStart))")
                    .font(.system(size: 19, weight: .bold))
                    .foregroundStyle(theme.brand)
                Text(Self.monthEN[monthOf(weekStart) - 1])
                    .font(.system(size: 7.5, weight: .medium))
                    .tracking(1)
                    .foregroundStyle(theme.brand.opacity(0.6))
            }
            .frame(width: Self.leftColumn)

            ForEach(0..<7, id: \.self) { i in
                let date = dayDate(i)
                let isToday = today.map { CampusCalendar.daysBetween($0, date) == 0 } ?? false
                let isWeekend = i >= 5
                VStack(spacing: 2) {
                    Text("周" + Self.dayNames[i])
                        .font(.system(size: 10.5, weight: isToday ? .bold : .medium))
                    Text("\(dayNumber(date))")
                        .font(.system(size: 8, weight: isToday ? .semibold : .regular))
                        .foregroundStyle(
                            isToday ? theme.brand
                                : (isWeekend ? theme.brand.opacity(0.75) : theme.inkGray)
                        )
                    Circle()
                        .fill(isToday ? theme.brand : theme.inkGray.opacity(0.3))
                        .frame(width: 3, height: 3)
                }
                .foregroundStyle(
                    isToday ? theme.brand
                        : (isWeekend ? theme.brand.opacity(0.85) : theme.inkMid)
                )
                .frame(maxWidth: .infinity)
                .frame(height: Self.headerHeight)
                .background(isToday ? theme.brandSoft.opacity(0.55) : Color.clear)
            }
        }
        .frame(height: Self.headerHeight)
    }

    // MARK: - 主体网格

    private var grid: some View {
        GeometryReader { geo in
            let colWidth = max((geo.size.width - Self.leftColumn) / 7, 1)
            let bodyHeight = CGFloat(maxPeriod) * Self.rowHeight

            ZStack(alignment: .topLeading) {
                // 今日整列底衬
                if let col = todayColumn {
                    Rectangle()
                        .fill(theme.brandSoft.opacity(0.4))
                        .frame(width: colWidth, height: bodyHeight)
                        .offset(x: Self.leftColumn + CGFloat(col) * colWidth)
                }

                // 网格线：横线按节次切分，竖线按天切分
                Path { p in
                    for i in 0...maxPeriod {
                        let y = CGFloat(i) * Self.rowHeight
                        p.move(to: CGPoint(x: Self.leftColumn, y: y))
                        p.addLine(to: CGPoint(x: geo.size.width, y: y))
                    }
                    for i in 0...7 {
                        let x = Self.leftColumn + CGFloat(i) * colWidth
                        p.move(to: CGPoint(x: x, y: 0))
                        p.addLine(to: CGPoint(x: x, y: bodyHeight))
                    }
                }
                .stroke(theme.hairline.opacity(0.65), lineWidth: 0.5)

                // 左侧节次轴：节次号 + 开始时间
                VStack(spacing: 0) {
                    ForEach(periodTimes) { pt in
                        VStack(spacing: 1) {
                            Text("\(pt.period)")
                                .font(.system(size: 13, weight: .bold))
                                .foregroundStyle(theme.inkDark)
                            Text(pt.startText())
                                .font(.system(size: 8))
                                .foregroundStyle(theme.inkGray)
                        }
                        .frame(width: Self.leftColumn, height: Self.rowHeight)
                    }
                }

                // 课程卡：位置与高度严格由节次决定
                ForEach(courses) { course in
                    courseCard(course, colWidth: colWidth)
                }
            }
            .frame(width: geo.size.width, height: bodyHeight, alignment: .topLeading)
        }
        .frame(height: CGFloat(maxPeriod) * Self.rowHeight)
    }

    // MARK: - 课程卡

    private func courseCard(_ course: CourseBlock, colWidth: CGFloat) -> some View {
        let palette = CourseColors.forName(course.name)
        let span = max(course.endPeriod - course.startPeriod + 1, 1)
        let height = CGFloat(span) * Self.rowHeight - 6
        let adjusted = course.weeksText.hasPrefix("临时")

        return Button {
            onSelect(course)
        } label: {
            VStack(alignment: .leading, spacing: span == 1 ? 1 : 2) {
                Text(course.name)
                    .font(.system(size: span == 1 ? 9.5 : 10.5, weight: .semibold))
                    .foregroundStyle(palette.title)
                    .lineLimit(span == 1 ? 1 : 2)
                    .minimumScaleFactor(0.8)
                    .multilineTextAlignment(.leading)

                if !course.place.isEmpty {
                    Text(course.place)
                        .font(.system(size: 8.5))
                        .foregroundStyle(palette.body)
                        .lineLimit(1)
                        .minimumScaleFactor(0.8)
                }

                Spacer(minLength: 0)
            }
            .padding(.leading, 8)
            .padding(.trailing, 3)
            .padding(.vertical, span == 1 ? 3 : 5)
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
            .background(palette.container)
            .overlay(alignment: .leading) {
                // 左侧色条：课程身份标识，裁切在卡片圆角内
                Rectangle()
                    .fill(adjusted ? theme.brand : palette.dot)
                    .frame(width: 3)
            }
            .clipShape(RoundedRectangle(cornerRadius: Self.cardCorner, style: .continuous))
        }
        .buttonStyle(.plain)
        .frame(width: max(colWidth - 4, 1), height: height)
        .offset(
            x: Self.leftColumn + CGFloat(course.dayOfWeek - 1) * colWidth + 2,
            y: CGFloat(course.startPeriod - 1) * Self.rowHeight + 3
        )
        .accessibilityLabel("\(course.name)，\(course.place)，第\(course.startPeriod)到\(course.endPeriod)节")
    }

    // MARK: - 日期辅助

    private func monthOf(_ date: Date) -> Int {
        CampusCalendar.calendar.component(.month, from: date)
    }

    private func dayNumber(_ date: Date) -> Int {
        CampusCalendar.calendar.component(.day, from: date)
    }

    private func dayDate(_ index: Int) -> Date {
        CampusCalendar.calendar.date(byAdding: .day, value: index, to: weekStart) ?? weekStart
    }

    /// 今天落在本视图的哪一列（0=周一），不在本周返回 nil
    private var todayColumn: Int? {
        guard let today else { return nil }
        let offset = CampusCalendar.daysBetween(weekStart, today)
        return (0..<7).contains(offset) ? offset : nil
    }
}
