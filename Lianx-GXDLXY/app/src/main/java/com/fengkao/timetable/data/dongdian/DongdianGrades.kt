package com.fengkao.timetable.data.dongdian

import com.fengkao.timetable.data.TermCalculator
import com.fengkao.timetable.data.TermSpec
import com.fengkao.timetable.data.model.GradeEntry
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@Serializable
data class SemesterTranscript(
    val xnm: Int,
    val term: Int,
    val courses: List<GradeEntry>,
) {
    val spec: TermSpec get() = TermSpec(xnm, term)
}

@Serializable
data class TranscriptData(
    val fetchedAt: Long,
    val semesters: List<SemesterTranscript>,
) {
    val totalCourses: Int get() = semesters.sumOf { it.courses.size }
}

internal object DongdianGrades {
    private val json = Json { ignoreUnknownKeys = true }

    fun status(rawResult: String): String = decodeJsResult(rawResult)?.let { root ->
        runCatching {
            json.parseToJsonElement(root).jsonObject["status"]?.jsonPrimitive?.content
        }.getOrNull()
    } ?: "error"

    /** 抓取诊断：扫描到的候选数据行数 / 成功解析行数 / 丢弃行数。
     *
     * 用于区分「页面上根本没有成绩表」和「识别到成绩表但一行都没解析成功」，
     * 后者通常是成绩列格式不受支持（例如只有绩点没有分数、或等级制写法未覆盖）。
     */
    data class ExtractStats(
        val rows: Int = 0,
        val parsed: Int = 0,
        val dropped: Int = 0,
    )

    /** 读取 extract.js 带回的 `rows` / `parsed` / `dropped`；字段缺失或格式异常时全部按 0 处理。 */
    fun stats(rawResult: String): ExtractStats {
        val decoded = decodeJsResult(rawResult) ?: return ExtractStats()
        val obj = runCatching { json.parseToJsonElement(decoded).jsonObject }.getOrNull()
            ?: return ExtractStats()
        fun intOrZero(key: String): Int =
            (obj[key] as? JsonPrimitive)?.contentOrNull?.toIntOrNull() ?: 0
        return ExtractStats(
            rows = intOrZero("rows"),
            parsed = intOrZero("parsed"),
            dropped = intOrZero("dropped"),
        )
    }

    fun parse(rawResult: String, fallbackTerm: TermSpec = TermCalculator.autoTerm(TermCalculator.today())): TranscriptData? {
        val decoded = decodeJsResult(rawResult) ?: return null
        val obj = runCatching { json.parseToJsonElement(decoded).jsonObject }.getOrNull() ?: return null
        if (obj["status"]?.jsonPrimitive?.content != "ready") return null
        val arr = obj["items"]?.jsonArray ?: return null
        if (arr.isEmpty()) return null

        val grouped = linkedMapOf<TermSpec, MutableList<GradeEntry>>()
        for (el in arr) {
            val item = el.jsonObject
            val course = cleanCourseName(item["course"]?.jsonPrimitive?.content?.trim().orEmpty())
            val rawScore = item["rawScore"]?.jsonPrimitive?.content?.trim().orEmpty()
            if (course.isBlank() || rawScore.isBlank()) continue

            val score = parseScore(rawScore) ?: continue
            val credits = item["credits"]?.jsonPrimitive?.content?.trim()?.toDoubleOrNull()?.coerceIn(0.0, 30.0) ?: 1.0
            val gpa = item["gpa"]?.jsonPrimitive?.content?.trim()?.toDoubleOrNull()?.coerceIn(0.0, 5.0)
                ?: estimateGpa(score)
            val type = item["type"]?.jsonPrimitive?.content?.trim().orEmpty().ifBlank { "课程" }
            val regular = item["regular"]?.jsonPrimitive?.content?.trim()?.let(::parseScore)
            val finalExam = item["finalExam"]?.jsonPrimitive?.content?.trim()?.let(::parseScore)
            val termSpec = parseTerm(item["semester"]?.jsonPrimitive?.content.orEmpty()) ?: fallbackTerm

            grouped.getOrPut(termSpec) { mutableListOf() }.add(
                GradeEntry(
                    course = course.take(100),
                    type = type.take(30),
                    credits = credits,
                    score = score,
                    gpa = gpa,
                    courseworkScore = regular,
                    finalScore = finalExam,
                ),
            )
        }
        if (grouped.isEmpty()) return null
        val sorted = grouped.entries
            .sortedWith(compareBy({ it.key.xnm }, { it.key.term }))
            .map { (spec, list) ->
                SemesterTranscript(
                    xnm = spec.xnm,
                    term = spec.term,
                    courses = list.distinctBy { it.course },
                )
            }
        return TranscriptData(System.currentTimeMillis(), sorted)
    }

    /** 去掉课程名前的课程代码（如 “6666GB21 Linux操作系统应用” → “Linux操作系统应用”）。 */
    private fun cleanCourseName(raw: String): String =
        raw.replace(
            Regex("^[A-Za-z0-9][A-Za-z0-9_\\-]{4,23}[\\s:：\\-—]+(?=[\\u4e00-\\u9fa5A-Za-z])"),
            "",
        ).trim()

    private fun parseTerm(raw: String): TermSpec? {        val m = Regex("""(\d{4})\s*-\s*\d{4}\s*-\s*([1-3])""").find(raw) ?: return null
        val year = m.groupValues[1].toIntOrNull() ?: return null
        val term = m.groupValues[2].toIntOrNull() ?: return null
        return if (year in 2000..2099 && term in 1..3) TermSpec(year, term) else null
    }

    private fun parseScore(raw: String): Double? {
        raw.toDoubleOrNull()?.let { return it.coerceIn(0.0, 100.0) }
        return when {
            raw.contains("优") -> 95.0
            raw.contains("良") -> 85.0
            raw.contains("中") -> 75.0
            raw.contains("不及格") || raw.contains("不合格") || raw.contains("未通过") -> 45.0
            raw.contains("及格") || raw.contains("合格") || raw.contains("通过") || raw.contains("免修") -> 65.0
            else -> null
        }
    }

    private fun estimateGpa(score: Double): Double = when {
        score < 60.0 -> 0.0
        score >= 90.0 -> 4.0
        else -> ((score - 50.0) / 10.0 * 10.0).toInt() / 10.0
    }

    private fun decodeJsResult(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed == "null" || trimmed == "undefined") return null
        return if (trimmed.startsWith("\"")) {
            runCatching { json.decodeFromString<String>(trimmed) }.getOrNull()
        } else {
            trimmed
        }
    }
}
