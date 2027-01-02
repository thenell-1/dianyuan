package com.fengkao.timetable.ui.schedule

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class WeekRangeLabelTest {
    @Test fun crossYearWeekShowsBothMonths() {
        val h = weekRangeHeader(LocalDate.of(2026, 12, 28))
        assertTrue(h.crossMonth)
        assertEquals("12/28", h.startLabel)
        assertEquals("1/3", h.endLabel)
        assertEquals("12/28–1/3", h.text)
    }

    @Test fun crossMonthWithinYearShowsBothMonths() {
        val h = weekRangeHeader(LocalDate.of(2026, 11, 30))
        assertTrue(h.crossMonth)
        assertEquals("11/30–12/6", h.text)
    }

    @Test fun sameMonthWeekShowsSingleMonthRange() {
        val h = weekRangeHeader(LocalDate.of(2026, 9, 7))
        assertFalse(h.crossMonth)
        assertEquals("9/7–9/13", h.text)
        val h2 = weekRangeHeader(LocalDate.of(2026, 12, 7))
        assertFalse(h2.crossMonth)
        assertEquals("12/7–12/13", h2.text)
    }

    @Test fun leapYearFebruaryCrossesIntoMarch() {
        val h = weekRangeHeader(LocalDate.of(2028, 2, 28))
        assertTrue(h.crossMonth)
        assertEquals("2/28–3/5", h.text)
    }
}
