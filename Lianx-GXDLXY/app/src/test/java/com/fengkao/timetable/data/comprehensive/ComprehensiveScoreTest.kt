package com.fengkao.timetable.data.comprehensive

import org.junit.Assert.*
import org.junit.Test

/**
 * 综测计算核心单测：与桌面 demo「综测计算器.html」的 calc() 逻辑对齐。
 * 纯 JVM，不依赖 Android。
 */
class ComprehensiveScoreTest {

    private fun sample() = ComprehensiveState(
        moral = MoralInput(b1 = 40.0, b2 = 20.0, b3 = 20.0, add = 3.0, sub = 1.0), // → 82
        courses = listOf(
            CourseRow("高数", "90", "4"),
            CourseRow("英语", "80", "3"),
            CourseRow("体育", "85", "1"),
        ),
        dev = DevInput(a = 2.0, b = 80.0, c = 90.0), // A=20, B=80, C=90
    )

    @Test fun defaultStateIsEmptyButMoralPasses() {
        val r = calc(DEF_COMPREHENSIVE)
        assertEquals(24.0, r.total, 1e-9)   // 默认德育基础 80 × 30% = 24，智育/发展为 0
        assertEquals("不合格", r.grade)      // 24 < 60
        assertEquals(80.0, r.moral, 1e-9)   // 默认基础分 40+20+20
        assertTrue(r.moralOK)                // 80 ≥ 达标线 80
        assertFalse(r.vetoed)
    }

    @Test fun sampleArithmeticMode() {
        val r = calc(sample())
        assertEquals(82.0, r.moral, 1e-9)
        assertTrue(r.moralOK)
        assertEquals(3, r.rows)
        assertEquals(85.0, r.arith, 1e-9)       // (90+80+85)/3
        assertEquals(85.625, r.weight, 1e-9)    // (360+240+85)/8
        assertEquals(85.0, r.aca, 1e-9)         // 默认算术
        assertEquals(80.0, r.minV, 1e-9)
        assertEquals(0, r.fail)
        assertEquals(20.0, r.A, 1e-9)           // 2 学分 × 10
        assertEquals(46.0, r.devRaw, 1e-9)      // 20×.6 + 80×.2 + 90×.2
        assertEquals(46.0, r.dev, 1e-9)
        assertEquals(72.4, r.total, 1e-9)       // 82×.3 + 85×.4 + 46×.3
        assertEquals("良好", r.grade)            // 72.4 ≥ 70
        assertEquals("", r.gradeNote)
    }

    @Test fun sampleWeightedMode() {
        val r = calc(sample().copy(acaMode = "weight"))
        assertEquals(85.625, r.aca, 1e-9)
        assertEquals(72.65, r.total, 1e-9) // 82×.3 + 85.625×.4 + 46×.3
        assertEquals("良好", r.grade)
    }

    @Test fun moralBelowLineMakesWholeThingUnqualified() {
        val r = calc(sample().copy(moral = MoralInput(b1 = 40.0, b2 = 20.0, b3 = 20.0, sub = 1.0))) // 79
        assertEquals(79.0, r.moral, 1e-9)
        assertFalse(r.moralOK)
        assertEquals("不达标", r.grade)
        assertTrue(r.gradeNote.contains("德育"))
    }

    @Test fun vetoOverridesEverything() {
        val perfect = ComprehensiveState(
            moral = MoralInput(b1 = 45.0, b2 = 25.0, b3 = 25.0), // 95
            courses = listOf(CourseRow("课", "95", "1")),
            dev = DevInput(a = 8.0, b = 95.0, c = 95.0),
            veto = true,
        )
        val r = calc(perfect)
        assertTrue(r.vetoed)
        assertEquals("不达标", r.grade)
        assertEquals("一票否决", r.gradeNote)
    }

    @Test fun punishCapsGrade() {
        val excellent = ComprehensiveState(
            moral = MoralInput(b1 = 45.0, b2 = 25.0, b3 = 25.0), // 95
            courses = listOf(CourseRow("课", "95", "1")),
            dev = DevInput(a = 8.0, b = 95.0, c = 95.0), // total = 92.3 → 优秀
        )
        assertEquals("优秀", calc(excellent).grade)

        assertEquals("合格", calc(excellent.copy(punish = "warn")).grade)
        assertEquals("警告·封顶合格", calc(excellent.copy(punish = "warn")).gradeNote)

        assertEquals("合格", calc(excellent.copy(punish = "serious")).grade)
        assertEquals("严重警告·封顶合格", calc(excellent.copy(punish = "serious")).gradeNote)

        assertEquals("不合格", calc(excellent.copy(punish = "demerit")).grade)
        assertEquals("记过及以上", calc(excellent.copy(punish = "demerit")).gradeNote)

        // 处分但本身已在合格档：不升档，只标注
        val passing = excellent.copy(
            courses = listOf(CourseRow("课", "70", "1")),
            dev = DevInput(a = 0.0, b = 60.0, c = 60.0), // 拉低总分
        )
        val r = calc(passing.copy(punish = "warn"))
        assertEquals("合格", r.grade)
        assertEquals("警告", r.gradeNote)
    }

    @Test fun developmentScoreCappedAt100() {
        val high = sample().copy(dev = DevInput(a = 20.0, b = 100.0, c = 100.0)) // A=200 → raw 160
        val capped = calc(high)
        assertEquals(160.0, capped.devRaw, 1e-9)
        assertEquals(100.0, capped.dev, 1e-9)

        val uncapped = calc(high.copy(devCapOn = false))
        assertEquals(160.0, uncapped.dev, 1e-9)
    }

    @Test fun gradeBoundaries() {
        // 固定德育满分（确保达标，不触发"不达标"），只调智育/发展，使总分精确落在等级线上
        fun st(aca: String, dev: DevInput) = ComprehensiveState(
            moral = MoralInput(b1 = 40.0, b2 = 30.0, b3 = 30.0), // 100，达标
            courses = listOf(CourseRow("课", aca, "1")),
            dev = dev,
        )
        assertEquals("优秀", calc(st("100", DevInput(a = 5.0, b = 50.0, c = 50.0))).grade) // 总分 85
        assertEquals("良好", calc(st("100", DevInput(a = 0.0, b = 0.0, c = 0.0))).grade)   // 总分 70
        assertEquals("合格", calc(st("75", DevInput(a = 0.0, b = 0.0, c = 0.0))).grade)     // 总分 60
        assertEquals("不合格", calc(st("72.5", DevInput(a = 0.0, b = 0.0, c = 0.0))).grade) // 总分 59
    }

    @Test fun failCountAndMinScore() {
        val r = calc(ComprehensiveState(courses = listOf(
            CourseRow("a", "50", "2"),
            CourseRow("b", "90", "3"),
            CourseRow("c", "", "1"), // 空成绩不计
        )))
        assertEquals(2, r.rows)
        assertEquals(1, r.fail)
        assertEquals(50.0, r.minV, 1e-9)
    }

    @Test fun moralClampedToZeroToHundred() {
        val over = calc(ComprehensiveState(moral = MoralInput(b1 = 60.0, b2 = 40.0, b3 = 40.0, add = 50.0)))
        assertEquals(100.0, over.moral, 1e-9)
        val under = calc(ComprehensiveState(moral = MoralInput(b1 = 10.0, sub = 50.0)))
        assertEquals(0.0, under.moral, 1e-9)
    }

    // —— 4+2 毕业学分核对 ——

    @Test fun e42AllEmptyFailsEverything() {
        val r = calcE42(E42Credits())
        assertFalse(r.allOK)
        assertEquals(0.0, r.total, 1e-9)
        assertEquals(0.0, r.last3Sum, 1e-9)
        // 4 个前类各差 1 + 后三类差 2 + 总差 6 = 6 条
        assertEquals(6, r.miss.size)
        assertTrue(r.miss.any { it.contains("思想成长") })
        assertTrue(r.miss.any { it.contains("后三类合计") })
        assertTrue(r.miss.any { it.contains("总学分") })
    }

    @Test fun e42ExactlySatisfiedPasses() {
        val r = calcE42(E42Credits(
            thought = "1", work = "1", volunteer = "1", culture = "1",
            innovation = "2", skill = "0", other = "0",
        ))
        assertTrue(r.allOK)
        assertTrue(r.miss.isEmpty())
        assertEquals(6.0, r.total, 1e-9)
        assertEquals(2.0, r.last3Sum, 1e-9)
        assertTrue(r.first4.all { it.ok })
    }

    @Test fun e42Last3AndTotalShort() {
        val r = calcE42(E42Credits(
            thought = "1", work = "1", volunteer = "1", culture = "1",
            innovation = "1", skill = "0", other = "0",
        ))
        assertFalse(r.allOK)
        assertFalse(r.lastOK)
        assertFalse(r.totalOK)
        assertEquals(2, r.miss.size) // 后三类差 1 + 总差 1
        assertTrue(r.miss.all { it.contains("还差 1") })
    }

    @Test fun e42SingleCategoryShort() {
        val r = calcE42(E42Credits(
            thought = "0.5", work = "1", volunteer = "1", culture = "1",
            innovation = "3", skill = "0", other = "0",
        ))
        assertFalse(r.allOK)
        assertEquals(1, r.miss.size)
        assertTrue(r.miss[0].contains("思想成长"))
        assertTrue(r.miss[0].contains("0.5"))
    }
}
