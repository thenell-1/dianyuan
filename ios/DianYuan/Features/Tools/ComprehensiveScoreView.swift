import SwiftUI

/// 综合素质测评（综测）计算。
///
/// 按德育 / 学业 / 发展三维加权算出总分，并按优秀、良好、合格、不合格分档；
/// 德育不达标或一票否决会直接把结论压到不合格。
struct ComprehensiveScoreView: View {

    @EnvironmentObject private var theme: ThemeManager

    @State private var state = ComprehensiveState()
    @State private var showWeights = false
    @State private var showE42 = false

    private var result: ComprehensiveResult { calc(state) }

    var body: some View {
        Form {
            basicSection
            moralSection
            academicSection
            devSection
            e42Section
            weightsSection
            resultSection
        }
        .scrollContentBackground(.hidden)
        .background(theme.backgroundGradient.ignoresSafeArea())
        .navigationTitle("综合素质测评")
        .navigationBarTitleDisplayMode(.inline)
    }

    // MARK: - 基本信息

    private var basicSection: some View {
        Section("基本信息") {
            plainField("姓名", $state.name, placeholder: "选填")
            plainField("班级", $state.klass, placeholder: "选填")
            plainField("学年", $state.year, placeholder: "如 2025-2026")
        }
    }

    // MARK: - 德育

    private var moralSection: some View {
        Section {
            numberField("理想信念", $state.moral.b1, unit: "分")
            numberField("公民道德", $state.moral.b2, unit: "分")
            numberField("法治意识", $state.moral.b3, unit: "分")
            numberField("加分合计", $state.moral.add, unit: "分")
            numberField("扣分合计", $state.moral.sub, unit: "分")

            HStack {
                Text("德育得分")
                Spacer()
                Text(f2(result.moral))
                    .fontWeight(.semibold)
                    .foregroundStyle(result.moralOK ? theme.brand : .orange)
                Text(result.moralOK ? "达标" : "未达标")
                    .font(.system(size: 11))
                    .foregroundStyle(result.moralOK ? theme.inkGray : .orange)
            }
        } header: {
            Text("德育")
        } footer: {
            Text("三项基础分满分分别为 40 / 20 / 20，加上加分、扣分后为德育得分。")
        }
    }

    // MARK: - 学业

    private var academicSection: some View {
        Section {
            Picker("平均方式", selection: $state.acaMode) {
                Text("算术平均").tag("arith")
                Text("加权平均").tag("weight")
            }
            .pickerStyle(.segmented)

            ForEach(state.courses.indices, id: \.self) { index in
                courseRow(index)
            }
            .onDelete { offsets in
                state.courses.remove(atOffsets: offsets)
            }

            Button {
                state.courses.append(CourseRow())
            } label: {
                Label("添加课程", systemImage: "plus.circle.fill")
                    .font(.system(size: 14))
            }
        } header: {
            Text("学业")
        } footer: {
            Text("加权平均按学分加权；算术平均不看学分。留空的成绩不计入。")
        }
    }

    private func courseRow(_ index: Int) -> some View {
        HStack(spacing: 8) {
            TextField("课程名", text: $state.courses[index].name)
                .frame(maxWidth: .infinity)

            TextField("成绩", text: $state.courses[index].score)
                .keyboardType(.decimalPad)
                .multilineTextAlignment(.trailing)
                .frame(width: 52)

            TextField("学分", text: $state.courses[index].credit)
                .keyboardType(.decimalPad)
                .multilineTextAlignment(.trailing)
                .frame(width: 46)
        }
        .font(.system(size: 14))
    }

    // MARK: - 发展素质

    private var devSection: some View {
        Section {
            numberField("二课学分", $state.dev.a, unit: "学分")
            numberField("体测成绩", $state.dev.b, unit: "分")
            numberField("宿舍卫生均分", $state.dev.c, unit: "分")

            Toggle("一票否决", isOn: $state.veto)

            Picker("处分情况", selection: $state.punish) {
                Text("无").tag("none")
                Text("警告").tag("warn")
                Text("严重警告").tag("serious")
                Text("记过").tag("demerit")
            }
        } header: {
            Text("发展素质")
        } footer: {
            Text("二课学分会按倍数换算为 A 项得分，A / 体测 / 宿舍卫生三项按权重合成发展分。")
        }
    }

    // MARK: - 4+2 学分

    private var e42Section: some View {
        Section {
            DisclosureGroup("4+2 学分核对", isExpanded: $showE42) {
                e42Field("思想成长", $state.e42.thought)
                e42Field("工作实践", $state.e42.work)
                e42Field("志愿公益", $state.e42.volunteer)
                e42Field("文体活动", $state.e42.culture)
                e42Field("职业技能", $state.e42.skill)
                e42Field("其他类别", $state.e42.other)
            }
        } footer: {
            Text("用于核对「4+2」学分是否达标，不影响综测总分。")
        }
    }

    private func e42Field(_ title: String, _ value: Binding<String>) -> some View {
        HStack {
            Text(title)
            Spacer()
            TextField("学分", text: value)
                .keyboardType(.decimalPad)
                .multilineTextAlignment(.trailing)
                .frame(width: 70)
        }
        .font(.system(size: 14))
    }

    // MARK: - 权重与阈值

    private var weightsSection: some View {
        Section {
            DisclosureGroup("权重与阈值", isExpanded: $showWeights) {
                HStack {
                    Text("德育 / 学业 / 发展")
                        .font(.system(size: 13))
                    Spacer()
                    Text("\(state.w.moral) : \(state.w.aca) : \(state.w.dev)")
                        .font(.system(size: 13, weight: .medium))
                        .foregroundStyle(theme.inkDark)
                }

                stepperRow("德育权重", $state.w.moral)
                stepperRow("学业权重", $state.w.aca)
                stepperRow("发展权重", $state.w.dev)

                numberField("优秀线", $state.line.exc, unit: "分")
                numberField("良好线", $state.line.good, unit: "分")
                numberField("合格线", $state.line.pass, unit: "分")
                numberField("德育达标线", $state.line.moral, unit: "分")
                numberField("不及格线", $state.line.fail, unit: "分")

                numberField("二课换算倍数", $state.devMult, unit: "倍")
                Toggle("发展分封顶", isOn: $state.devCapOn)
                if state.devCapOn {
                    numberField("封顶值", $state.devCap, unit: "分")
                }
            }
        }
    }

    private func stepperRow(_ title: String, _ value: Binding<Int>) -> some View {
        Stepper(value: value, in: 0...100) {
            HStack {
                Text(title)
                    .font(.system(size: 13))
                Spacer()
                Text("\(value.wrappedValue)")
                    .font(.system(size: 13, weight: .medium))
                    .foregroundStyle(theme.inkDark)
            }
        }
    }

    // MARK: - 结果

    private var resultSection: some View {
        Section("结果") {
            HStack {
                Text("综合测评总分")
                    .font(.system(size: 14))
                Spacer()
                Text(f2(result.total))
                    .font(.system(size: 20, weight: .bold))
                    .foregroundStyle(result.vetoed ? .orange : theme.brand)
            }

            HStack {
                Text("等级")
                Spacer()
                Text(result.grade)
                    .fontWeight(.semibold)
                    .foregroundStyle(result.vetoed ? .orange : theme.inkDark)
            }

            resultRow("德育", "\(f2(result.moral)) 分")
            resultRow("学业", "\(f2(result.aca)) 分")
            resultRow(
                "发展",
                state.devCapOn
                    ? "\(f2(result.dev)) 分（原始 \(f2(result.devRaw))）"
                    : "\(f2(result.dev)) 分"
            )
            resultRow("已录成绩", "\(result.rows) 门")
            if result.fail > 0 {
                resultRow("不及格门数", "\(result.fail) 门")
            }

            if !result.gradeNote.isEmpty {
                Text(result.gradeNote)
                    .font(.system(size: 12))
                    .foregroundStyle(theme.inkGray)
            }
        }
    }

    private func resultRow(_ label: String, _ value: String) -> some View {
        HStack(alignment: .firstTextBaseline) {
            Text(label)
                .font(.system(size: 13))
            Spacer()
            Text(value)
                .font(.system(size: 13, weight: .medium))
                .foregroundStyle(theme.inkDark)
                .multilineTextAlignment(.trailing)
        }
    }

    // MARK: - 通用输入控件

    private func plainField(_ title: String, _ value: Binding<String>, placeholder: String) -> some View {
        HStack {
            Text(title)
            Spacer()
            TextField(placeholder, text: value)
                .multilineTextAlignment(.trailing)
                .frame(maxWidth: 180)
        }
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
}
