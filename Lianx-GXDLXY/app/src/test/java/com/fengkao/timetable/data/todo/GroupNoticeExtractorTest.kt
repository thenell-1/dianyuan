package com.fengkao.timetable.data.todo

import com.fengkao.timetable.data.CampusZone
import com.fengkao.timetable.ui.navigation.DongdianTab
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime

class GroupNoticeExtractorTest {

    private val termStart = LocalDate.of(2026, 9, 7) // 第一周周一
    private val refNow = ZonedDateTime.of(2026, 11, 25, 19, 30, 0, 0, CampusZone) // 周三

    @Test
    fun flagsAmbiguousWeekendAndClockForConfirmation() {
        val msg = "同学们注意一下，刚才老师说第14周周末考电机学，闭卷，大家提前复习第1到6章！"
        val draft = GroupNoticeExtractor.extract(
            rawText = msg,
            termStart = termStart,
            knownCourses = listOf("高等数学", "电机学", "电力系统分析"),
            now = refNow,
        )
        assertEquals(TodoCategory.EXAM, draft.category)
        assertEquals("电机学考试", draft.title)
        assertEquals(14, draft.examWeek)
        assertEquals(6, draft.examDayOfWeek)
        assertEquals(7 * 1440, draft.suggestedLeadMinutes)
        assertTrue(draft.needsDateConfirmation)
        assertTrue(draft.needsTimeConfirmation)

        // 第14周周六 = 2026-09-07 + 13周 + 5天 = 2026-12-12 09:00
        val zdt = Instant.ofEpochMilli(checkNotNull(draft.deadlineMillis)).atZone(CampusZone)
        assertEquals(LocalDate.of(2026, 12, 12), zdt.toLocalDate())
        assertEquals(9, zdt.hour)
    }

    @Test
    fun extractsLongGroupActivityNoticeAndDeadline() {
        val msg = """
            @全体成员 各位同学好，关于第十八届“挑战杯”竞赛院级申报的通知：
            请各参赛团队务必于本周五下午5点半前将纸质申报表交至明理楼A205，电子版发至邮箱 1852752590@qq.com，逾期不候！
            收到请回复。
        """.trimIndent()
        val draft = GroupNoticeExtractor.extract(
            rawText = msg,
            termStart = termStart,
            now = refNow,
        )
        assertEquals(TodoCategory.ACTIVITY, draft.category)
        assertTrue(draft.title.contains("挑战杯"))
        assertTrue(draft.detail.contains("明理楼A205"))

        // 2026-11-25(周三) 的本周五下午5点半 = 2026-11-27 17:30
        val zdt = Instant.ofEpochMilli(checkNotNull(draft.deadlineMillis)).atZone(CampusZone)
        assertEquals(LocalDate.of(2026, 11, 27), zdt.toLocalDate())
        assertEquals(17, zdt.hour)
        assertEquals(30, zdt.minute)
    }

    @Test
    fun extractsTonightTodoWithChineseClock() {
        val msg = "【团支书通知】青年大学习第12期来啦，请大家今晚十点前提交截图发群里哈！"
        val draft = GroupNoticeExtractor.extract(
            rawText = msg,
            termStart = termStart,
            now = refNow,
        )
        val zdt = Instant.ofEpochMilli(checkNotNull(draft.deadlineMillis)).atZone(CampusZone)
        assertEquals(LocalDate.of(2026, 11, 25), zdt.toLocalDate())
        assertEquals(22, zdt.hour)
        assertEquals(0, zdt.minute)
        assertTrue(draft.title.isNotBlank())
    }

    @Test
    fun postponementUsesNewDateAndKeepsRoom() {
        val msg = "电机学考试原定本周五 14:00，改到下周三下午三点半。考场：明理楼 A205。"
        val draft = GroupNoticeExtractor.extractAll(msg, termStart, listOf("电机学"), refNow).single()
        assertEquals("明理楼 A205", draft.location)
        assertEquals(CampusTodo.millisOf(LocalDate.of(2026, 12, 2), 15, 30), draft.deadlineMillis)
        assertFalse(draft.needsDateConfirmation)
        assertFalse(draft.needsTimeConfirmation)
    }

    @Test
    fun findsSignupAndExamAsSeparateActions() {
        val msg = "报名截止本周五 ２０：００。电机学考试安排在下周三下午3点，考场：三教 ２０５。"
        val drafts = GroupNoticeExtractor.extractAll(msg, termStart, listOf("电机学"), refNow)
        assertEquals(2, drafts.size)
        assertEquals(CampusTodo.millisOf(LocalDate.of(2026, 11, 27), 20, 0), drafts[0].deadlineMillis)
        assertEquals(TodoCategory.EXAM, drafts[1].category)
        assertEquals("三教 205", drafts[1].location)
    }

    @Test
    fun thisMondayStaysInThisWeekAndDateOnlyRequiresClockChoice() {
        val msg = "本周一提交实验报告。收到请回复。"
        val draft = GroupNoticeExtractor.extractAll(msg, termStart, now = refNow).single()
        val date = Instant.ofEpochMilli(checkNotNull(draft.deadlineMillis)).atZone(CampusZone).toLocalDate()
        assertEquals(LocalDate.of(2026, 11, 23), date)
        assertTrue(draft.needsTimeConfirmation)
    }

    @Test
    fun copiedSenderTimestampIsNotADueDate() {
        val msg = "班长：18:14\n请本周五下午交实验报告。"
        val draft = GroupNoticeExtractor.extractAll(msg, termStart, now = refNow).single()
        assertTrue(draft.title.contains("实验报告"))
        assertTrue(draft.needsTimeConfirmation)
    }

    @Test
    fun ignoresAcknowledgementsAndCancelledAnnouncements() {
        for (text in listOf("收到，好的。", "电机学考试已取消，考场另行通知。", "下周三想去打球")) {
            assertTrue(GroupNoticeExtractor.extractAll(text, termStart, now = refNow).isEmpty())
        }
    }

    @Test
    fun bottomNavigationReplacesGradesWithTools() {
        assertEquals(
            listOf("课程", "日程", "工具箱", "我的"),
            DongdianTab.entries.map { it.title },
        )
    }
}
