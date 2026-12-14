import SwiftUI

/// 成绩查询（工具箱 → 教务 → 成绩查询）。
///
/// 数据源是教务同步缓存 `TranscriptStore`，页面只读不写。
/// 顶部学期菜单决定统计口径；搜索与「只看不及格」只过滤下方列表，
/// 统计数字不跟着跳动，用户筛的时候不会误读成「总绩点掉了」。
struct GradesScreen: View {

    @EnvironmentObject private var theme: ThemeManager
    @EnvironmentObject private var scheduleStore: ScheduleStore
    @EnvironmentObject private var transcriptStore: TranscriptStore

    @State private var query = ""
    @State private var onlyFailed = false
    /// nil 表示「全部学期」
    @State private var selectedTerm: TermSpec?
    @State private var detail: GradeEntry?
    @State private var showSync = false

    private var groups: [SemesterGroup] { GradeStats.grouped(transcriptStore.transcript) }

    /// 选中学期若在重新同步后消失，自动退回「全部学期」，避免出现空白页
    private var activeTerm: TermSpec? {
        guard let term = selectedTerm else { return nil }
        return groups.contains { $0.spec == term } ? term : nil
    }

    private var scopeCourses: [GradeEntry] {
        guard let term = activeTerm else { return groups.flatMap(\.courses) }
        return groups.first { $0.spec == term }?.courses ?? []
    }

    private var visibleGroups: [SemesterGroup] {
        groups
            .filter { activeTerm == nil || $0.spec == activeTerm }
            .map { SemesterGroup(
                spec: $0.spec,
                courses: GradeStats.filter($0.courses, query: query, onlyFailed: onlyFailed)
            ) }
            .filter { !$0.courses.isEmpty }
    }

    private var visibleCount: Int { visibleGroups.reduce(0) { $0 + $1.courses.count } }

    var body: some View {
        ScrollView {
            VStack(spacing: 14) {
                termBar
                statsCard
                filterBar

                if transcriptStore.transcript == nil {
                    emptyCard
                } else if visibleGroups.isEmpty {
                    noResultCard
                } else {
                    ForEach(visibleGroups) { group in
                        semesterSection(group)
                    }
                }
            }
            .padding(.horizontal, 16)
            .padding(.top, 4)
            .padding(.bottom, 28)
        }
        .scrollIndicators(.hidden)
        .background(theme.backgroundGradient.ignoresSafeArea())
        .navigationTitle("成绩")
        .navigationBarTitleDisplayMode(.large)
        .searchable(text: $query, placement: .navigationBarDrawer(displayMode: .always), prompt: Text("搜索课程名或类型"))
        .sheet(item: $detail) { entry in
            GradeDetailSheet(entry: entry, spec: termSpec(of: entry))
                .environmentObject(theme)
        }
        .sheet(isPresented: $showSync) {
            JwxtSyncSheet()
                .environmentObject(theme)
                .environmentObject(scheduleStore)
                .environmentObject(transcriptStore)
        }
    }

    // MARK: - 学期与同步

    private var termBar: some View {
        HStack(spacing: 10) {
            Menu {
                Button {
                    selectedTerm = nil
                } label: {
                    Label("全部学期", systemImage: activeTerm == nil ? "checkmark" : "rectangle.stack")
                }
                ForEach(groups) { group in
                    Button {
                        selectedTerm = group.spec
                    } label: {
                        if group.spec == activeTerm {
                            Label(group.spec.label, systemImage: "checkmark")
                        } else {
                            Text(group.spec.label)
                        }
                    }
                }
            } label: {
                HStack(spacing: 4) {
                    Text(activeTerm?.shortLabel ?? "全部学期")
                        .font(.system(size: 14, weight: .semibold))
                    Image(systemName: "chevron.down")
                        .font(.system(size: 10, weight: .semibold))
                }
                .foregroundStyle(theme.brand)
                .padding(.horizontal, 12)
                .padding(.vertical, 7)
                .background(theme.brandSoft.opacity(0.75), in: Capsule())
            }

            Spacer(minLength: 0)

            Button {
                showSync = true
            } label: {
                Text(transcriptStore.transcript == nil ? "去同步" : "更新成绩")
                    .font(.system(size: 12, weight: .medium))
                    .foregroundStyle(theme.inkDark)
                    .padding(.horizontal, 11)
                    .padding(.vertical, 6)
                    .background(theme.glassElevated, in: Capsule())
                    .overlay {
                        Capsule().strokeBorder(theme.hairline, lineWidth: 0.6)
                    }
            }
            .buttonStyle(.plain)
        }
        .padding(.horizontal, 4)
    }

    // MARK: - 统计

    private var statsCard: some View {
        VStack(spacing: 10) {
            HStack(alignment: .center, spacing: 0) {
                metric("加权绩点", Self.decimal(GradeStats.averageGpa(scopeCourses), digits: 2), primary: true)
                statDivider
                metric("加权均分", Self.decimal(GradeStats.weightedScore(scopeCourses), digits: 1))
                statDivider
                metric("总学分", Self.decimal(GradeStats.credits(scopeCourses), digits: 1))
            }
            Text(footnote)
                .font(.system(size: 11))
                .foregroundStyle(theme.inkGray)
                .lineLimit(1)
                .minimumScaleFactor(0.8)
        }
        .padding(.vertical, 14)
        .padding(.horizontal, 8)
        .frame(maxWidth: .infinity)
        .background(theme.card, in: RoundedRectangle(cornerRadius: 18, style: .continuous))
        .overlay {
            RoundedRectangle(cornerRadius: 18, style: .continuous)
                .strokeBorder(theme.hairline, lineWidth: 0.6)
        }
    }

    private var footnote: String {
        guard !scopeCourses.isEmpty else { return "尚无成绩数据" }
        let passed = GradeStats.passedCount(scopeCourses)
        let failed = GradeStats.failedCount(scopeCourses)
        let scope = activeTerm == nil ? "共 \(groups.count) 个学期" : "本学期"
        return "\(scope) · \(scopeCourses.count) 门 · 及格 \(passed) · 不及格 \(failed)"
    }

    private func metric(_ label: String, _ value: String, primary: Bool = false) -> some View {
        VStack(spacing: 3) {
            Text(value)
                .font(.system(size: primary ? 30 : 24, weight: .bold))
                .monospacedDigit()
                .foregroundStyle(primary ? theme.brand : theme.inkDark)
                .lineLimit(1)
                .minimumScaleFactor(0.7)
            Text(label)
                .font(.system(size: 11))
                .foregroundStyle(theme.inkGray)
                .lineLimit(1)
        }
        .frame(maxWidth: .infinity)
    }

    private var statDivider: some View {
        Rectangle()
            .fill(theme.hairline)
            .frame(width: 0.6, height: 36)
    }

    // MARK: - 筛选

    private var filterBar: some View {
        HStack(spacing: 8) {
            chip("全部", active: !onlyFailed) { onlyFailed = false }
            chip(failChipTitle, active: onlyFailed) { onlyFailed.toggle() }
            Spacer(minLength: 0)
            Text("\(visibleCount) 门")
                .font(.system(size: 11))
                .foregroundStyle(theme.inkGray)
        }
        .padding(.horizontal, 4)
    }

    private var failChipTitle: String {
        let count = GradeStats.failedCount(scopeCourses)
        return count > 0 ? "只看不及格 \(count)" : "只看不及格"
    }

    private func chip(_ title: String, active: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(title)
                .font(.system(size: 12.5, weight: active ? .semibold : .regular))
                .foregroundStyle(active ? theme.brand : theme.inkMid)
                .padding(.horizontal, 12)
                .padding(.vertical, 6)
                .background(active ? theme.brandSoft.opacity(0.9) : theme.glassElevated, in: Capsule())
                .overlay {
                    Capsule().strokeBorder(active ? theme.brandSoft : theme.hairline, lineWidth: 0.6)
                }
        }
        .buttonStyle(.plain)
    }

    // MARK: - 分组列表

    private func semesterSection(_ group: SemesterGroup) -> some View {
        VStack(alignment: .leading, spacing: 7) {
            HStack(alignment: .firstTextBaseline, spacing: 8) {
                Text(group.spec.label)
                    .font(.system(size: 13, weight: .semibold))
                    .foregroundStyle(theme.inkMid)
                Spacer(minLength: 0)
                Text(groupSummary(group.courses))
                    .font(.system(size: 11))
                    .monospacedDigit()
                    .foregroundStyle(theme.inkGray)
                    .lineLimit(1)
                    .minimumScaleFactor(0.8)
            }
            .padding(.horizontal, 4)

            VStack(spacing: 0) {
                ForEach(Array(group.courses.enumerated()), id: \.offset) { index, entry in
                    if index > 0 {
                        Rectangle()
                            .fill(theme.hairline)
                            .frame(height: 0.5)
                            .padding(.leading, 16)
                    }
                    Button {
                        detail = entry
                    } label: {
                        row(entry)
                    }
                    .buttonStyle(.plain)
                }
            }
            .background(theme.card, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
            .overlay {
                RoundedRectangle(cornerRadius: 16, style: .continuous)
                    .strokeBorder(theme.hairline, lineWidth: 0.6)
            }
        }
        .padding(.top, 2)
    }

    private func groupSummary(_ rows: [GradeEntry]) -> String {
        let credits = Self.decimal(GradeStats.credits(rows), digits: 1)
        let gpa = Self.decimal(GradeStats.averageGpa(rows), digits: 2)
        return "\(rows.count) 门 · \(credits) 学分 · GPA \(gpa)"
    }

    private func row(_ entry: GradeEntry) -> some View {
        let failed = GradeStats.isFailed(entry)
        return HStack(spacing: 12) {
            VStack(alignment: .leading, spacing: 3) {
                Text(entry.course)
                    .font(.system(size: 15, weight: .medium))
                    .foregroundStyle(theme.inkDark)
                    .lineLimit(2)
                    .multilineTextAlignment(.leading)

                HStack(spacing: 5) {
                    Text("\(entry.type) · \(Self.decimal(entry.credits, digits: 1)) 学分")
                        .font(.system(size: 11.5))
                        .foregroundStyle(theme.inkGray)
                    if failed {
                        Text("不及格")
                            .font(.system(size: 9.5, weight: .medium))
                            .foregroundStyle(theme.danger)
                            .padding(.horizontal, 5)
                            .padding(.vertical, 1)
                            .background(theme.danger.opacity(0.12), in: Capsule())
                    }
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)

            VStack(alignment: .trailing, spacing: 3) {
                Text(Self.decimal(entry.score, digits: 0))
                    .font(.system(size: 19, weight: .bold))
                    .monospacedDigit()
                    .foregroundStyle(failed ? theme.danger : theme.inkDark)
                Text("GPA \(Self.decimal(entry.gpa, digits: 1))")
                    .font(.system(size: 11))
                    .monospacedDigit()
                    .foregroundStyle(theme.inkGray)
            }

            Image(systemName: "chevron.right")
                .font(.system(size: 10, weight: .semibold))
                .foregroundStyle(theme.inkGray.opacity(0.55))
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 11)
        .contentShape(Rectangle())
    }

    // MARK: - 空态

    private var emptyCard: some View {
        VStack(spacing: 10) {
            Image(systemName: "chart.bar.doc.horizontal")
                .font(.system(size: 30))
                .foregroundStyle(theme.brand)
            Text("还没有成绩数据")
                .font(.system(size: 15, weight: .semibold))
                .foregroundStyle(theme.inkDark)
            Text("登录教务同步一次，就会按学期整理好全部成绩，并算出加权绩点与均分。")
                .font(.system(size: 12))
                .foregroundStyle(theme.inkGray)
                .multilineTextAlignment(.center)
                .fixedSize(horizontal: false, vertical: true)
                .padding(.horizontal, 8)
            Button {
                showSync = true
            } label: {
                Text("从教务同步成绩")
                    .font(.system(size: 13, weight: .semibold))
                    .foregroundStyle(.white)
                    .padding(.horizontal, 18)
                    .padding(.vertical, 9)
                    .background(theme.brand, in: Capsule())
            }
            .buttonStyle(.plain)
            .padding(.top, 2)
        }
        .padding(.vertical, 22)
        .padding(.horizontal, 16)
        .frame(maxWidth: .infinity)
        .background(theme.card, in: RoundedRectangle(cornerRadius: 18, style: .continuous))
        .overlay {
            RoundedRectangle(cornerRadius: 18, style: .continuous)
                .strokeBorder(theme.hairline, lineWidth: 0.6)
        }
    }

    private var noResultCard: some View {
        HStack(spacing: 8) {
            Image(systemName: "magnifyingglass")
                .font(.system(size: 13))
            Text(onlyFailed ? "没有不及格的课程" : "没有匹配的课程")
                .font(.system(size: 12))
            Spacer(minLength: 0)
        }
        .foregroundStyle(theme.inkGray)
        .padding(.horizontal, 14)
        .padding(.vertical, 12)
        .background(theme.card, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
        .overlay {
            RoundedRectangle(cornerRadius: 14, style: .continuous)
                .strokeBorder(theme.hairline, lineWidth: 0.6)
        }
    }

    // MARK: - 工具

    private func termSpec(of entry: GradeEntry) -> TermSpec? {
        groups.first { $0.courses.contains(entry) }?.spec
    }

    private static func decimal(_ value: Double, digits: Int) -> String {
        String(format: "%.\(digits)f", value)
    }
}

private extension TermSpec {
    /// 菜单里的紧凑写法：「2025-2026 学年 · 第1学期」
    var shortLabel: String { "\(xnm)-\(xnm + 1) 学年 · 第\(term)学期" }
}
