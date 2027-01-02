package com.fengkao.timetable.data.dongdian

import com.fengkao.timetable.data.TermSpec
import com.fengkao.timetable.data.local.AppSettings
import com.fengkao.timetable.data.local.ScheduleCache
import com.fengkao.timetable.data.model.CustomCourse
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.LocalDate

class DongdianSemesterTest {
    @get:Rule val folder = TemporaryFolder()

    private fun entry(weeks: String, parity: Int, day: Int = 3) =
        """{"name":" 电力系统分析 ","teacher":"李老师","room":"一教302","day":$day,"startNode":1,"endNode":2,"weeks":"$weeks","parity":$parity}"""

    private fun payload(courses: String = entry("1-8，11、13至15", 1), term: String = "2026-2027-1", notes: String = "实践 第17周") =
        """{"status":"ready","semester":"$term","courses":[$courses],"remarks":"$notes","maxWeek":12}"""

    @Test fun importsFieldsAndExactWeeks() {
        val semester = DongdianSemester.parse(payload())
        val first = semester.courses.single()
        assertEquals(TermSpec(2026, 1), semester.term)
        assertEquals(15, semester.maxWeek)
        assertEquals("实践 第17周", semester.practiceNotes)
        assertEquals("电力系统分析", first.name)
        assertEquals("李老师", first.teacher)
        assertEquals("一教302", first.place)
        assertEquals(3, first.dayOfWeek)
        assertEquals(1, first.startPeriod)
        assertEquals(2, first.endPeriod)
        assertEquals(listOf(1, 3, 5, 7, 11, 13, 15), first.weeks)
        assertTrue(first.weeksText.endsWith("（单周）"))
    }

    @Test fun handlesEvenWeeksDeduplicationAndPracticeOnlyTerms() {
        val repeated = entry("2-6,8", 2) + "," + entry("2-6，8", 2)
        assertEquals(listOf(2, 4, 6, 8), DongdianSemester.parse(payload(repeated)).courses.single().weeks)
        val summer = DongdianSemester.parse(payload(courses = "", term = "2026-2027-3"))
        assertTrue(summer.courses.isEmpty())
        assertEquals(TermSpec(2026, 3), summer.term)
    }

    /**
     * 教务会把同一门课在同一时段拆成多段周次下发（1-8 周 + 10-16 周）。
     * JS 层去重 key 含 weeks（national_timetable_extract.js:548），两条本来都会保留，
     * 这里锁定 Kotlin 侧不会再把它们并掉。
     */
    @Test fun keepsSegmentsThatDifferOnlyByWeekRange() {
        val split = entry("1-8", 0) + "," + entry("10-16", 0)
        val courses = DongdianSemester.parse(payload(split)).courses
        assertEquals(2, courses.size)
        assertEquals(listOf(1, 2, 3, 4, 5, 6, 7, 8), courses[0].weeks)
        assertEquals(listOf(10, 11, 12, 13, 14, 15, 16), courses[1].weeks)
    }

    /**
     * 反证用例：唯一会让旧实现「丢条」的形状是「解析后 weeks 相同、只有周次写法不同」。
     * 这不是丢数据——`2-6,8周` 与 `2-6，8周`（半角/全角逗号）是同一条课，
     * 必须合并成 1 条，否则课表格子里会画出两块重叠课程。
     * 曾经尝试把去重改成 `.distinct()`，该用例（与 handlesEvenWeeksDeduplication…）会从 1 变成 2，
     * 即重复膨胀 100%，已回退。
     */
    @Test fun mergesTextualVariantsOfSameParsedWeeks() {
        val two = entry("1-8", 1) + "," + entry("1,3,5,7", 0)
        val courses = DongdianSemester.parse(payload(two)).courses
        assertEquals(1, courses.size)
        assertEquals(listOf(1, 3, 5, 7), courses.single().weeks)
    }

    /** 同一份数据解析两次条数必须一致：去重幂等，改成 .distinct() 不能造成膨胀。 */
    @Test fun repeatedParseKeepsCourseCountStable() {
        val mixed = listOf(
            entry("1-8", 0), entry("10-16", 0), entry("1-16", 0),
            entry("1-8", 2), entry("2-16", 2), entry("1-16", 0, day = 5),
        ).joinToString(",")
        val once = DongdianSemester.parse(payload(mixed)).courses
        val twice = DongdianSemester.parse(payload(mixed)).courses
        assertEquals(6, once.size)
        assertEquals(once, twice)
    }

    @Test fun rejectsInvalidAcademicYearUnknownRangesAndEmptyResults() {
        val bad = listOf(
            payload(term = "2026-2028-1"), payload(entry("1-41", 0)), payload(entry("2", 1)),
            payload(entry("第一周", 0)), payload(entry("1", 0, day = 8)), payload("", notes = ""),
            payload().replace("\"parity\":1", "\"parity\":5"), payload() + " ".repeat(240_000),
        )
        for (input in bad) {
            assertThrows(IllegalArgumentException::class.java) { DongdianSemester.parse(input) }
        }
        assertEquals("waiting", DongdianSemester.status("""{"status":"waiting"}"""))
        assertEquals(null, DongdianSemester.status("null"))
    }

    @Test fun weeksEstimatedFlagIsPreservedAndDefaultsFalse() {
        val estimated = entry("1-16", 0).replace("}", ",\"weeksEstimated\":true}")
        val course = DongdianSemester.parse(payload(estimated)).courses.single()
        assertTrue(course.weeksEstimated)
        assertEquals("", course.weeksText)

        // 旧缓存 / 旧分享没有该字段 → 默认 false，周次文案保持原样
        val legacy = DongdianSemester.parse(payload(entry("1-8", 0))).courses.single()
        assertEquals(false, legacy.weeksEstimated)
        assertEquals("1-8周", legacy.weeksText)
    }

    @Test fun dedupPrefersNonEstimatedCourseRegardlessOfOrder() {
        val estimated = entry("1-8", 0).replace("}", ",\"weeksEstimated\":true}")
        val precise = entry("1-8", 0)
        val estFirst = DongdianSemester.parse(payload("$estimated,$precise")).courses.single()
        assertEquals(false, estFirst.weeksEstimated)
        assertEquals("1-8周", estFirst.weeksText)
        val estLast = DongdianSemester.parse(payload("$precise,$estimated")).courses.single()
        assertEquals(false, estLast.weeksEstimated)
        // 只有估算条目时保留估算标记
        val onlyEst = DongdianSemester.parse(payload(estimated)).courses.single()
        assertEquals(true, onlyEst.weeksEstimated)
    }

    @Test fun errorPayloadReportsReadableMessageInsteadOfNull() {
        val login = assertThrows(IllegalArgumentException::class.java) {
            DongdianSemester.parse("""{"status":"login_required","message":"会话已过期"}""")
        }
        assertTrue(login.message!!.contains("status=login_required"))
        assertTrue(login.message!!.contains("会话已过期"))
        assertTrue(!login.message!!.contains("msg=null"))

        val cleaned = assertThrows(IllegalArgumentException::class.java) {
            DongdianSemester.parse("""{"status":"error","message":"<b>系统</b><br>维护中\n请稍后"}""")
        }
        assertTrue(cleaned.message!!.contains("系统 维护中 请稍后"))

        val noMessage = assertThrows(IllegalArgumentException::class.java) {
            DongdianSemester.parse("""{"status":"timeout"}""")
        }
        assertTrue(noMessage.message!!.contains("msg=未提供"))
    }

    @Test fun reimportReplacesOnlySchoolTermAndKeepsSeparateLocalPreferences() = runBlocking {
        val repo = DongdianImportRepository(ScheduleCache(folder.root))
        val first = DongdianSemester.parse(payload())
        val previousTerm = DongdianSemester.parse(payload(term = "2025-2026-2"))
        val firstMonday = LocalDate.of(2026, 9, 7)
        repo.save(first, firstMonday)
        repo.save(previousTerm, LocalDate.of(2026, 3, 2))
        val cache = ScheduleCache(folder.root)
        assertEquals(firstMonday, repo.suggestedMonday(first.term, AppSettings()))

        val customMonday = firstMonday.plusWeeks(1)
        val custom = CustomCourse("个人课程", dayOfWeek = 1, startPeriod = 1, endPeriod = 2, startWeek = 1, endWeek = 16)
        val settings = AppSettings(
            customTermStarts = mapOf("2026_1" to customMonday.toEpochDay().toString()),
            customCourses = listOf(custom),
            termWeeks = 16,
        )
        val updated = DongdianSemester.parse(payload(entry("20~25", 2), notes = "新实践备注"))
        repo.save(updated, repo.suggestedMonday(first.term, settings))
        val saved = checkNotNull(cache.load())
        assertEquals(listOf(20, 22, 24), saved.courses.single().weeks)
        assertEquals(customMonday.toEpochDay(), saved.firstWeekMonday)
        assertEquals("新实践备注", saved.practiceNotes)
        assertEquals(24, settings.effectiveTermWeeks(saved))
        assertEquals("实践 第17周", cache.load(previousTerm.term)?.practiceNotes)
        assertEquals(setOf(first.term, previousTerm.term), cache.availableTerms())
        assertEquals(listOf(custom), settings.customCourses)
    }
}
