import SwiftUI

/// 我的 Tab：外观设置与关于信息。
///
/// 皮肤切换会立刻作用于全部页面：`ThemeManager` 的颜色都是按需派生的，
/// 换 `skinID` 后视图自动重绘。
struct ProfileScreen: View {

    @EnvironmentObject private var theme: ThemeManager
    @EnvironmentObject private var scheduleStore: ScheduleStore
    @EnvironmentObject private var transcriptStore: TranscriptStore

    @SwiftUI.AppStorage("dianyuan.day.newLayout") private var dayNewLayout = true
    @State private var showSync = false
    @State private var showLogoutConfirm = false

    var body: some View {
        NavigationStack {
            List {
                jwxtSection
                appearanceSection
                aboutSection
            }
            .listStyle(.insetGrouped)
            .scrollContentBackground(.hidden)
            .background(theme.backgroundGradient.ignoresSafeArea())
            .navigationTitle("我的")
            .navigationBarTitleDisplayMode(.large)
        }
        .sheet(isPresented: $showSync) {
            JwxtSyncSheet()
                .environmentObject(theme)
                .environmentObject(scheduleStore)
                .environmentObject(transcriptStore)
        }
        .confirmationDialog("退出教务登录？", isPresented: $showLogoutConfirm, titleVisibility: .visible) {
            Button("清除登录状态与缓存", role: .destructive) {
                Task { @MainActor in
                    await JwxtSession.shared.clearSession()
                    scheduleStore.clear()
                    transcriptStore.clear()
                }
            }
            Button("取消", role: .cancel) {}
        } message: {
            Text("清除后课表会回到示例数据，下次同步需要重新登录。")
        }
    }

    // MARK: - 教务同步

    private var jwxtSection: some View {
        Section {
            Button {
                showSync = true
            } label: {
                HStack(spacing: 12) {
                    Image(systemName: "arrow.triangle.2.circlepath")
                        .font(.system(size: 15, weight: .medium))
                        .foregroundStyle(theme.brand)
                        .frame(width: 22)
                    VStack(alignment: .leading, spacing: 2) {
                        Text("同步教务数据")
                            .font(.system(size: 14, weight: .medium))
                            .foregroundStyle(theme.inkDark)
                        Text(scheduleStore.isDemo ? "当前显示示例课表，登录后可同步真实数据" : "已同步，可再次更新课表与成绩")
                            .font(.system(size: 11))
                            .foregroundStyle(theme.inkGray)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                    Spacer(minLength: 0)
                    Image(systemName: "chevron.right")
                        .font(.system(size: 11, weight: .semibold))
                        .foregroundStyle(theme.inkGray.opacity(0.7))
                }
                .padding(.vertical, 2)
            }
            .buttonStyle(.plain)
            .listRowBackground(theme.card)

            infoRow("课表", scheduleStatus)
            infoRow("成绩", gradeStatus)

            if !scheduleStore.isDemo || transcriptStore.transcript != nil {
                Button("退出教务登录", role: .destructive) {
                    showLogoutConfirm = true
                }
                .listRowBackground(theme.card)
            }
        } header: {
            Text("教务")
        } footer: {
            Text("学号与密码只在学校教务页面内输入，App 不保存账号密码；登录状态保存在系统网页 Cookie 中，可随时清除。")
        }
    }

    private var scheduleStatus: String {
        guard !scheduleStore.isDemo else { return "示例数据" }
        let text = "\(scheduleStore.courseCount) 门 · 共 \(scheduleStore.weekCount) 周"
        guard let date = scheduleStore.fetchedAt else { return text }
        return "\(text) · \(Self.dateText(date))"
    }

    private var gradeStatus: String {
        guard transcriptStore.transcript != nil else { return "未同步" }
        let text = "\(transcriptStore.semesterCount) 个学期 · \(transcriptStore.totalCourses) 门"
        guard let date = transcriptStore.fetchedAt else { return text }
        return "\(text) · \(Self.dateText(date))"
    }

    private static func dateText(_ date: Date) -> String {
        let formatter = DateFormatter()
        formatter.calendar = CampusCalendar.calendar
        formatter.timeZone = CampusCalendar.calendar.timeZone
        formatter.locale = Locale(identifier: "zh_CN")
        formatter.dateFormat = "M月d日 HH:mm"
        return formatter.string(from: date)
    }

    // MARK: - 外观

    private var appearanceSection: some View {
        Section {
            LazyVGrid(
                columns: Array(repeating: GridItem(.flexible(), spacing: 10), count: 4),
                spacing: 12
            ) {
                ForEach(Skins.all) { skin in
                    skinCell(skin)
                }
            }
            .padding(.vertical, 6)
            .listRowBackground(theme.card)

            Picker("深色模式", selection: $theme.isDark) {
                Text("跟随浅色").tag(false)
                Text("深色").tag(true)
            }
            .pickerStyle(.segmented)
            .listRowBackground(theme.card)

            Toggle(isOn: $dayNewLayout) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("新版日程界面")
                        .font(.system(size: 14, weight: .medium))
                        .foregroundStyle(theme.inkDark)
                    Text("概览卡片式展示今日课程与待办；关闭后恢复经典列表布局")
                        .font(.system(size: 11))
                        .foregroundStyle(theme.inkGray)
                        .fixedSize(horizontal: false, vertical: true)
                }
            }
            .tint(theme.brand)
            .listRowBackground(theme.card)
        } header: {
            Text("外观")
        } footer: {
            Text("当前皮肤：\(theme.skin.name)")
        }
    }

    private func skinCell(_ skin: SkinSpec) -> some View {
        let selected = skin.id == theme.skinID
        return Button {
            theme.skinID = skin.id
        } label: {
            VStack(spacing: 5) {
                // 皮肤预览：画布色相 + 强调色相的柔釉渐变
                RoundedRectangle(cornerRadius: 12, style: .continuous)
                    .fill(
                        LinearGradient(
                            colors: [
                                hsl(skin.hue, 0.48 * skin.canvasSat, 0.94),
                                hsl(skin.accentHue, 0.62, 0.74),
                            ],
                            startPoint: .topLeading,
                            endPoint: .bottomTrailing
                        )
                    )
                    .frame(height: 44)
                    .overlay {
                        if selected {
                            RoundedRectangle(cornerRadius: 12, style: .continuous)
                                .strokeBorder(theme.brand, lineWidth: 2)
                            Image(systemName: "checkmark")
                                .font(.system(size: 13, weight: .bold))
                                .foregroundStyle(.white)
                                .shadow(radius: 2)
                        }
                    }

                Text(skin.name)
                    .font(.system(size: 9))
                    .foregroundStyle(selected ? theme.brand : theme.inkGray)
                    .lineLimit(1)
                    .minimumScaleFactor(0.8)
            }
        }
        .buttonStyle(.plain)
    }

    // MARK: - 关于

    private var aboutSection: some View {
        Section {
            infoRow("版本", appVersion)
            infoRow("标识", Bundle.main.bundleIdentifier ?? "—")

            VStack(alignment: .leading, spacing: 6) {
                Text("数据说明")
                    .font(.system(size: 13, weight: .medium))
                    .foregroundStyle(theme.inkDark)
                Text("课表、待办与各项计算全部保存在本机，不上传任何数据。登录教务只用于抓取本人课表与成绩，会话保存在系统网页 Cookie 中。")
                    .font(.system(size: 11.5))
                    .foregroundStyle(theme.inkGray)
                    .fixedSize(horizontal: false, vertical: true)
            }
            .padding(.vertical, 2)
            .listRowBackground(theme.card)
        } header: {
            Text("关于")
        } footer: {
            Text("广西电力职业技术学院 · 校园一站通 iOS 版")
        }
    }

    private func infoRow(_ label: String, _ value: String) -> some View {
        HStack {
            Text(label)
                .font(.system(size: 13))
            Spacer()
            Text(value)
                .font(.system(size: 13))
                .foregroundStyle(theme.inkGray)
        }
        .listRowBackground(theme.card)
    }

    private var appVersion: String {
        let short = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "1.0.0"
        let build = Bundle.main.infoDictionary?["CFBundleVersion"] as? String ?? "1"
        return "\(short) (\(build))"
    }
}
