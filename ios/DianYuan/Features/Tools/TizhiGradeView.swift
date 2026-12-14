import SwiftUI

/// 体测成绩计算。
///
/// 按《国家学生体质健康标准》把七项成绩换算成得分并加权求和；
/// 若已录入教务体育课成绩，则该成绩优先作为体测总分。
struct TizhiGradeView: View {

    @EnvironmentObject private var theme: ThemeManager

    @State private var input = TizhiInput()

    private var result: TizhiResult { evaluateTizhi(input) }

    private var isMale: Bool { input.gender != "female" }

    var body: some View {
        Form {
            Section("基本信息") {
                Picker("性别", selection: $input.gender) {
                    Text("男").tag("male")
                    Text("女").tag("female")
                }
                .pickerStyle(.segmented)

                Picker("评分标准", selection: $input.stage) {
                    Text("大一 / 大二").tag("lower")
                    Text("大三 / 大四").tag("upper")
                }
                .pickerStyle(.segmented)

                numberField("身高", $input.heightCm, unit: "cm")
                numberField("体重", $input.weightKg, unit: "kg")

                HStack {
                    Text("BMI")
                    Spacer()
                    Text(result.bmi > 0 ? f2(result.bmi) : "—")
                        .fontWeight(.medium)
                        .foregroundStyle(theme.inkDark)
                    Text("得分 \(result.bmiScore)")
                        .font(.system(size: 12))
                        .foregroundStyle(theme.inkGray)
                }
            }

            Section {
                numberField("肺活量", $input.vitalCapacity, unit: "ml")
                numberField("50 米跑", $input.sprint50, unit: "秒")
                numberField("坐位体前屈", $input.sitReach, unit: "cm")
                numberField("立定跳远", $input.jump, unit: "cm")
                numberField(isMale ? "引体向上" : "一分钟仰卧起坐", $input.pullUp, unit: "次")
                numberField(isMale ? "1000 米跑" : "800 米跑", $input.enduranceSec, unit: "秒")

                HStack {
                    Text("耐力跑折算")
                    Spacer()
                    Text(enduranceDisplay(input.enduranceSec))
                        .fontWeight(.medium)
                        .foregroundStyle(theme.inkDark)
                }
            } header: {
                Text("体测项目")
            } footer: {
                Text("耐力跑按秒录入，如 4 分 30 秒填 270。")
            }

            Section {
                numberField("教务体育课成绩", $input.overrideScore, unit: "分")
                numberField("体测总分（手动）", $input.manualTotal, unit: "分")
            } header: {
                Text("替代成绩")
            } footer: {
                Text("教务体育课成绩优先级最高；其次为手动录入的总分；都为空时按七项加权计算。")
            }

            Section("评分明细") {
                ForEach(result.items, id: \.key) { item in
                    HStack(spacing: 10) {
                        Text(item.name)
                            .font(.system(size: 13))
                            .frame(width: 84, alignment: .leading)

                        Text(item.display)
                            .font(.system(size: 12))
                            .foregroundStyle(theme.inkGray)
                            .frame(maxWidth: .infinity, alignment: .leading)

                        Text("\(item.score)")
                            .font(.system(size: 13, weight: .semibold))
                            .foregroundStyle(theme.inkDark)
                            .frame(width: 32, alignment: .trailing)

                        Text("×\(f2(item.weight))")
                            .font(.system(size: 11))
                            .foregroundStyle(theme.inkGray)
                            .frame(width: 46, alignment: .trailing)
                    }
                }
            }

            Section("结果") {
                HStack {
                    Text("体测总分")
                    Spacer()
                    Text(f2(result.total))
                        .font(.system(size: 17, weight: .bold))
                        .foregroundStyle(theme.brand)
                }

                HStack {
                    Text("等级")
                    Spacer()
                    Text(result.grade)
                        .fontWeight(.semibold)
                        .foregroundStyle(gradeColor)
                }

                if result.fromEdu {
                    resultNote("取自教务体育课成绩")
                } else if result.fromManual {
                    resultNote("取用手动录入的体测总分")
                } else {
                    resultNote("已填 \(result.filledCount) / \(result.items.count) 项")
                }

                if result.belowGraduation {
                    HStack(spacing: 8) {
                        Image(systemName: "exclamationmark.triangle")
                            .font(.system(size: 12))
                            .foregroundStyle(.orange)
                        Text("低于 50 分，可能影响毕业")
                            .font(.system(size: 12))
                            .foregroundStyle(.orange)
                    }
                }
            }
        }
        .scrollContentBackground(.hidden)
        .background(theme.backgroundGradient.ignoresSafeArea())
        .navigationTitle("体测成绩")
        .navigationBarTitleDisplayMode(.inline)
    }

    private var gradeColor: Color {
        switch result.grade {
        case "不及格": return .orange
        case "及格":   return theme.inkMid
        default:       return theme.brand
        }
    }

    private func resultNote(_ text: String) -> some View {
        Text(text)
            .font(.system(size: 12))
            .foregroundStyle(theme.inkGray)
    }

    private func numberField(_ title: String, _ value: Binding<Double>, unit: String) -> some View {
        HStack {
            Text(title)
            Spacer()
            TextField("0", value: value, format: .number)
                .keyboardType(.decimalPad)
                .multilineTextAlignment(.trailing)
                .frame(width: 76)
            Text(unit)
                .font(.system(size: 12))
                .foregroundStyle(theme.inkGray)
                .frame(width: 28, alignment: .leading)
        }
    }

    /// 耐力跑的秒数换算成「分′秒″」便于核对
    private func enduranceDisplay(_ sec: Double) -> String {
        guard sec > 0 else { return "—" }
        let total = Int(sec)
        return "\(total / 60)′\(total % 60)″"
    }
}
