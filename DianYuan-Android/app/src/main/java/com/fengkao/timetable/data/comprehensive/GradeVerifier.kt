package com.fengkao.timetable.data.comprehensive

import com.fengkao.timetable.data.dongdian.TranscriptData
import com.fengkao.timetable.data.model.GradeEntry
import kotlinx.serialization.json.Json
import kotlin.math.round

/** 教务系统成绩与用户录入课程的比对结果（仅供参考，非校方口径）。 */
internal data class GradeVerifyReport(
    /** 课程名匹配且成绩一致（四舍五入后相等）的门数。 */
    val matched: Int,
    /** 课程名匹配但成绩不一致（含用户未填分）的条目，可逐条覆盖。 */
    val mismatches: List<GradeMismatch>,
    /** 教务系统有、用户未录入的课程。 */
    val eduOnly: List<EduCourse>,
    /** 用户已录入、教务系统未查到的课程名（可能未出分/非本学期/名称不一致）。 */
    val userOnly: List<String>,
)

internal data class GradeMismatch(
    val courseIndex: Int,
    val name: String,
    /** 用户录入分；null 表示用户未填分。 */
    val userScore: Double?,
    val eduScore: Double,
    val userCredit: Double,
    val eduCredit: Double,
)

internal data class EduCourse(
    val name: String,
    val score: Double,
    val credit: Double,
)

/**
 * 教务联动校验核心：把教务抓回的成绩单与用户在综测页录入的课程逐条比对。
 * 课程名归一化（去空白、转小写）后精确匹配；同名重修取教务最高分。
 */
internal object GradeVerifier {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encodeTranscript(data: TranscriptData): String =
        json.encodeToString(TranscriptData.serializer(), data)

    fun decodeTranscript(raw: String): TranscriptData? =
        runCatching { json.decodeFromString(TranscriptData.serializer(), raw) }.getOrNull()

    fun compare(userCourses: List<CourseRow>, transcript: TranscriptData): GradeVerifyReport {
        // 教务成绩展平：同名课程取最高分（补考/重修覆盖）
        val eduByName = linkedMapOf<String, GradeEntry>()
        transcript.semesters.flatMap { it.courses }.forEach { entry ->
            val key = normalize(entry.course)
            if (key.isBlank()) return@forEach
            val prev = eduByName[key]
            if (prev == null || entry.score > prev.score) eduByName[key] = entry
        }

        val userMatched = BooleanArray(userCourses.size)
        val mismatches = mutableListOf<GradeMismatch>()
        var matched = 0
        userCourses.forEachIndexed { idx, c ->
            val key = normalize(c.name)
            if (key.isBlank()) return@forEachIndexed
            val edu = eduByName[key] ?: return@forEachIndexed
            userMatched[idx] = true
            val userScore = c.score.toDoubleOrNull()
            if (userScore != null && roundEqual(userScore, edu.score)) {
                matched++
            } else {
                mismatches += GradeMismatch(
                    courseIndex = idx,
                    name = c.name.ifBlank { edu.course },
                    userScore = userScore,
                    eduScore = edu.score,
                    userCredit = c.credit.toDoubleOrNull() ?: 0.0,
                    eduCredit = edu.credits,
                )
            }
        }

        val matchedUserKeys = userCourses
            .map { normalize(it.name) }
            .filter { it.isNotBlank() }
            .toSet()
        val eduOnly = eduByName.entries
            .filter { (k, _) -> k !in matchedUserKeys }
            .map { (_, v) -> EduCourse(v.course, v.score, v.credits) }
        val userOnly = userCourses
            .filterIndexed { i, _ -> !userMatched[i] }
            .mapNotNull { it.name.takeIf { n -> n.isNotBlank() } }

        return GradeVerifyReport(matched, mismatches, eduOnly, userOnly)
    }

    /** 归一化课程名：去首尾与内部空白、转小写（中文不受影响），用于精确匹配。 */
    internal fun normalize(name: String): String =
        name.trim().replace(Regex("\\s+"), "").lowercase()

    private fun roundEqual(a: Double, b: Double): Boolean = round(a) == round(b)
}
