package com.fengkao.timetable.ui.schedule

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.DirectionsRun
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Science
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * 课程图标注册表：12 个 Material 图标，每个 key 固定。
 *
 * 两条能力：
 * - iconFor(name)：按课名关键词匹配学科图标，冷门课返回 null
 *   （课程笔记 monogram 用，null 时退回首字）
 * - inferKey(name)：课卡图标推断，关键词不命中时按课名稳定散列取一个，
 *   保证同一门课每次渲染都是同一个图标（课卡上永远要画得出图标）
 *
 * 用户可在课程详情页手动固定某个图标（存 CourseMeta.icon），选「自动」恢复推断。
 */
object CourseIcons {

    /** 图标池：key → 图标，固定顺序（图标选择器按此渲染） */
    val POOL: List<Pair<String, ImageVector>> = listOf(
        "code" to Icons.Outlined.Code,               // 程序 / 前端 / 数据库
        "computer" to Icons.Outlined.Computer,       // 计算机 / 网络 / 人工智能
        "flask" to Icons.Outlined.Science,           // 实验 / 实训 / 化学
        "wrench" to Icons.Outlined.Build,            // 电工 / 机械 / 制图
        "brush" to Icons.Outlined.Palette,           // 设计 / 美术 / 鉴赏
        "music" to Icons.Outlined.MusicNote,         // 音乐 / 舞蹈
        "voice" to Icons.Outlined.RecordVoiceOver,   // 演讲 / 口才
        "run" to Icons.Outlined.DirectionsRun,       // 体育 / 军事
        "book" to Icons.Outlined.MenuBook,           // 思政 / 英语 / 文学
        "math" to Icons.Outlined.Calculate,          // 数学 / 经济 / 会计
        "groups" to Icons.Outlined.Groups,           // 管理 / 营销 / 团队
        "globe" to Icons.Outlined.Public,            // 通识 / 人文 / 社科
    )

    private val byKey = POOL.toMap()

    /** 按 key 取图标；未知 key 返回 null（调用方自行降级） */
    fun byKey(key: String?): ImageVector? = key?.let { byKey[it] }

    /** 关键词 → 图标 key 规则表：顺序即优先级，越具体越靠前 */
    private val RULES = listOf(
        Regex("程序|编程|代码|前端|后端|Java|Python|数据库|软件|Web|网页|安卓|移动应用") to "code",
        Regex("计算机|网络|大数据|人工智能|物联|智能|云计算|Linux|操作系统|信息") to "computer",
        Regex("实验|实训|化学|化工|材料|环保") to "flask",
        Regex("电工|电气|电子技术|机械|汽修|维修|安装|制图|工程|测量|建筑|自动化|机器人") to "wrench",
        Regex("设计|美术|素描|色彩|绘画|平面|动画|摄影|影视|鉴赏") to "brush",
        Regex("音乐|声乐|钢琴|舞蹈|合唱|乐器") to "music",
        Regex("演讲|口才|播音|主持|朗诵|普通话") to "voice",
        Regex("体育|运动|武术|健身|体能|军事|训练") to "run",
        Regex("英语|语文|文学|写作|阅读|思政|思想政治|习近平|毛泽东|马克思|思想道德|近现代史|历史") to "book",
        Regex("数学|统计|概率|经济|会计|财务|金融|审计") to "math",
        Regex("管理|营销|创业|团队|商务|贸易|电商|直播|运营|礼仪|社交|形势与政策|职业生涯|就业指导|心理健康|安全教育|劳动") to "groups",
        Regex("通识|人文|社科") to "globe",
    )

    /** 只按关键词匹配，不兜底；冷门课返回 null */
    private fun matchKey(name: String): String? =
        RULES.firstOrNull { it.first.containsMatchIn(name) }?.second

    /** 学科图标（课程笔记 monogram 用）：覆盖不到返回 null，由调用方退回首字 */
    fun iconFor(name: String): ImageVector? = matchKey(name)?.let { byKey[it] }

    /** 课卡图标 key 推断：关键词不命中时按课名散列稳定分配 */
    fun inferKey(name: String): String =
        matchKey(name)
            ?: POOL[name.hashCode().let { if (it < 0) it.inv() else it } % POOL.size].first
}
