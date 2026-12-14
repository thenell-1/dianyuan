import SwiftUI
import WebKit

/// 教务同步面板：登录 + 抓取课表 + 抓取成绩。
///
/// WKWebView 始终挂在本面板的视图层级里（登录时可见），
/// 避免离屏 WKWebView 在部分系统上不跑 JS 的问题。
@MainActor
struct JwxtSyncSheet: View {

    @EnvironmentObject private var theme: ThemeManager
    @EnvironmentObject private var scheduleStore: ScheduleStore
    @EnvironmentObject private var transcriptStore: TranscriptStore
    @Environment(\.dismiss) private var dismiss

    private enum Phase: Equatable {
        case checking
        case login
        case syncing(String)
        case done(String)
        case failed(String)
    }

    @State private var phase: Phase = .checking
    @State private var running = false

    private var session: JwxtSession { JwxtSession.shared }
    private var service: JwxtSyncService { JwxtSyncService() }

    var body: some View {
        NavigationStack {
            ZStack {
                webArea
                overlay
            }
            .background(theme.backgroundGradient.ignoresSafeArea())
            .navigationTitle("教务同步")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button("关闭") { dismiss() }
                }
                ToolbarItem(placement: .topBarTrailing) {
                    Button {
                        Task { await start() }
                    } label: {
                        Image(systemName: "arrow.clockwise")
                    }
                    .disabled(running)
                }
            }
        }
        .task { await start() }
    }

    // MARK: - 登录网页

    private var webArea: some View {
        GeometryReader { geo in
            ScrollView(.horizontal) {
                JwxtWebViewContainer(webView: session.webView)
                    .frame(width: JwxtSession.desktopViewportWidth, height: geo.size.height)
            }
            .scrollIndicators(.hidden)
        }
        // 非登录阶段把它压到几乎透明：既让用户看不见教务页面，又保持渲染状态
        .opacity(phase == .login ? 1 : 0.03)
    }

    // MARK: - 覆盖层

    @ViewBuilder
    private var overlay: some View {
        switch phase {
        case .login:
            VStack {
                Spacer()
                loginHint
            }
            .padding(16)
        case .checking, .syncing:
            ZStack {
                theme.backgroundGradient.ignoresSafeArea()
                statusCard
            }
        case .done(let summary):
            resultCard(summary: summary, success: true)
        case .failed(let message):
            resultCard(summary: message, success: false)
        }
    }

    private var loginHint: some View {
        HStack(spacing: 10) {
            Image(systemName: "person.badge.key")
                .font(.system(size: 15, weight: .medium))
                .foregroundStyle(theme.brand)
            VStack(alignment: .leading, spacing: 3) {
                Text("用学号与密码登录")
                    .font(.system(size: 13.5, weight: .semibold))
                    .foregroundStyle(theme.inkDark)
                Text("登录学校统一身份认证后会自动同步，登录状态会保留")
                    .font(.system(size: 11))
                    .foregroundStyle(theme.inkGray)
                    .fixedSize(horizontal: false, vertical: true)
            }
            Spacer(minLength: 0)
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 11)
        .background(theme.card, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
        .overlay {
            RoundedRectangle(cornerRadius: 16, style: .continuous)
                .strokeBorder(theme.hairline, lineWidth: 0.6)
        }
        .shadow(color: .black.opacity(0.06), radius: 12, y: 4)
    }

    private var statusCard: some View {
        VStack(spacing: 14) {
            ProgressView()
                .controlSize(.large)
                .tint(theme.brand)
            VStack(spacing: 4) {
                Text(statusText)
                    .font(.system(size: 14, weight: .medium))
                    .foregroundStyle(theme.inkDark)
                    .multilineTextAlignment(.center)
                Text("正在读取教务系统数据，请保持网络畅通")
                    .font(.system(size: 11))
                    .foregroundStyle(theme.inkGray)
            }
        }
        .padding(.horizontal, 24)
        .padding(.vertical, 22)
        .background(theme.card, in: RoundedRectangle(cornerRadius: 20, style: .continuous))
        .overlay {
            RoundedRectangle(cornerRadius: 20, style: .continuous)
                .strokeBorder(theme.hairline, lineWidth: 0.6)
        }
        .padding(28)
    }

    private func resultCard(summary: String, success: Bool) -> some View {
        ZStack {
            theme.backgroundGradient.ignoresSafeArea()
            VStack(spacing: 16) {
                Image(systemName: success ? "checkmark.circle.fill" : "exclamationmark.triangle.fill")
                    .font(.system(size: 34))
                    .foregroundStyle(success ? theme.brand : Color.orange)

                Text(success ? "同步完成" : "同步未完成")
                    .font(.system(size: 16, weight: .semibold))
                    .foregroundStyle(theme.inkDark)

                Text(summary)
                    .font(.system(size: 12.5))
                    .foregroundStyle(theme.inkGray)
                    .multilineTextAlignment(.center)
                    .fixedSize(horizontal: false, vertical: true)

                HStack(spacing: 10) {
                    if !success {
                        Button("重试") { Task { await start() } }
                            .buttonStyle(.bordered)
                            .tint(theme.brand)
                    }
                    Button(success ? "完成" : "关闭") { dismiss() }
                        .buttonStyle(.borderedProminent)
                        .tint(theme.brand)
                }
                .padding(.top, 2)
            }
            .padding(.horizontal, 26)
            .padding(.vertical, 24)
            .frame(maxWidth: 320)
            .background(theme.card, in: RoundedRectangle(cornerRadius: 22, style: .continuous))
            .overlay {
                RoundedRectangle(cornerRadius: 22, style: .continuous)
                    .strokeBorder(theme.hairline, lineWidth: 0.6)
            }
        }
    }

    private var statusText: String {
        switch phase {
        case .checking:            return "正在检查登录状态…"
        case .login:               return "等待登录"
        case .syncing(let text):   return text
        case .done:                return "同步完成"
        case .failed:              return "同步未完成"
        }
    }

    // MARK: - 流程

    @MainActor
    private func start() async {
        guard !running else { return }
        running = true
        defer { running = false }

        if session.isLoggedIn {
            await syncAll()
            return
        }

        phase = .login
        guard await session.waitForLogin() else {
            if Task.isCancelled { return }
            phase = .failed("等待登录超时，请检查网络后重试")
            return
        }
        await syncAll()
    }

    @MainActor
    private func syncAll() async {
        // 课表：登录失效时给一次重新登录的机会
        var timetableDone = false
        for attempt in 0..<2 {
            do {
                phase = .syncing("正在同步课表…")
                let semester = try await service.fetchTimetable(term: scheduleStore.term) { text in
                    phase = .syncing(text)
                }
                scheduleStore.apply(semester)
                timetableDone = true
                break
            } catch JwxtSyncError.notLoggedIn {
                if attempt == 1 {
                    phase = .failed("登录已失效，请重新登录后重试")
                    return
                }
                phase = .login
                guard await session.waitForLogin() else {
                    phase = .failed("等待登录超时，请检查网络后重试")
                    return
                }
            } catch {
                phase = .failed(error.localizedDescription)
                return
            }
        }
        guard timetableDone else {
            phase = .failed("课表同步未完成，请重试")
            return
        }

        var lines: [String] = []
        lines.append("课表：\(scheduleStore.courseCount) 门课程 · 共 \(scheduleStore.weekCount) 周 · \(scheduleStore.term.label)")

        // 成绩：失败不影响课表结果
        do {
            phase = .syncing("正在同步成绩…")
            let data = try await service.fetchGrades { text in
                phase = .syncing(text)
            }
            transcriptStore.apply(data)
            lines.append("成绩：\(data.semesters.count) 个学期 · \(data.totalCourses) 门课程")
        } catch {
            lines.append("成绩：未同步（\(error.localizedDescription)）")
        }

        phase = .done(lines.joined(separator: "\n"))
    }
}

/// 把会话里的 WKWebView 挂到 SwiftUI 层级
private struct JwxtWebViewContainer: UIViewRepresentable {
    let webView: WKWebView

    func makeUIView(context: Context) -> WKWebView { webView }
    func updateUIView(_ uiView: WKWebView, context: Context) {}
}
