package com.fengkao.timetable.data.holiday

import java.time.LocalDate

/**
 * 一段法定节假日安排。
 *
 * @param name     节日名称，如「国庆节」
 * @param start    假期第一天
 * @param end      假期最后一天
 * @param workdays 调休上班日（周末补班），来自节假日通知
 */
data class HolidayRange(
    val name: String,
    val start: LocalDate,
    val end: LocalDate,
    val workdays: List<LocalDate> = emptyList(),
) {
    /** 指定日期是否落在本段假期内 */
    fun covers(date: LocalDate): Boolean = !date.isBefore(start) && !date.isAfter(end)
}

/**
 * 内置法定节假日数据。
 *
 * 数据来源（逐字核对官方原文，不做推测）：
 * - 2026 年：国办发明电〔2025〕7号《国务院办公厅关于2026年部分节假日安排的通知》
 * - 2027 年：国办发明电〔2026〕10号《国务院办公厅关于2027年部分节假日安排的通知》
 *
 * 后续年份按国务院办公厅新通知逐年补录。
 */
object HolidayData {

    private fun D(year: Int, month: Int, day: Int): LocalDate = LocalDate.of(year, month, day)

    private val entries: List<HolidayRange> = listOf(
        // ===== 2026 年 =====
        HolidayRange("元旦", D(2026, 1, 1), D(2026, 1, 3), listOf(D(2026, 1, 4))),
        HolidayRange("春节", D(2026, 2, 15), D(2026, 2, 23), listOf(D(2026, 2, 14), D(2026, 2, 28))),
        HolidayRange("清明节", D(2026, 4, 4), D(2026, 4, 6)),
        HolidayRange("劳动节", D(2026, 5, 1), D(2026, 5, 5), listOf(D(2026, 5, 9))),
        HolidayRange("端午节", D(2026, 6, 19), D(2026, 6, 21)),
        HolidayRange("中秋节", D(2026, 9, 25), D(2026, 9, 27)),
        HolidayRange("国庆节", D(2026, 10, 1), D(2026, 10, 7), listOf(D(2026, 9, 20), D(2026, 10, 10))),

        // ===== 2027 年 =====
        HolidayRange("元旦", D(2027, 1, 1), D(2027, 1, 3)),
        HolidayRange("春节", D(2027, 2, 5), D(2027, 2, 13), listOf(D(2027, 1, 31), D(2027, 2, 14))),
        HolidayRange("清明节", D(2027, 4, 3), D(2027, 4, 5)),
        HolidayRange("劳动节", D(2027, 5, 1), D(2027, 5, 5), listOf(D(2027, 5, 8))),
        HolidayRange("端午节", D(2027, 6, 9), D(2027, 6, 9)),
        HolidayRange("中秋节", D(2027, 9, 15), D(2027, 9, 15)),
        HolidayRange("国庆节", D(2027, 10, 1), D(2027, 10, 7), listOf(D(2027, 9, 26), D(2027, 10, 9))),
    )

    /** 在线拉取的最新安排；为空时使用内置数据 */
    @Volatile
    private var remote: List<HolidayRange>? = null

    /** 数据来源说明，供设置页展示 */
    @Volatile
    var sourceLabel: String = "内置数据"
        private set

    /** 在线数据的更新时间戳 */
    @Volatile
    var updatedAtMillis: Long = 0L
        private set

    /**
     * 用在线数据覆盖内置数据。
     * 只替换在线数据实际覆盖到的年份，其余年份继续沿用上一份在线数据或内置安排，
     * 避免某一年拉取失败时整年的假期与调休标记一起消失。
     */
    fun applyRemote(online: List<HolidayRange>, updatedAt: Long) {
        if (online.isEmpty()) return
        val covered = online.map { it.start.year }.toSet()
        val previousYears = remote.orEmpty().map { it.start.year }.toSet() - covered
        val builtInYears = entries.map { it.start.year }.toSet() - covered - previousYears
        remote = online +
            remote.orEmpty().filter { it.start.year in previousYears } +
            entries.filter { it.start.year in builtInYears }
        sourceLabel = "在线数据"
        updatedAtMillis = updatedAt
    }

    fun resetToBuiltIn() {
        remote = null
        sourceLabel = "内置数据"
        updatedAtMillis = 0L
    }

    /** 当前生效的数据集：优先在线数据，失败回退内置 */
    private val active: List<HolidayRange>
        get() = remote ?: entries

    /** 指定年份的节假日安排 */
    fun ofYear(year: Int): List<HolidayRange> = active.filter { it.start.year == year }

    /** 已录入数据的年份，升序 */
    fun years(): List<Int> = active.map { it.start.year }.distinct().sorted()

    /** 覆盖指定日期的假期；不在任何假期内返回 null */
    fun holidayOn(date: LocalDate): HolidayRange? = active.firstOrNull { it.covers(date) }

    /** 指定日期是否为调休上班日 */
    fun isMakeupWorkday(date: LocalDate): Boolean = active.any { date in it.workdays }

    /**
     * 课表表头与教学周历共用的「休/班」角标判定。
     *
     * 口径（D-2 = A，2027-01-02 负责人确认）：法定假期优先。
     * - 法定假期区间内：一律「休」，日程/提醒/下一节课/桌面组件同步停课（不覆盖为教务课程）。
     * - 国务院补班日：不自动补课，仅当教务课表（含停课/调课/补课调整）当天确有课时才「班」。
     * - 学校临时补课/调课以临时调课功能或教务通知为准；角标为参考，以学校通知为准。
     * - 其余情况不标。
     *
     * @param hasClass 当天是否有课（按教务课表合并临时调课后判断）
     */
    fun badgeFor(date: LocalDate, hasClass: Boolean): String? = when {
        holidayOn(date) != null -> "休"
        isMakeupWorkday(date) && hasClass -> "班"
        else -> null
    }
}
