import SwiftUI

/// 工具箱 Tab：学业计算类工具的入口。
///
/// 所有计算全部在本机离线完成，不联网、不上传任何数据。
struct ToolsScreen: View {

    @EnvironmentObject private var theme: ThemeManager

    var body: some View {
        NavigationStack {
            List {
                Section {
                    navRow(
                        "二课学分", "checkmark.seal.fill",
                        "六类学分录入、等级与换算分",
                        destination: ErkeGradeView()
                    )

                    navRow(
                        "体测成绩", "figure.run",
                        "七项成绩按国家标准评分",
                        destination: TizhiGradeView()
                    )

                    navRow(
                        "综合素质测评", "chart.bar.doc.horizontal.fill",
                        "德育 · 学业 · 发展三维加权",
                        destination: ComprehensiveScoreView()
                    )
                } header: {
                    Text("学业计算")
                } footer: {
                    Text("全部在本机离线计算，输入内容不会上传。")
                }
            }
            .listStyle(.insetGrouped)
            .scrollContentBackground(.hidden)
            .background(theme.backgroundGradient.ignoresSafeArea())
            .navigationTitle("工具箱")
            .navigationBarTitleDisplayMode(.large)
        }
    }

    @ViewBuilder
    private func navRow<D: View>(
        _ title: String,
        _ symbol: String,
        _ subtitle: String,
        destination: D
    ) -> some View {
        NavigationLink {
            destination
        } label: {
            HStack(spacing: 12) {
                Image(systemName: symbol)
                    .font(.system(size: 14, weight: .semibold))
                    .foregroundStyle(theme.brand)
                    .frame(width: 30, height: 30)
                    .background(
                        theme.brandSoft,
                        in: RoundedRectangle(cornerRadius: 8, style: .continuous)
                    )

                VStack(alignment: .leading, spacing: 2) {
                    Text(title)
                        .font(.system(size: 15, weight: .medium))
                        .foregroundStyle(theme.inkDark)
                    Text(subtitle)
                        .font(.system(size: 11))
                        .foregroundStyle(theme.inkGray)
                }
            }
            .padding(.vertical, 3)
        }
        .listRowBackground(theme.card)
    }
}
