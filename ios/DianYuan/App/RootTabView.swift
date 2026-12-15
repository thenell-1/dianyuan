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
    /// 大屏（iPad 竖屏/横屏）适配：内容限宽居中，避免列表与课表被横向拉散；手机宽度小于上限时不受影响
    private let maxContentWidth: CGFloat = 600

    @EnvironmentObject private var theme: ThemeManager
    @State private var selection: DianYuanTab = .courses

    var body: some View {
        TabView(selection: $selection) {
            ForEach(DianYuanTab.allCases) { tab in
                screen(for: tab)
                    .frame(maxWidth: maxContentWidth)
                    .frame(maxWidth: .infinity)
                    .tabItem { Label(tab.title, systemImage: tab.symbol) }
                    .tag(tab)
            }
        }
        .background(theme.backgroundGradient.ignoresSafeArea())
        .tint(theme.brand)
    }

    @ViewBuilder
    private func screen(for tab: DianYuanTab) -> some View {
        switch tab {
        case .courses:
            ScheduleScreen()
        case .day:
            DayScreen()
        case .tools:
            ToolsScreen()
        case .profile:
            ProfileScreen()
        }
    }
}
