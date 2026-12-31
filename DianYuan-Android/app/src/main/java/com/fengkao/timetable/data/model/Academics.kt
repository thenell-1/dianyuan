package com.fengkao.timetable.data.model

import com.fengkao.timetable.data.TermSpec
import kotlinx.serialization.Serializable
import java.time.LocalDate

@Serializable
data class GradeEntry(
    val course: String,
    val type: String,
    val credits: Double,
    val score: Double,
    val gpa: Double,
    val courseworkScore: Double? = null,
    val finalScore: Double? = null,
)

@Serializable
data class ExamNote(
    val id: String,
    val academicYear: Int,
    val semester: Int,
    val course: String,
    val examEpochDay: Long,
    val place: String = "",
    val memo: String = "",
) {
    val date: LocalDate get() = LocalDate.ofEpochDay(examEpochDay)
    fun belongsTo(term: TermSpec) = academicYear == term.xnm && semester == term.term
}

internal object AcademicSamples {
    private val current = listOf(
        GradeEntry("电力系统分析", "必修", 4.0, 93.0, 4.0, 96.0, 91.0),
        GradeEntry("电机学", "必修", 4.0, 89.0, 3.7, 90.0, 88.0),
        GradeEntry("自动控制原理", "专业必修", 3.0, 91.0, 3.9, 95.0, 89.0),
        GradeEntry("电路原理", "专业必修", 4.0, 86.0, 3.5, 92.0, 83.0),
        GradeEntry("继电保护原理", "专业必修", 3.5, 88.0, 3.7, 90.0, 87.0),
        GradeEntry("电工电子技术", "必修", 3.0, 84.0, 3.3, 86.0, 83.0),
        GradeEntry("高电压技术", "专业选修", 2.5, 90.0, 3.9, 94.0, 88.0),
        GradeEntry("PLC 控制技术", "专业选修", 2.0, 82.0, 3.3, 88.0, 79.0),
        GradeEntry("电气工程实践", "实践", 2.5, 92.0, 4.0, 96.0, 90.0),
    )
    private val foundation = listOf("高等数学", "大学物理", "线性代数", "概率论", "工程制图", "模拟电子技术")
    val termNames = listOf("大一上", "大一下", "大二上", "大二下", "大三上", "大三下")

    fun transcript(latest: TermSpec): List<Pair<TermSpec, List<GradeEntry>>> {
        val lastRegular = latest.xnm * 2 + (latest.term - 1).coerceIn(0, 1)
        return (0..5).map { offset ->
            val index = lastRegular - 5 + offset
            val term = TermSpec(index / 2, index % 2 + 1)
            val rows = if (offset == 5) current else List(6) { course ->
                val score = (71 + offset * 3 + (course * 3) % 13).toDouble()
                GradeEntry(foundation[(course + offset) % foundation.size], if (course < 4) "必修" else "选修",
                    2.0 + (course % 3), score, (score - 50) / 10, score + 2, score - 1)
            }
            (if (offset == 5) latest else term) to rows
        }
    }
}

internal fun List<GradeEntry>.averageGpa(): Double =
    if (isEmpty()) 0.0 else sumOf { it.gpa * it.credits } / sumOf { it.credits }

internal fun List<GradeEntry>.weightedScore(): Double =
    if (isEmpty()) 0.0 else sumOf { it.score * it.credits } / sumOf { it.credits }
