import SwiftUI

/// 我的 Tab：外观设置与关于信息。
///
/// 皮肤切换会立刻作用于全部页面：`ThemeManager` 的颜色都是按需派生的，
/// 换 `skinID` 后视图自动重绘。
struct ProfileScreen: View {

    @EnvironmentObject private var theme: ThemeManager

    var body: some View {
        NavigationStack {
            List {
                appearanceSection
                aboutSection
            }
            .listStyle(.insetGrouped)
            .scrollContentBackground(.hidden)
            .background(theme.backgroundGradient.ignoresSafeArea())
            .navigationTitle("我的")
            .navigationBarTitleDisplayMode(.large)
        }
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
                Text("课表、待办与各项计算全部保存在本机，不上传任何数据，也不需要登录账号。")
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
