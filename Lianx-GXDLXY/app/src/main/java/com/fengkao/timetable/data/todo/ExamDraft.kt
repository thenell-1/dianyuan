package com.fengkao.timetable.data.todo

import java.time.LocalDate

/**
 * 备考提醒生成草稿：预览阶段可逐条编辑，用户确认后才写入待办。
 *
 * @param courseName      课程名（与课表一致）
 * @param date            考试日期
 * @param startHour       开考时
 * @param startMinute     开考分
 * @param durationMinutes 考试时长（分钟）
 * @param location        考场（可为空，后续补充）
 */
data class ExamDraft(
    val courseName: String,
    val date: LocalDate,
    val startHour: Int,
    val startMinute: Int,
    val durationMinutes: Int = 120,
    val location: String = "",
)
