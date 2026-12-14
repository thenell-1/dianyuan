import SwiftUI

@main
struct DianYuanApp: App {
    /// 全局主题：皮肤 + 深浅色，跨页面共享
    @StateObject private var theme = ThemeManager()
    /// 课表数据源（教务同步缓存 / 内置示例回落）
    @StateObject private var scheduleStore = ScheduleStore()
    /// 成绩数据源
    @StateObject private var transcriptStore = TranscriptStore()

    var body: some Scene {
        WindowGroup {
            RootTabView()
                .environmentObject(theme)
                .environmentObject(scheduleStore)
                .environmentObject(transcriptStore)
                .preferredColorScheme(theme.isDark ? .dark : .light)
        }
    }
}
