package com.fengkao.timetable.data.dongdian

import com.fengkao.timetable.data.TermSpec
import com.fengkao.timetable.data.local.ScheduleCache
import com.fengkao.timetable.data.local.AppSettings
import com.fengkao.timetable.data.model.CachedSchedule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate

internal class DongdianImportRepository(
    private val cache: ScheduleCache,
) {
    suspend fun suggestedMonday(term: TermSpec, settings: AppSettings): LocalDate {
        val existing = withContext(Dispatchers.IO) { cache.load(term) }
        return settings.termStartFor(term, existing).with(DayOfWeek.MONDAY)
    }

    suspend fun save(semester: DongdianSemester, monday: LocalDate): Unit = withContext(Dispatchers.IO) {
        require(monday.dayOfWeek == DayOfWeek.MONDAY)
        cache.save(
            CachedSchedule(
                xnm = semester.term.xnm,
                term = semester.term.term,
                fetchedAt = System.currentTimeMillis(),
                courses = semester.courses,
                firstWeekMonday = monday.toEpochDay(),
                importedWeekCount = semester.maxWeek,
                practiceNotes = semester.practiceNotes,
            ),
        )
    }
}
