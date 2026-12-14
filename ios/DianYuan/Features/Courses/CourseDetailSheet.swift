import SwiftUI

/// 课程详情。
///
/// 顶部用课程自己的配色和课名首字做标识，与课表里的色块一一对应，
/// 让用户一眼确认「点对了哪门课」；下方逐行列出教务口径的全部字段。
struct CourseDetailSheet: View {

    let course: CourseBlock
    let periodTimes: [PeriodTime]
    /// 当前查看的周次，用于标注本周是否有课
    let week: Int

    @EnvironmentObject private var theme: ThemeManager
    @EnvironmentObject private var adjustmentStore: AdjustmentStore
    @Environment(\.dismiss) private var dismiss

    @State private var showAdjustment = false
    @State private var showRevokedAlert = false

    private static let dayNames = ["周一", "周二", "周三", "周四", "周五", "周六", "周日"]

    private var palette: CoursePalette { CourseColors.forName(course.name) }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 20) {
                    titleBlock
                    infoBlock
                    if !course.weeksText.isEmpty {
                        Text(course.weeksText)
                            .font(.footnote)
                            .foregroundStyle(theme.inkGray)
                    }
                    adjustmentSection
                    CourseNotesSection(courseName: course.name)
                }
                .padding(.horizontal, 20)
                .padding(.top, 8)
                .padding(.bottom, 32)
            }
            .background(theme.sheet)
            .navigationTitle("课程详情")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button("完成") { dismiss() }
                        .fontWeight(.medium)
                }
            }
        }
        .presentationDetents([.medium, .large])
        .presentationDragIndicator(.visible)
        .presentationBackground(theme.sheet)
        .sheet(isPresented: $showAdjustment) {
            AdjustmentSheet(course: course, week: week, maxPeriod: periodTimes.count)
                .environmentObject(theme)
                .environmentObject(adjustmentStore)
        }
        .alert("已撤销该调整", isPresented: $showRevokedAlert) {
            Button("好", role: .cancel) {}
        }
    }

    // MARK: - 临时调课

    private var matchedAdjustments: [ScheduleAdjustment] {
        CourseAdjustmentMatch.matching(adjustmentStore.adjustments, course: course, week: week)
    }

    private var adjustmentSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 8) {
                Text("临时调课")
                    .font(.system(size: 14, weight: .semibold))
                    .foregroundStyle(theme.inkDark)
                Text("第 \(week) 周")
                    .font(.system(size: 11.5))
                    .foregroundStyle(theme.inkGray)
                Spacer(minLength: 0)
                Button {
                    showAdjustment = true
                } label: {
                    HStack(spacing: 3) {
                        Image(systemName: "arrow.triangle.2.circlepath")
                            .font(.system(size: 10, weight: .bold))
                        Text("调整")
                            .font(.system(size: 12, weight: .semibold))
                    }
                    .foregroundStyle(theme.brand)
                    .padding(.horizontal, 10)
                    .padding(.vertical, 5)
                    .background(theme.brandSoft.opacity(0.75), in: Capsule())
                }
                .buttonStyle(.plain)
            }

            if !matchedAdjustments.isEmpty {
                VStack(spacing: 0) {
                    ForEach(matchedAdjustments.indices, id: \.self) { index in
                        let adjustment = matchedAdjustments[index]
                        HStack(alignment: .center, spacing: 8) {
                            Image(systemName: "calendar.badge.exclamationmark")
                                .font(.system(size: 12))
                                .foregroundStyle(theme.brand)
                            Text(adjustmentDesc(adjustment))
                                .font(.system(size: 12.5))
                                .foregroundStyle(theme.inkDark)
                                .fixedSize(horizontal: false, vertical: true)
                            Spacer(minLength: 0)
                            Button("撤销") {
                                adjustmentStore.remove(adjustment)
                                showRevokedAlert = true
                            }
                            .font(.system(size: 12, weight: .medium))
                            .foregroundStyle(theme.danger)
                            .buttonStyle(.plain)
                        }
                        .padding(.horizontal, 12)
                        .padding(.vertical, 10)
                        if index < matchedAdjustments.count - 1 {
                            divider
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
    }

    // MARK: - 标题区

    private var titleBlock: some View {
        HStack(alignment: .top, spacing: 14) {
            // 课名首字色块：与课表内课程卡同色系
            Text(String(course.name.prefix(1)))
                .font(.system(size: 25, weight: .bold))
                .foregroundStyle(palette.title)
                .frame(width: 58, height: 58)
                .background(
                    palette.container,
                    in: RoundedRectangle(cornerRadius: 17, style: .continuous)
                )

            VStack(alignment: .leading, spacing: 5) {
                Text(course.name)
                    .font(.system(size: 19, weight: .bold))
                    .foregroundStyle(theme.inkDark)
                    .fixedSize(horizontal: false, vertical: true)

                Text(subtitle)
                    .font(.system(size: 13))
                    .foregroundStyle(theme.inkMid)
                    .lineLimit(1)

                weekBadge
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }

    private var subtitle: String {
        let teacher = course.teacher.isEmpty ? "教师待定" : course.teacher
        let place = course.place.isEmpty ? "教室待定" : course.place
        return "\(teacher) · \(place)"
    }

    /// 本周是否有课：避免用户翻到某一周却看不到这门课而困惑
    private var weekBadge: some View {
        let hasClass = course.coversWeek(week)
        return Text(hasClass ? "第 \(week) 周有课" : "第 \(week) 周无课")
            .font(.system(size: 11, weight: .medium))
            .foregroundStyle(hasClass ? theme.brand : theme.inkGray)
            .padding(.horizontal, 8)
            .padding(.vertical, 3)
            .background(
                (hasClass ? theme.brandSoft : theme.hairline.opacity(0.5)),
                in: Capsule()
            )
    }

    // MARK: - 信息区

    private var infoBlock: some View {
        VStack(spacing: 0) {
            row("clock", "时间", timeText)
            divider
            row("calendar", "周次", course.weeksText.isEmpty ? course.weeks.map(String.init).joined(separator: "、") : course.weeksText)
            divider
            row("mappin.and.ellipse", "地点", course.place.isEmpty ? "—" : course.place)
            divider
            row("person", "教师", course.teacher.isEmpty ? "—" : course.teacher)
            divider
            row("building.2", "校区", course.campus.isEmpty ? "—" : course.campus)
            divider
            row("graduationcap", "教学班", course.className.isEmpty ? "—" : course.className)
        }
        .background(
            theme.card,
            in: RoundedRectangle(cornerRadius: 16, style: .continuous)
        )
    }

    private var divider: some View {
        Rectangle()
            .fill(theme.hairline)
            .frame(height: 0.5)
            .padding(.leading, 44)
    }

    private func row(_ symbol: String, _ label: String, _ value: String) -> some View {
        HStack(alignment: .firstTextBaseline, spacing: 10) {
            Image(systemName: symbol)
                .font(.system(size: 13))
                .foregroundStyle(theme.brand)
                .frame(width: 22, alignment: .center)

            Text(label)
                .font(.system(size: 13))
                .foregroundStyle(theme.inkGray)
                .frame(width: 56, alignment: .leading)

            Text(value)
                .font(.system(size: 13.5))
                .foregroundStyle(theme.inkDark)
                .frame(maxWidth: .infinity, alignment: .leading)
                .fixedSize(horizontal: false, vertical: true)
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 11)
    }

    /// 时间：周几 + 起止钟点 + 节次区间
    private var timeText: String {
        let start = periodTimes.first { $0.period == course.startPeriod }?.startText() ?? ""
        let end = periodTimes.first { $0.period == course.endPeriod }?.endText() ?? ""
        let day = (1...7).contains(course.dayOfWeek) ? Self.dayNames[course.dayOfWeek - 1] : "—"
        let span = course.endPeriod <= course.startPeriod
            ? "第\(course.startPeriod)节"
            : "\(course.startPeriod)-\(course.endPeriod)节"
        let clock = (start.isEmpty || end.isEmpty) ? "" : " \(start)–\(end)"
        return "\(day)\(clock)（\(span)）"
    }
}
