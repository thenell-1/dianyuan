import SwiftUI
import UIKit
import UniformTypeIdentifiers

/// 课表 JSON 文件（供系统存储面板导出使用）
struct ScheduleJSONDocument: FileDocument {
    static var readableContentTypes: [UTType] { [.json] }

    var text: String

    init(text: String) {
        self.text = text
    }

    init(configuration: ReadConfiguration) throws {
        guard let data = configuration.file.regularFileContents,
              let text = String(data: data, encoding: .utf8) else {
            throw CocoaError(.fileReadCorruptFile)
        }
        self.text = text
    }

    func fileWrapper(configuration: WriteConfiguration) throws -> FileWrapper {
        FileWrapper(regularFileWithContents: Data(text.utf8))
    }
}

// MARK: - 导出课表

/// 把当前课表导出为标准 JSON（与 Android 端 gxdlxy-timetable-share v1 一致）。
/// 只包含课程、老师、教室、周次和第一周周一；笔记、调课记录与账号信息不导出。
struct ScheduleExportSheet: View {

    @EnvironmentObject private var theme: ThemeManager
    @EnvironmentObject private var scheduleStore: ScheduleStore
    @EnvironmentObject private var customCourseStore: CustomCourseStore
    @Environment(\.dismiss) private var dismiss

    @State private var showExporter = false
    @State private var showCopied = false

    /// 导出的课程：教务课表 + 自定义课程
    private var exportCourses: [CourseBlock] {
        let all = (scheduleStore.schedule?.courses ?? []) + customCourseStore.courses.map { $0.toCourseBlock() }
        return all.filter(Self.canShare)
    }

    /// 与分享格式的校验口径保持一致，避免脏数据导致导出失败
    private static func canShare(_ course: CourseBlock) -> Bool {
        guard !course.name.isEmpty,
              (1...7).contains(course.dayOfWeek),
              (1...20).contains(course.startPeriod),
              (course.startPeriod...20).contains(course.endPeriod),
              !course.weeks.isEmpty,
              course.weeks.allSatisfy({ (1...40).contains($0) }) else { return false }
        return [course.name, course.place, course.teacher, course.campus].allSatisfy {
            $0.utf8.count <= 160
        }
    }

    private var shared: SharedSchedule? {
        let courses = exportCourses
        guard !courses.isEmpty else { return nil }
        let data = ScheduleShareCodec.from(monday: scheduleStore.termStart, courses: courses)
        guard (try? ScheduleShareCodec.encode(data)) != nil else { return nil }
        return data
    }

    private var jsonText: String? {
        guard let shared else { return nil }
        return try? ScheduleShareCodec.encode(shared)
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    infoCard
                    if let shared, jsonText != nil {
                        summaryCard(shared)
                        actionButtons
                    } else {
                        emptyCard
                    }
                }
                .padding(.horizontal, 16)
                .padding(.top, 8)
                .padding(.bottom, 24)
            }
            .scrollIndicators(.hidden)
            .background(theme.backgroundGradient.ignoresSafeArea())
            .navigationTitle("导出课表")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button("关闭") { dismiss() }
                        .foregroundStyle(theme.brand)
                }
            }
        }
        .fileExporter(
            isPresented: $showExporter,
            document: jsonText.map { ScheduleJSONDocument(text: $0) },
            contentType: .json,
            defaultFilename: "电院课表"
        ) { _ in }
        .alert("课表 JSON 已复制", isPresented: $showCopied) {
            Button("好", role: .cancel) {}
        }
        .presentationDetents([.medium, .large])
        .presentationDragIndicator(.visible)
        .presentationBackground(theme.sheet)
    }

    private var infoCard: some View {
        Text("将导出一份标准 JSON 课表，包含课程、老师、教室、周次和第一周周一。课程笔记、临时调课与账号信息留在本机，不会导出。")
            .font(.system(size: 13))
            .foregroundStyle(theme.inkMid)
            .fixedSize(horizontal: false, vertical: true)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(14)
            .background(theme.card, in: RoundedRectangle(cornerRadius: 18, style: .continuous))
    }

    private func summaryCard(_ data: SharedSchedule) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            row("课程条数", "\(data.courses.count) 条")
            row("第一周周一", data.monday)
            row("识别学期", data.suggestedTerm().label)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(14)
        .background(theme.card, in: RoundedRectangle(cornerRadius: 18, style: .continuous))
    }

    private var emptyCard: some View {
        Text("本学期还没有可导出的课程。先同步教务或添加自定义课程后再试。")
            .font(.system(size: 13))
            .foregroundStyle(theme.inkGray)
            .fixedSize(horizontal: false, vertical: true)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(14)
            .background(theme.card, in: RoundedRectangle(cornerRadius: 18, style: .continuous))
    }

    private var actionButtons: some View {
        VStack(spacing: 10) {
            Button {
                showExporter = true
            } label: {
                Text("存储为 JSON 文件")
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundStyle(.white)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 13)
                    .background(theme.brand, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
            }
            .buttonStyle(.plain)

            Button {
                UIPasteboard.general.string = jsonText
                showCopied = true
            } label: {
                Text("复制 JSON")
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundStyle(theme.brand)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 13)
                    .background(theme.brandSoft.opacity(0.8), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
            }
            .buttonStyle(.plain)
        }
    }

    private func row(_ title: String, _ value: String) -> some View {
        HStack(spacing: 8) {
            Text(title)
                .font(.system(size: 13))
                .foregroundStyle(theme.inkGray)
            Spacer(minLength: 8)
            Text(value)
                .font(.system(size: 13, weight: .medium))
                .foregroundStyle(theme.inkDark)
                .multilineTextAlignment(.trailing)
        }
    }
}

// MARK: - 导入课表

/// 从 JSON 文件或粘贴文本导入课表。
/// 覆盖当前学期课表缓存；自定义课程、调课记录与课程笔记保留不动。
struct ScheduleImportSheet: View {

    @EnvironmentObject private var theme: ThemeManager
    @EnvironmentObject private var scheduleStore: ScheduleStore
    @Environment(\.dismiss) private var dismiss

    @State private var input = ""
    @State private var preview: SharedSchedule?
    @State private var errorText: String?
    @State private var showFilePicker = false
    @State private var showDone = false

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    if preview == nil {
                        inputBlock
                    } else if let preview {
                        previewBlock(preview)
                    }
                    if let errorText {
                        Text(errorText)
                            .font(.system(size: 12.5))
                            .foregroundStyle(theme.danger)
                            .fixedSize(horizontal: false, vertical: true)
                            .frame(maxWidth: .infinity, alignment: .leading)
                    }
                }
                .padding(.horizontal, 16)
                .padding(.top, 8)
                .padding(.bottom, 24)
            }
            .scrollIndicators(.hidden)
            .background(theme.backgroundGradient.ignoresSafeArea())
            .navigationTitle(preview == nil ? "导入课表" : "确认导入")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    if preview != nil {
                        Button("返回") {
                            preview = nil
                            errorText = nil
                        }
                        .foregroundStyle(theme.brand)
                    }
                }
                ToolbarItem(placement: .topBarTrailing) {
                    Button("关闭") { dismiss() }
                        .foregroundStyle(theme.brand)
                }
            }
        }
        .fileImporter(
            isPresented: $showFilePicker,
            allowedContentTypes: [.json, .plainText, .data]
        ) { result in
            switch result {
            case .success(let url):
                loadFile(url)
            case .failure:
                errorText = "无法读取课表文件，请选择电院导出的 .json 文件。"
            }
        }
        .alert("课表已导入", isPresented: $showDone) {
            Button("好", role: .cancel) { dismiss() }
        } message: {
            Text("已覆盖当前学期课表，自定义课程、调课记录与课程笔记保持不变。")
        }
        .presentationDetents([.large])
        .presentationDragIndicator(.visible)
        .presentationBackground(theme.sheet)
    }

    // MARK: 输入

    private var inputBlock: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("粘贴室友分享的课表 JSON，或直接打开 .json 文件。")
                .font(.system(size: 13))
                .foregroundStyle(theme.inkMid)

            ZStack(alignment: .topLeading) {
                if input.isEmpty {
                    Text("粘贴课表 JSON（以 { 开头）")
                        .font(.system(size: 13))
                        .foregroundStyle(theme.inkGray)
                        .padding(.horizontal, 12)
                        .padding(.vertical, 12)
                }
                TextEditor(text: $input)
                    .font(.system(size: 12.5, design: .monospaced))
                    .scrollContentBackground(.hidden)
                    .frame(minHeight: 150, maxHeight: 220)
                    .padding(.horizontal, 8)
                    .padding(.vertical, 6)
            }
            .background(theme.card, in: RoundedRectangle(cornerRadius: 18, style: .continuous))
            .overlay {
                RoundedRectangle(cornerRadius: 18, style: .continuous)
                    .strokeBorder(theme.hairline, lineWidth: 0.6)
            }

            Button {
                showFilePicker = true
            } label: {
                HStack(spacing: 6) {
                    Image(systemName: "doc.badge.plus")
                        .font(.system(size: 12.5, weight: .semibold))
                    Text("打开 .json 文件")
                        .font(.system(size: 13.5, weight: .semibold))
                }
                .foregroundStyle(theme.brand)
                .frame(maxWidth: .infinity)
                .padding(.vertical, 12)
                .background(theme.brandSoft.opacity(0.8), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
            }
            .buttonStyle(.plain)

            Button {
                parse(input)
            } label: {
                Text("解析课表")
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundStyle(.white)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 13)
                    .background(
                        input.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                            ? theme.inkGray.opacity(0.35)
                            : theme.brand,
                        in: RoundedRectangle(cornerRadius: 16, style: .continuous)
                    )
            }
            .buttonStyle(.plain)
            .disabled(input.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
        }
    }

    // MARK: 预览

    private func previewBlock(_ data: SharedSchedule) -> some View {
        VStack(alignment: .leading, spacing: 14) {
            VStack(alignment: .leading, spacing: 8) {
                row("课程条数", "\(data.courses.count) 条")
                row("第一周周一", data.monday)
                row("识别学期", data.suggestedTerm().label)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(14)
            .background(theme.card, in: RoundedRectangle(cornerRadius: 18, style: .continuous))

            Text("将覆盖当前学期课表；自定义课程、调课记录与课程笔记保留不动。")
                .font(.system(size: 12.5))
                .foregroundStyle(theme.inkGray)
                .fixedSize(horizontal: false, vertical: true)

            Button {
                scheduleStore.apply(shared: data, term: data.suggestedTerm())
                showDone = true
            } label: {
                Text("确认覆盖")
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundStyle(.white)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 13)
                    .background(theme.brand, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
            }
            .buttonStyle(.plain)
        }
    }

    private func row(_ title: String, _ value: String) -> some View {
        HStack(spacing: 8) {
            Text(title)
                .font(.system(size: 13))
                .foregroundStyle(theme.inkGray)
            Spacer(minLength: 8)
            Text(value)
                .font(.system(size: 13, weight: .medium))
                .foregroundStyle(theme.inkDark)
                .multilineTextAlignment(.trailing)
        }
    }

    // MARK: 解析

    private func parse(_ text: String) {
        do {
            let data = try ScheduleShareCodec.decode(text)
            preview = data
            errorText = nil
        } catch {
            preview = nil
            errorText = (error as? LocalizedError)?.errorDescription ?? "课表 JSON 无效或内容损坏。"
        }
    }

    private func loadFile(_ url: URL) {
        let access = url.startAccessingSecurityScopedResource()
        defer { if access { url.stopAccessingSecurityScopedResource() } }
        do {
            let raw = try Data(contentsOf: url)
            guard let text = String(data: raw, encoding: .utf8) else {
                errorText = "课表文件不是 UTF-8 文本，无法解析。"
                return
            }
            input = text
            parse(text)
        } catch {
            errorText = "无法读取课表文件，请选择电院导出的 .json 文件。"
        }
    }
}
