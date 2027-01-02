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

    private fun sitOf(input: TizhiInput) = evaluateTizhi(input).items.single { it.key == "sit" }

    @Test fun sitReachNullIsUnfilledAndScoresZero() {
        val r = evaluateTizhi(base().copy(sitReach = null))
        val sit = r.items.single { it.key == "sit" }
        assertEquals("未填", sit.display)
        assertEquals(0, sit.score)
        // 未填不计入已填项（base() 只有身高体重 → BMI 一项）
        assertEquals(1, r.filledCount)
    }

    @Test fun sitReachZeroIsValidScoreForMaleLower() {
        // 男大一评分表最低阈值为 -1.3，0 cm 应落在 20 分档，而不是被当成未填
        val sit = sitOf(base().copy(sitReach = 0.0))
        assertEquals("0 cm", sit.display)
        assertEquals(20, sit.score)
    }

    @Test fun sitReachNegativeValuesScoreAndDisplay() {
        // 男大一 -1.0 落入 10 分档（阈值 -1.3）
        val minusOne = sitOf(base().copy(sitReach = -1.0))
        assertEquals("-1 cm", minusOne.display)
        assertEquals(10, minusOne.score)
        // 低于最低阈值仍按 0 分，但已填写
        val minusFive = sitOf(base().copy(sitReach = -5.0))
        assertEquals("-5 cm", minusFive.display)
        assertEquals(0, minusFive.score)
        // 负值也算已填写：BMI + 坐位体前屈 = 2 项
        assertEquals(2, evaluateTizhi(base().copy(sitReach = -5.0)).filledCount)
    }

    @Test fun sitReachFemaleZeroAndPositiveScore() {
        val female = base().copy(gender = "female", sitReach = 0.0)
        val zero = sitOf(female)
        assertEquals("0 cm", zero.display)
        assertEquals(0, zero.score)
        // 女大一阈值最高 25.8 → 100 分
        assertEquals(100, sitOf(female.copy(sitReach = 26.0)).score)
        assertEquals(100, sitOf(base().copy(sitReach = 25.0)).score)
    }

    @Test fun parseSitReachHandlesBlankAndNegative() {
        assertEquals(null, parseSitReach(""))
        assertEquals(null, parseSitReach("   "))
        assertEquals(null, parseSitReach("-"))
        assertEquals(0.0, parseSitReach("0")!!, 1e-9)
        assertEquals(-5.0, parseSitReach("-5")!!, 1e-9)
        assertEquals(-3.25, parseSitReach(" -3.25 ")!!, 1e-9)
        assertEquals(12.5, parseSitReach("12.5")!!, 1e-9)
    }
}
