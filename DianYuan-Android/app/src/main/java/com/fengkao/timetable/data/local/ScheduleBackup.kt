package com.fengkao.timetable.data.local

import com.fengkao.timetable.data.TermSpec
import com.fengkao.timetable.data.model.CachedSchedule
import com.fengkao.timetable.data.model.CustomCourse
import com.fengkao.timetable.data.model.StudentInfo
import com.fengkao.timetable.data.model.PeriodTime
import com.fengkao.timetable.data.model.defaultPeriodTimes
import com.fengkao.timetable.data.model.validPeriodTimes
import kotlinx.serialization.Serializable
import kotlinx.serialization.Required
import kotlinx.serialization.json.Json
import java.io.InputStream
import java.time.LocalDate

@Serializable
internal data class ScheduleBackup(
    @Required val format: String = "dongdian-timetable",
    @Required val version: Int = 1,
    val semesters: List<CachedSchedule>,
    val manualCourses: List<CustomCourse>,
    val customPeriods: List<PeriodTime>? = null,
) {
    fun encode(): String = json.encodeToString(serializer(), this)

    companion object {
        private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
        private const val MaxSize = 2 * 1024 * 1024

        fun from(cache: ScheduleCache, settings: AppSettings): ScheduleBackup = ScheduleBackup(
            semesters = cache.allSchedules().sortedBy { TermSpec(it.xnm, it.term).rank }.map { saved ->
                val term = TermSpec(saved.xnm, saved.term)
                saved.copy(student = StudentInfo(), firstWeekMonday = settings.termStartFor(term, saved).toEpochDay())
            },
            manualCourses = settings.customCourses,
            customPeriods = settings.periodTimes().takeUnless { it == defaultPeriodTimes() },
        )

        fun read(stream: InputStream): ScheduleBackup {
            val result = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8_192)
            while (true) {
                val size = stream.read(buffer)
                if (size < 0) break
                require(result.size() + size <= MaxSize)
                result.write(buffer, 0, size)
            }
            val bytes = result.toByteArray()
            require(bytes.size <= MaxSize)
            val data = json.decodeFromString(serializer(), bytes.toString(Charsets.UTF_8))
            require(data.version == 1 && data.format == "dongdian-timetable")
            require(data.customPeriods == null || validPeriodTimes(data.customPeriods))
            require(data.semesters.size <= 60 && data.manualCourses.size <= 400)
            require(data.semesters.distinctBy { it.xnm to it.term }.size == data.semesters.size)
            require(data.semesters.all { term ->
                term.xnm in 2000..2099 && term.term in 1..3 && term.importedWeekCount in 0..40 &&
                    term.practiceNotes.length <= 4_000 &&
                    (term.firstWeekMonday == null || LocalDate.ofEpochDay(term.firstWeekMonday).year in 2000..2101) &&
                    term.courses.size <= 400 && term.courses.all { course ->
                        course.name.isNotBlank() && course.name.length <= 160 && course.place.length <= 160 &&
                            course.teacher.length <= 160 && validSlot(course.dayOfWeek, course.startPeriod, course.endPeriod) &&
                            course.weeks.isNotEmpty() && course.weeks.size <= 40 && course.weeks.all { it in 1..40 }
                    }
            })
            require(data.manualCourses.all { course ->
                course.name.isNotBlank() && course.name.length <= 160 && course.place.length <= 160 &&
                    course.teacher.length <= 160 && validSlot(course.dayOfWeek, course.startPeriod, course.endPeriod) &&
                    course.startWeek in 1..40 && course.endWeek in course.startWeek..40 &&
                    (!course.oddOnly || !course.evenOnly) && course.termKey.length <= 16
            })
            return data.copy(semesters = data.semesters.map { it.copy(student = StudentInfo()) })
        }

        private fun validSlot(day: Int, first: Int, last: Int): Boolean =
            day in 1..7 && first in 1..20 && last in first..20
    }
}
