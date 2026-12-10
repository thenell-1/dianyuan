package com.fengkao.timetable.data.comprehensive

import com.fengkao.timetable.data.dongdian.SemesterTranscript
import com.fengkao.timetable.data.dongdian.TranscriptData
import com.fengkao.timetable.data.model.GradeEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GradeVerifierTest {

    private fun transcriptOf(vararg entries: Triple<String, Double, Double>): TranscriptData =
        TranscriptData(
            fetchedAt = 0L,
            semesters = listOf(
                SemesterTranscript(
                    xnm = 2025,
                    term = 1,
                    courses = entries.map { (name, score, credit) ->
                        GradeEntry(course = name, type = "必修", credits = credit, score = score, gpa = 3.0)
                    },
                ),
            ),
        )

    @Test
    fun `成绩一致计入 matched 且无 mismatch`() {
        val user = listOf(CourseRow("高等数学", "85", "4"))
        val report = GradeVerifier.compare(user, transcriptOf(Triple("高等数学", 85.0, 4.0)))
        assertEquals(1, report.matched)
        assertTrue(report.mismatches.isEmpty())
        assertTrue(report.eduOnly.isEmpty())
        assertTrue(report.userOnly.isEmpty())
    }

    @Test
    fun `成绩不一致归入 mismatches 并记录双方分数`() {
        val user = listOf(CourseRow("高等数学", "80", "4"))
        val report = GradeVerifier.compare(user, transcriptOf(Triple("高等数学", 85.0, 4.0)))
        assertEquals(1, report.mismatches.size)
        val m = report.mismatches.first()
        assertEquals(0, m.courseIndex)
        assertEquals(80.0, m.userScore!!, 0.0)
        assertEquals(85.0, m.eduScore, 0.0)
        assertEquals(0, report.matched)
    }

    @Test
    fun `课程名空白归一化后仍匹配（忽略空格与大小写）`() {
        val user = listOf(CourseRow(" 大学 英语 ", "90", "2"))
        val report = GradeVerifier.compare(user, transcriptOf(Triple("大学英语", 90.0, 2.0)))
        assertEquals(1, report.matched)
        assertTrue(report.mismatches.isEmpty())
    }

    @Test
    fun `教务独有课程进入 eduOnly`() {
        val user = listOf(CourseRow("高等数学", "85", "4"))
        val report = GradeVerifier.compare(
            user,
            transcriptOf(Triple("高等数学", 85.0, 4.0), Triple("大学物理", 78.0, 3.0)),
        )
        assertEquals(1, report.eduOnly.size)
        assertEquals("大学物理", report.eduOnly.first().name)
        assertEquals(78.0, report.eduOnly.first().score, 0.0)
    }

    @Test
    fun `用户录入但教务没有的进入 userOnly`() {
        val user = listOf(CourseRow("高等数学", "85", "4"), CourseRow("形势与政策", "92", "1"))
        val report = GradeVerifier.compare(user, transcriptOf(Triple("高等数学", 85.0, 4.0)))
        assertEquals(listOf("形势与政策"), report.userOnly)
    }

    @Test
    fun `同名重修取教务最高分`() {
        val sem1 = SemesterTranscript(2024, 2, listOf(GradeEntry("高等数学", "必修", 4.0, 55.0, 1.0)))
        val sem2 = SemesterTranscript(2025, 1, listOf(GradeEntry("高等数学", "必修", 4.0, 88.0, 3.7)))
        val transcript = TranscriptData(0L, listOf(sem1, sem2))
        val user = listOf(CourseRow("高等数学", "60", "4"))
        val report = GradeVerifier.compare(user, transcript)
        assertEquals(88.0, report.mismatches.first().eduScore, 0.0)
    }

    @Test
    fun `用户未填分归入 mismatch 且 userScore 为 null`() {
        val user = listOf(CourseRow("高等数学", "", "4"))
        val report = GradeVerifier.compare(user, transcriptOf(Triple("高等数学", 85.0, 4.0)))
        assertEquals(1, report.mismatches.size)
        assertNull(report.mismatches.first().userScore)
    }

    @Test
    fun `四舍五入相等视为一致`() {
        val user = listOf(CourseRow("高等数学", "84.6", "4"))
        val report = GradeVerifier.compare(user, transcriptOf(Triple("高等数学", 85.0, 4.0)))
        assertEquals(1, report.matched)
        assertTrue(report.mismatches.isEmpty())
    }

    @Test
    fun `transcript 编解码往返不丢字段`() {
        val data = transcriptOf(Triple("高等数学", 85.0, 4.0))
        val raw = GradeVerifier.encodeTranscript(data)
        val decoded = GradeVerifier.decodeTranscript(raw)
        assertEquals(1, decoded!!.semesters.size)
        assertEquals("高等数学", decoded.semesters.first().courses.first().course)
        assertEquals(85.0, decoded.semesters.first().courses.first().score, 0.0)
    }
}
