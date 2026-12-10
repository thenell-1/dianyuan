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

    /** 指定年份的节假日安排 */
    fun ofYear(year: Int): List<HolidayRange> = entries.filter { it.start.year == year }

    /** 已录入数据的年份，升序 */
    fun years(): List<Int> = entries.map { it.start.year }.distinct().sorted()

    /** 覆盖指定日期的假期；不在任何假期内返回 null */
    fun holidayOn(date: LocalDate): HolidayRange? = entries.firstOrNull { it.covers(date) }

    /** 指定日期是否为调休上班日 */
    fun isMakeupWorkday(date: LocalDate): Boolean = entries.any { date in it.workdays }
}
