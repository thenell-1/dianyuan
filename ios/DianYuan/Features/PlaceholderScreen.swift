import SwiftUI

/// 阶段 A 占位页：验证工程骨架与 4 Tab 导航可运行
struct PlaceholderScreen: View {
    let title: String
    let subtitle: String

    @EnvironmentObject private var theme: ThemeManager

    var body: some View {
        ZStack {
            theme.backgroundGradient.ignoresSafeArea()

            VStack(spacing: 12) {
                Text(title)
                    .font(.system(size: 30, weight: .semibold))
                    .foregroundStyle(theme.inkDark)

                Text(subtitle)
                    .font(.system(size: 14))
                    .foregroundStyle(theme.inkGray)
                    .multilineTextAlignment(.center)
            }
            .padding(24)
        }
    }
}
