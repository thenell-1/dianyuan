package com.fengkao.timetable.ui.profile

internal enum class ProfilePage(val title: String) {
    HOME("我的"), IMPORT("课表管理"), WIDGETS("桌面小组件"), TOOLS("校园工具箱"),
    SCHEDULE("课程表设置"), TERM("学期设置"), PERIODS("上课时间"), COURSES("管理已添加课程"),
    REMINDERS("上课提醒"), EXAM_BATCH("一键备考提醒"), TOOL_ORDER("工具箱排序"),
    AI("AI 提炼设置"), PERMISSIONS("提醒与权限"),
    ABOUT("关于"), LICENSES("开源许可"), INSIGHTS("课表统计")
}

/** 合法页面键集合：用于净化历史版本留在 rememberSaveable 里的旧键（如已删除的 MANAGEMENT/WALLPAPER）。 */
internal val ProfilePageKeys: Set<String> = ProfilePage.entries.mapTo(mutableSetOf()) { it.name }

/** 过滤未知键并保证至少保留首页，避免「我的」页标题被兜底成错误名称。 */
internal fun sanitizeProfileStack(stack: List<String>): List<String> {
    val cleaned = stack.filter { it in ProfilePageKeys }
    return cleaned.ifEmpty { listOf(ProfilePage.HOME.name) }
}

internal fun pushProfilePage(stack: List<String>, page: ProfilePage): List<String> =
    if (stack.lastOrNull() == page.name) stack else stack + page.name
internal fun popProfilePage(stack: List<String>): List<String> = if (stack.size > 1) stack.dropLast(1) else listOf(ProfilePage.HOME.name)
