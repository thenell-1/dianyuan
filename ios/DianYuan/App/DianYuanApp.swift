import SwiftUI

@main
struct DianYuanApp: App {
    /// 全局主题：皮肤 + 深浅色，跨页面共享
    @StateObject private var theme = ThemeManager()

    var body: some Scene {
        WindowGroup {
            RootTabView()
                .environmentObject(theme)
                .preferredColorScheme(theme.isDark ? .dark : .light)
        }
    }
}
