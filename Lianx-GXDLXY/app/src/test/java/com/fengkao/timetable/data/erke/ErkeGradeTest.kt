package com.fengkao.timetable.data.erke

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ErkeGradeTest {

    @Test fun emptyCreditsIsNotQualified() {
        val r = calcErke(ErkeCredits())
        assertEquals("不合格", r.grade)
        assertNull(r.converted)
        assertFalse(r.fourTwoOk)
        // 4 个必选 + 后两类合计 + 总学分，共 6 条不满足
        assertEquals(6, r.missing.size)
    }

    @Test fun minimalFourTwoReachesQualified() {
        val r = calcErke(ErkeCredits(thought = 1.0, work = 1.0, volunteer = 1.0, sports = 1.0, skill = 1.0, other = 1.0))
        assertEquals(6.0, r.total, 0.001)
        assertEquals("合格", r.grade)
        assertEquals(60.0, r.converted!!, 0.001)
        assertTrue(r.fourTwoOk)
        assertTrue(r.missing.isEmpty())
    }

    @Test fun convertedScoreFollowsSchoolFormula() {
        // 制度原文示例：15 学分换算 82.5 分
        assertEquals(82.5, erkeConvertedScore(15.0), 0.001)
        assertEquals(100.0, erkeConvertedScore(22.0), 0.001)
        assertEquals(100.0, erkeConvertedScore(30.0), 0.001)
    }

    @Test fun gradeThresholds() {
        assertEquals("良好", calcErke(ErkeCredits(2.0, 2.0, 2.0, 2.0, 2.0, 2.0)).grade)
        assertEquals("优秀", calcErke(ErkeCredits(3.0, 3.0, 3.0, 3.0, 2.0, 2.0)).grade)
        assertEquals("满分", calcErke(ErkeCredits(4.0, 4.0, 4.0, 4.0, 3.0, 3.0)).grade)
    }

    @Test fun requiredFirstFourStillCheckedWhenTotalHigh() {
        val r = calcErke(ErkeCredits(thought = 0.5, work = 2.0, volunteer = 2.0, sports = 2.0, skill = 5.0, other = 5.0))
        assertFalse(r.fourTwoOk)
        assertTrue(r.missing.any { it.contains("思想成长") })
        assertEquals("优秀", r.grade)
    }

    @Test fun lastTwoCombinedThreshold() {
        // 后两类合计恰好 2 学分达标，差 0.1 即不达标
        assertTrue(calcErke(ErkeCredits(1.0, 1.0, 1.0, 1.0, 1.0, 1.0)).fourTwoOk)
        val short = calcErke(ErkeCredits(1.0, 1.0, 1.0, 1.0, 1.0, 0.9))
        assertFalse(short.fourTwoOk)
        assertTrue(short.missing.any { it.contains("职业技能/其他类别") })
    }
}
