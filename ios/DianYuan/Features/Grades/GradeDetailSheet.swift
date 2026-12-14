import SwiftUI

/// 单科成绩详情。
///
/// 顶部沿用课程配色与课名首字，和课表里的色块对得上；
/// 下方列出教务口径的全部分项（综合 / 平时 / 期末 / 绩点 / 学分 / 学期）。
struct GradeDetailSheet: View {

    let entry: GradeEntry
    /// 所属学期，未知时为空
    let spec: TermSpec?

    @EnvironmentObject private var theme: ThemeManager
    @Environment(\.dismiss) private var dismiss

    private var palette: CoursePalette { CourseColors.forName(entry.course) }
    private var failed: Bool { GradeStats.isFailed(entry) }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 20) {
                    titleBlock
                    infoBlock
                    Text("成绩由学校教务系统提供，仅保存在本机，供本人查询。")
                        .font(.system(size: 11.5))
                        .foregroundStyle(theme.inkGray)
                        .fixedSize(horizontal: false, vertical: true)
                }
                .padding(.horizontal, 20)
                .padding(.top, 8)
                .padding(.bottom, 32)
            }
            .background(theme.sheet)
            .navigationTitle("成绩详情")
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
    }

    // MARK: - 标题区

    private var titleBlock: some View {
        HStack(alignment: .top, spacing: 14) {
            Text(String(entry.course.prefix(1)))
                .font(.system(size: 25, weight: .bold))
                .foregroundStyle(palette.title)
                .frame(width: 58, height: 58)
                .background(palette.container, in: RoundedRectangle(cornerRadius: 17, style: .continuous))

            VStack(alignment: .leading, spacing: 5) {
                Text(entry.course)
                    .font(.system(size: 19, weight: .bold))
                    .foregroundStyle(theme.inkDark)
                    .fixedSize(horizontal: false, vertical: true)

                Text("\(entry.type) · \(Self.decimal(entry.credits, 1)) 学分")
                    .font(.system(size: 13))
                    .foregroundStyle(theme.inkMid)
                    .lineLimit(1)

                Text(failed ? "不及格" : "已通过")
                    .font(.system(size: 11, weight: .medium))
                    .foregroundStyle(failed ? theme.danger : theme.brand)
                    .padding(.horizontal, 8)
                    .padding(.vertical, 3)
                    .background(
                        (failed ? theme.danger.opacity(0.12) : theme.brandSoft),
                        in: Capsule()
                    )
            }
            .frame(maxWidth: .infinity, alignment: .leading)

            VStack(spacing: 1) {
                Text(Self.decimal(entry.score, 0))
                    .font(.system(size: 30, weight: .bold))
                    .monospacedDigit()
                    .foregroundStyle(failed ? theme.danger : theme.inkDark)
                Text("综合成绩")
                    .font(.system(size: 10))
                    .foregroundStyle(theme.inkGray)
            }
        }
    }

    // MARK: - 分项

    private var infoBlock: some View {
        VStack(spacing: 0) {
            row("rosette", "综合成绩", Self.decimal(entry.score, 0) + " 分")
            divider
            row("square.and.pencil", "平时分", optional(entry.courseworkScore))
            divider
            row("doc.text", "期末分", optional(entry.finalScore))
            divider
            row("chart.bar", "绩点", Self.decimal(entry.gpa, 1))
            divider
            row("creditcard", "学分", Self.decimal(entry.credits, 1))
            divider
            row("calendar", "学期", spec?.label ?? "—")
        }
        .background(theme.card, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
    }

    private func optional(_ value: Double?) -> String {
        guard let value else { return "教务未提供" }
        return Self.decimal(value, 0) + " 分"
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
                .frame(width: 62, alignment: .leading)

            Text(value)
                .font(.system(size: 13.5))
                .foregroundStyle(theme.inkDark)
                .frame(maxWidth: .infinity, alignment: .leading)
                .fixedSize(horizontal: false, vertical: true)
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 11)
    }

    private static func decimal(_ value: Double, _ digits: Int) -> String {
        String(format: "%.\(digits)f", value)
    }
}
