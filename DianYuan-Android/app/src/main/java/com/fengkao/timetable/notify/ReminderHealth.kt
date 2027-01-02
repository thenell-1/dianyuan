package com.fengkao.timetable.notify

/** 提醒可用性状态级别：Ok 正常 / Warning 有风险 / Unknown 无法确认建议测试 / Error 明确不可用 */
enum class ReminderCheckLevel { Ok, Warning, Unknown, Error }

data class ReminderCheck(
    val key: String,
    val title: String,
    val statusText: String,
    val level: ReminderCheckLevel,
    val detail: String,
)

/** 设备侧采集到的原始事实；由 ReminderStatus 读取系统接口后填充。 */
data class ReminderFacts(
    val anyReminderEnabled: Boolean,
    val notificationAllowed: Boolean,
    val channelSilent: Boolean,
    val ringerNormal: Boolean,
    val exactAllowed: Boolean,
    val ignoringBattery: Boolean,
)

/**
 * P1-05：提醒可用性汇总（纯函数，便于单测）。
 *
 * 公开 API 读不到的状态（厂商应用级静音/振动）一律归为 Unknown「需确认」，不得伪造「正常」。
 */
object ReminderHealth {

    const val KEY_NOTIFICATION = "notification"
    const val KEY_SOUND = "sound"
    const val KEY_EXACT = "exact"
    const val KEY_BATTERY = "battery"

    fun checks(f: ReminderFacts): List<ReminderCheck> = listOf(
        ReminderCheck(
            key = KEY_NOTIFICATION,
            title = "通知权限",
            statusText = if (f.notificationAllowed) "已允许" else "未授权",
            level = if (f.notificationAllowed) ReminderCheckLevel.Ok else ReminderCheckLevel.Error,
            detail = if (f.notificationAllowed) "系统允许应用发送通知" else "未授权时提醒不会显示，请点击授权或打开系统通知设置",
        ),
        soundCheck(f),
        ReminderCheck(
            key = KEY_EXACT,
            title = "精确闹钟",
            statusText = if (f.exactAllowed) "已允许" else "未允许",
            level = if (f.exactAllowed) ReminderCheckLevel.Ok else ReminderCheckLevel.Warning,
            detail = if (f.exactAllowed) "提醒可按设定时刻触发" else "未允许时系统可能把提醒延后，请点击前往系统授权",
        ),
        ReminderCheck(
            key = KEY_BATTERY,
            title = "电池优化",
            statusText = if (f.ignoringBattery) "已加入白名单" else "未加入",
            level = if (f.ignoringBattery) ReminderCheckLevel.Ok else ReminderCheckLevel.Warning,
            detail = if (f.ignoringBattery) "后台运行不受电池优化限制" else "未加入时后台提醒可能被系统清理，建议点击前往设置",
        ),
    )

    private fun soundCheck(f: ReminderFacts): ReminderCheck {
        val soundsOff = f.channelSilent || !f.ringerNormal
        return if (soundsOff) {
            ReminderCheck(
                key = KEY_SOUND,
                title = "通知响铃与振动",
                statusText = "可能静音或未开振动",
                level = ReminderCheckLevel.Warning,
                detail = "系统当前可能静音/勿扰，或应用响铃、振动被关闭：请在系统通知设置中确认响铃/振动已开启，并发送测试提醒",
            )
        } else {
            ReminderCheck(
                key = KEY_SOUND,
                title = "通知响铃与振动",
                statusText = "需确认",
                level = ReminderCheckLevel.Unknown,
                detail = "无法读取厂商应用级响铃/振动开关：请在系统通知设置中确认响铃/振动已开启，并发送测试提醒",
            )
        }
    }

    /** 需要醒目警告的事项（非 Ok 的检查项）；提醒全关时返回空列表。 */
    fun warnings(f: ReminderFacts): List<ReminderCheck> =
        if (!f.anyReminderEnabled) emptyList() else checks(f).filter { it.level != ReminderCheckLevel.Ok }

    /** 提醒页顶部醒目警告文案；无需警告时返回 null。 */
    fun warningText(f: ReminderFacts): String? {
        val list = warnings(f)
        if (list.isEmpty()) return null
        return "提醒可能无法正常响铃：" + list.joinToString("、") { "${it.title}（${it.statusText}）" }
    }
}
