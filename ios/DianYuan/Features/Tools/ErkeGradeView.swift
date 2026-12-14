import SwiftUI

/// 二课学分计算。
///
/// 六类学分录入后实时算出总学分、等级与能否换算为学分成绩，
/// 未达标的类别会逐条列出还差多少。
struct ErkeGradeView: View {

    @EnvironmentObject private var theme: ThemeManager

    @State private var credits = ErkeCredits()

    private var result: ErkeResult { calcErke(credits) }

    var body: some View {
        Form {
            Section {
                creditField("思想成长", $credits.thought)
                creditField("工作实践", $credits.work)
                creditField("志愿公益", $credits.volunteer)
                creditField("文体活动", $credits.sports)
                creditField("职业技能", $credits.skill)
                creditField("其他类别", $credits.other)
            } header: {
                Text("六类学分")
            } footer: {
                Text("前四类每类至少 1 学分，职业技能与其他类别合计至少 2 学分，总学分至少 6 学分才算达标。")
            }

            Section("评定结果") {
                resultRow("总学分", fmtCredit(result.total))

                HStack {
                    Text("等级")
                    Spacer()
                    Text(result.grade)
                        .fontWeight(.semibold)
                        .foregroundStyle(gradeColor)
                }

                resultRow("评定口径", result.gradeHint)

                if let converted = result.converted {
                    resultRow("换算学分成绩", f2(converted))
                } else {
                    resultRow("换算学分成绩", "未达标，不可换算")
                }

                HStack {
                    Text("是否达标")
                    Spacer()
                    Text(result.fourTwoOk ? "已达标" : "未达标")
                        .fontWeight(.semibold)
                        .foregroundStyle(result.fourTwoOk ? theme.brand : .orange)
                }
            }

            if !result.missing.isEmpty {
                Section("还差这些") {
                    ForEach(result.missing, id: \.self) { item in
                        HStack(spacing: 8) {
                            Image(systemName: "exclamationmark.circle")
                                .font(.system(size: 12))
                                .foregroundStyle(.orange)
                            Text(item)
                                .font(.system(size: 13))
                        }
                    }
                }
            }
        }
        .scrollContentBackground(.hidden)
        .background(theme.backgroundGradient.ignoresSafeArea())
        .navigationTitle("二课学分")
        .navigationBarTitleDisplayMode(.inline)
    }

    private var gradeColor: Color {
        switch result.grade {
        case "不合格": return .orange
        case "合格":   return theme.inkMid
        default:       return theme.brand
        }
    }

    private func creditField(_ title: String, _ value: Binding<Double>) -> some View {
        HStack {
            Text(title)
            Spacer()
            TextField("0", value: value, format: .number)
                .keyboardType(.decimalPad)
                .multilineTextAlignment(.trailing)
                .frame(width: 76)
            Text("学分")
                .font(.system(size: 12))
                .foregroundStyle(theme.inkGray)
        }
    }

    private func resultRow(_ label: String, _ value: String) -> some View {
        HStack(alignment: .firstTextBaseline) {
            Text(label)
            Spacer()
            Text(value)
                .fontWeight(.medium)
                .foregroundStyle(theme.inkDark)
                .multilineTextAlignment(.trailing)
        }
    }
}
