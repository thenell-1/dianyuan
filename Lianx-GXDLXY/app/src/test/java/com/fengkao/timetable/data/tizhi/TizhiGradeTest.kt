package com.fengkao.timetable.data.tizhi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TizhiGradeTest {

    private fun base() = TizhiInput(heightCm = 170.0, weightKg = 60.0)

    @Test fun eduScoreWinsOverManual() {
        // 优先级：教务成绩 > 手动总分
        val r = evaluateTizhi(base().copy(overrideScore = 82.0, manualTotal = 65.0))
        assertEquals(82.0, r.total, 1e-9)
        assertTrue(r.fromEdu)
        assertFalse(r.fromManual)
        assertEquals("良好", r.grade)
    }

    @Test fun manualScoreUsedWhenNoEdu() {
        // 大二场景：教务无数据时直接用公布的总分
        val r = evaluateTizhi(base().copy(manualTotal = 59.5))
        assertEquals(59.5, r.total, 1e-9)
        assertFalse(r.fromEdu)
        assertTrue(r.fromManual)
        assertEquals("不及格", r.grade)
    }

    @Test fun itemsUsedWhenNoRecord() {
        // 无成绩记录时回到七项加权
        val r = evaluateTizhi(base())
        assertFalse(r.fromEdu)
        assertFalse(r.fromManual)
        assertEquals(r.computedTotal, r.total, 1e-9)
    }

    @Test fun manualTotalBelow50FlagsGraduationRisk() {
        assertTrue(evaluateTizhi(base().copy(manualTotal = 48.0)).belowGraduation)
        assertFalse(evaluateTizhi(base().copy(manualTotal = 50.0)).belowGraduation)
    }
}
