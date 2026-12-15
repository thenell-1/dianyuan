import SwiftUI

@main
struct DianYuanApp: App {
    /// 全局主题：皮肤 + 深浅色，跨页面共享
    @StateObject private var theme = ThemeManager()
    /// 课表数据源（教务同步缓存 / 内置示例回落）
    @StateObject private var scheduleStore = ScheduleStore()
    /// 成绩数据源
    @StateObject private var transcriptStore = TranscriptStore()
    /// 自定义课程
    @StateObject private var customCourseStore = CustomCourseStore()
    /// 临时调课
    @StateObject private var adjustmentStore = AdjustmentStore()
    /// 课程笔记
    @StateObject private var courseNoteStore = CourseNoteStore()
    /// 本地待办
    @StateObject private var todoStore = TodoStore()

    var body: some Scene {
        WindowGroup {
            RootTabView()
                .environmentObject(theme)
                .environmentObject(scheduleStore)
                .environmentObject(transcriptStore)
                .environmentObject(customCourseStore)
                .environmentObject(adjustmentStore)
                .environmentObject(courseNoteStore)
                .environmentObject(todoStore)
                .preferredColorScheme(theme.isDark ? .dark : .light)
        }
    }
}
