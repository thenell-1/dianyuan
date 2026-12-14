import SwiftUI

/// 自定义课程管理：列表查看、编辑、删除。
struct CustomCourseManageSheet: View {
    let weekCount: Int
    let maxPeriod: Int

    @EnvironmentObject private var theme: ThemeManager
    @EnvironmentObject private var store: CustomCourseStore
    @Environment(\.dismiss) private var dismiss

    @State private var editingIndex: Int?
    @State private var showEditor = false
    @State private var pendingDeleteIndex: Int?

    private var editingCourse: CustomCourse? {
        guard let index = editingIndex, store.courses.indices.contains(index) else { return nil }
        return store.courses[index]
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    if store.courses.isEmpty {
                        emptyCard
                    } else {
                        ForEach(store.courses.indices, id: \.self) { index in
                            courseCard(index: index)
                        }
                    }
                }
                .padding(.horizontal, 18)
                .padding(.top, 10)
                .padding(.bottom, 30)
            }
            .background(theme.sheet)
            .navigationTitle("自定义课程管理")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button("关闭") { dismiss() }
                }
                ToolbarItem(placement: .topBarTrailing) {
                    Button {
                        editingIndex = nil
                        showEditor = true
                    } label: {
                        Label("添加", systemImage: "plus")
                    }
                }
            }
            .sheet(isPresented: $showEditor) {
                CustomCourseEditorSheet(
                    original: editingCourse,
                    weekCount: weekCount,
                    maxPeriod: maxPeriod
                ) { course in
                    if let index = editingIndex, store.courses.indices.contains(index) {
                        store.update(at: index, with: course)
                    } else {
                        store.add(course)
                    }
                }
                .environmentObject(theme)
                .environmentObject(store)
            }
            .alert("删除自定义课程？", isPresented: deleteAlertBinding) {
                Button("删除", role: .destructive) {
                    if let index = pendingDeleteIndex {
                        store.remove(at: index)
                    }
                    pendingDeleteIndex = nil
                }
                Button("取消", role: .cancel) {
                    pendingDeleteIndex = nil
                }
            } message: {
                Text("删除后该课程将从课表中移除，原始教务课表不受影响。")
            }
        }
        .presentationDetents([.large])
        .presentationDragIndicator(.visible)
        .presentationBackground(theme.sheet)
    }

    private var deleteAlertBinding: Binding<Bool> {
        Binding(
            get: { pendingDeleteIndex != nil },
            set: { if !$0 { pendingDeleteIndex = nil } }
        )
    }

    private var emptyCard: some View {
        VStack(spacing: 8) {
            Image(systemName: "calendar.badge.plus")
                .font(.system(size: 26))
                .foregroundStyle(theme.inkGray)
            Text("还没有自定义课程")
                .font(.system(size: 14, weight: .semibold))
                .foregroundStyle(theme.inkDark)
            Text("可以添加社团、自习或校外的固定安排，会自动合并进课表周视图。")
                .font(.system(size: 12))
                .foregroundStyle(theme.inkGray)
                .multilineTextAlignment(.center)
        }
        .frame(maxWidth: .infinity)
        .padding(.horizontal, 18)
        .padding(.vertical, 28)
        .background(theme.card, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
        .overlay {
            RoundedRectangle(cornerRadius: 16, style: .continuous)
                .strokeBorder(theme.hairline, lineWidth: 0.6)
        }
    }

    private func courseCard(index: Int) -> some View {
        let course = store.courses[index]
        let palette = CourseColors.forName(course.name)

        return HStack(alignment: .top, spacing: 11) {
            Text(String(course.name.prefix(1)))
                .font(.system(size: 15, weight: .bold))
                .foregroundStyle(palette.title)
                .frame(width: 34, height: 34)
                .background(palette.container, in: RoundedRectangle(cornerRadius: 11, style: .continuous))

            VStack(alignment: .leading, spacing: 4) {
                Text(course.name)
                    .font(.system(size: 14.5, weight: .semibold))
                    .foregroundStyle(theme.inkDark)
                    .lineLimit(1)

                Text(timeLine(course))
                    .font(.system(size: 12))
                    .foregroundStyle(theme.inkMid)

                Text(extraLine(course))
                    .font(.system(size: 11.5))
                    .foregroundStyle(theme.inkGray)
                    .lineLimit(1)
            }
            .frame(maxWidth: .infinity, alignment: .leading)

            Button {
                pendingDeleteIndex = index
            } label: {
                Image(systemName: "trash")
                    .font(.system(size: 13))
                    .foregroundStyle(theme.danger)
                    .frame(width: 30, height: 30)
                    .background(theme.danger.opacity(0.10), in: Circle())
            }
            .buttonStyle(.plain)
        }
        .padding(12)
        .background(theme.card, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
        .overlay {
            RoundedRectangle(cornerRadius: 16, style: .continuous)
                .strokeBorder(theme.hairline, lineWidth: 0.6)
        }
        .contentShape(Rectangle())
        .onTapGesture {
            editingIndex = index
            showEditor = true
        }
    }

    private func timeLine(_ course: CustomCourse) -> String {
        let weeks: String
        if course.startWeek == course.endWeek {
            weeks = "第\(course.startWeek)周"
        } else {
            weeks = "第\(course.startWeek)-\(course.endWeek)周"
        }
        let mode: String
        if course.oddOnly {
            mode = " · 单周"
        } else if course.evenOnly {
            mode = " · 双周"
        } else {
            mode = ""
        }
        return "\(weekdayName(course.dayOfWeek)) \(periodSpanText(course.startPeriod, course.endPeriod)) · \(weeks)\(mode)"
    }

    private func extraLine(_ course: CustomCourse) -> String {
        let parts = [course.place, course.teacher].filter { !$0.isEmpty }
        return parts.isEmpty ? "地点 / 教师未填写" : parts.joined(separator: " · ")
    }
}
