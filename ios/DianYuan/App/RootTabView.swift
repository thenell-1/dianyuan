import SwiftUI

/// 底部四个主 Tab，与 Android 端 DongdianTab 一一对应
enum DianYuanTab: Int, CaseIterable, Identifiable {
    case courses = 0
    case day
    case tools
    case profile

    var id: Int { rawValue }

    var title: String {
        switch self {
        case .courses: return "课程"
        case .day:     return "日程"
        case .tools:   return "工具箱"
        case .profile: return "我的"
        }
    }

    var symbol: String {
        switch self {
        case .courses: return "calendar"
        case .day:     return "calendar.day.timeline.left"
        case .tools:   return "square.grid.2x2"
        case .profile: return "person"
        }
    }
}

struct RootTabView: View {
    @EnvironmentObject private var theme: ThemeManager
    @State private var selection: DianYuanTab = .courses

    var body: some View {
        TabView(selection: $selection) {
            ForEach(DianYuanTab.allCases) { tab in
                screen(for: tab)
                    .tabItem { Label(tab.title, systemImage: tab.symbol) }
                    .tag(tab)
            }
        }
        .tint(theme.brand)
    }

    @ViewBuilder
    private func screen(for tab: DianYuanTab) -> some View {
        switch tab {
        case .courses:
            PlaceholderScreen(title: "课程", subtitle: "课表周视图将在阶段 C 实现")
        case .day:
            PlaceholderScreen(title: "日程", subtitle: "今日课程与待办将在阶段 C 实现")
        case .tools:
            PlaceholderScreen(title: "工具箱", subtitle: "综测 · 二课 · 体测将在阶段 B/C 实现")
        case .profile:
            PlaceholderScreen(title: "我的", subtitle: "设置与关于将在阶段 C 实现")
        }
    }
}
