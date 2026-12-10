/*
 * Adapted from Dongdian Timetable v0.1.4 (Apache-2.0).
 * SPDX-License-Identifier: Apache-2.0
 */
package com.fengkao.timetable.data.dongdian

import com.fengkao.timetable.data.TermSpec
import com.fengkao.timetable.data.model.CourseBlock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

internal data class DongdianSemester(
    val term: TermSpec,
    val maxWeek: Int,
    val courses: List<CourseBlock>,
    val practiceNotes: String,
) {
    companion object {
        private const val MaxPayloadLength = 240_000
        private val format = Json { ignoreUnknownKeys = true }
        private val semesterId = Regex("""(20\d{2})-(20\d{2})-([1-3])""")
        private val weekRange = Regex("""(\d{1,2})(?:\s*[-~～–至]\s*(\d{1,2}))?""")

        fun status(payload: String): String? {
            if (payload.length > MaxPayloadLength) return null
            val root = runCatching { format.parseToJsonElement(payload) }.getOrNull() as? JsonObject
            return (root?.get("status") as? JsonPrimitive)?.contentOrNull
        }

        fun parse(payload: String): DongdianSemester {
            require(payload.length <= MaxPayloadLength) { "payload too large: ${payload.length}" }
            val fields = format.decodeFromString<Page>(payload)
            require(fields.status == "ready") { "extract.js status=${fields.status}, msg=${(fields as? Map<*, *>)?.get("message")}" }
            require(fields.courses.size <= 300) { "too many courses: ${fields.courses.size}" }
            val id = semesterId.matchEntire(fields.semester) ?: error("semester id bad: ${fields.semester}")
            val (year, followingYear, term) = id.destructured
            require(followingYear.toInt() == year.toInt() + 1) { "semester year mismatch" }
            val notes = fields.remarks.trim()
            require(notes.length <= 4_000) { "remarks too long" }
            val courses = fields.courses.map(::parseCourse).distinctBy(::dedupKey)
            require(courses.isNotEmpty() || notes.isNotEmpty()) { "empty courses" }
            val lastCourseWeek = courses.maxOfOrNull { it.weeks.last() } ?: 1
            return DongdianSemester(
                TermSpec(year.toInt(), term.toInt()),
                maxOf(fields.maxWeek.coerceIn(1, 40), lastCourseWeek),
                courses,
                notes,
            )
        }

        /**
         * 课程去重键：`weeksText` 不参与身份判定。
         *
         * - `weeks: List<Int>`（解析后的周次集合）**在**键内，所以「同课名 + 同星期 + 同节次 + 同教室、
         *   周次不同」的两段（例：1-8 周 / 10-16 周）会各自保留，不会被合并；
         * - `weeksText` 只是展示文案，同一段周次可能写成 `2-6,8周` 或 `2-6，8周`（半角/全角逗号），
         *   也会带 `（单周）/（双周）` 后缀，这些都是同一条课，必须合并，否则课表格子里会出现两块重叠课程。
         *
         * 因此不要改成 `.distinct()`——那会把 weeksText 算进键里，全角逗号这类重复条目会翻倍。
         */
        private fun dedupKey(block: CourseBlock): CourseBlock = block.copy(weeksText = "")

        private fun parseCourse(course: Entry): CourseBlock {
            val name = course.name.trim()
            val room = course.room.trim()
            val teacher = course.teacher.trim()
            require(name.length in 1..160 && room.length <= 160 && teacher.length <= 160) {
                "bad course field: name='${name.take(40)}' room='${room.take(40)}' teacher='${teacher.take(20)}'"
            }
            require(course.day in 1..7 && course.startNode in 1..20) {
                "bad day/startNode: day=${course.day} startNode=${course.startNode} course='${name.take(30)}'"
            }
            require(course.endNode in course.startNode..20 && course.parity in 0..2) {
                "bad endNode/parity: startNode=${course.startNode} endNode=${course.endNode} parity=${course.parity} course='${name.take(30)}'"
            }
            require(course.weeks.length in 1..150) { "bad weeks text: '${course.weeks.take(60)}'" }
            val weeks = course.weeks.split(',', '，', '、').flatMap { part ->
                val range = weekRange.matchEntire(part.trim())
                    ?: throw IllegalArgumentException(
                        "weeks part unparsable: '${part.trim()}' full='${course.weeks.take(60)}'",
                    )
                val start = range.groupValues[1].toInt()
                val end = range.groupValues[2].toIntOrNull() ?: start
                require(start in 1..40 && end in start..40) { "weeks out of range: '$start-$end'" }
                (start..end).filter { week ->
                    course.parity == 0 || week % 2 == course.parity % 2
                }
            }.distinct().sorted()
            require(weeks.isNotEmpty()) { "weeks empty after parity filter: '${course.weeks}' parity=${course.parity}" }
            val suffix = when (course.parity) {
                1 -> "（单周）"
                2 -> "（双周）"
                else -> ""
            }
            return CourseBlock(
                name = name,
                place = room,
                teacher = teacher,
                campus = "",
                dayOfWeek = course.day,
                startPeriod = course.startNode,
                endPeriod = course.endNode,
                weeks = weeks,
                weeksText = "${course.weeks.trim()}周$suffix",
            )
        }
    }

    @Serializable
    private data class Page(
        val status: String,
        val semester: String,
        val maxWeek: Int,
        val remarks: String,
        val courses: List<Entry>,
    )

    @Serializable
    private data class Entry(
        val name: String,
        val teacher: String,
        val room: String,
        val day: Int,
        val startNode: Int,
        val endNode: Int,
        val weeks: String,
        val parity: Int,
    )
}
