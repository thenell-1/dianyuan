package com.fengkao.timetable.data.todo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.time.LocalDate

class IcsImportPlannerTest {
    private val today = LocalDate.of(2026, 10, 1)

    private val baseMillis = today.atTime(9, 0).atZone(com.fengkao.timetable.data.CampusZone).toInstant().toEpochMilli()
    private val daily = IcsCalendar.IcsRrule("DAILY", 1, 100, null, emptyList())

    private fun singleEvent(i: Int, rrule: IcsCalendar.IcsRrule? = null): IcsCalendar.IcsEvent =
        IcsCalendar.IcsEvent(
            title = "事件$i",
            location = "",
            description = "",
            startMillis = baseMillis,
            endMillis = baseMillis + 3_600_000L,
            allDay = false,
            rrule = rrule,
        )

    @Test fun stopsExpandingAtGlobalCapAndReportsTruncation() {
        val events = (1..250).map { singleEvent(it) }
        val plan = IcsImportPlanner.plan(events, events.indices.toSet(), today)
        assertEquals(IcsImportPlanner.MAX_TOTAL, plan.occurrences.size)
        assertTrue(plan.truncated)
        // 前 200 条对应前 200 个事件，没有越界
        assertEquals("事件1", plan.occurrences.first().event.title)
        assertEquals("事件200", plan.occurrences.last().event.title)
    }

    @Test fun recurringEventsStillCappedPerEventAndAcrossTotal() {
        // 3 个每日重复事件：每个最多 60 条 → 180 条，未触达总量上限
        val three = (1..3).map { singleEvent(it, daily) }
        val p3 = IcsImportPlanner.plan(three, three.indices.toSet(), today)
        assertEquals(180, p3.occurrences.size)
        assertFalse(p3.truncated)
        // 4 个每日重复事件：第 4 个只能放到 20 条即被总量截断
        val four = (1..4).map { singleEvent(it, daily) }
        val p4 = IcsImportPlanner.plan(four, four.indices.toSet(), today)
        assertEquals(200, p4.occurrences.size)
        assertTrue(p4.truncated)
        assertEquals(20, p4.occurrences.count { it.eventIndex == 3 })
    }

    @Test fun emptySelectionProducesEmptyPlan() {
        val events = listOf(singleEvent(1), singleEvent(2))
        val plan = IcsImportPlanner.plan(events, emptySet(), today)
        assertTrue(plan.occurrences.isEmpty())
        assertFalse(plan.truncated)
    }

    @Test fun boundedReadRejectsOversizedIcsAndAcceptsNormalText() {
        val ok = "BEGIN:VCALENDAR\nEND:VCALENDAR".toByteArray(Charsets.UTF_8)
        assertEquals("BEGIN:VCALENDAR\nEND:VCALENDAR", IcsCalendar.readBoundedText(ByteArrayInputStream(ok), 1024))

        val big = ByteArray(IcsCalendar.MAX_FILE_BYTES + 1) { 'A'.code.toByte() }
        val ex = assertThrows(IllegalArgumentException::class.java) {
            IcsCalendar.readBoundedText(ByteArrayInputStream(big))
        }
        assertEquals(IcsCalendar.TOO_LARGE_MESSAGE, ex.message)
    }

    @Test fun boundedReadStripsUtf8Bom() {
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "X".toByteArray()
        assertEquals("X", IcsCalendar.readBoundedText(ByteArrayInputStream(bom), 16))
    }
}
