package com.fengkao.timetable.data.local

import com.fengkao.timetable.data.TermSpec
import com.fengkao.timetable.data.model.CachedSchedule
import com.fengkao.timetable.data.model.CourseBlock
import com.fengkao.timetable.data.model.StudentInfo
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.util.Base64
import java.util.zip.GZIPOutputStream
import org.junit.Assert.*
import org.junit.Test

class ScheduleShareCodecTest {
    private val monday = LocalDate.of(2026, 8, 31)
    private val term = TermSpec(2026, 1)
    private val classSlot = CourseBlock("电力系统分析", "一教 302", "王老师", "东校区", 1, 1, 2, listOf(1, 3, 5), "单周", "本校班级")

    @Test fun roundTripUsesStandardJson() {
        val data = ScheduleShareCodec.from(monday, listOf(classSlot, classSlot))
        val text = ScheduleShareCodec.encode(data)
        assertTrue(text.startsWith("{"))
        // 导出为紧凑 JSON（不缩进换行），体积更小，粘贴到聊天软件不易被截断
        assertFalse(text.contains("\n"))
        assertTrue(text.contains("\"format\":\"gxdlxy-timetable-share\""))
        assertTrue(text.contains("\"monday\":\"2026-08-31\""))
        val restored = ScheduleShareCodec.read(text.byteInputStream())
        assertEquals(data, restored)
        assertEquals(monday, restored.mondayDate)
        assertEquals(term, restored.suggestedTerm())
        assertEquals(listOf(1, 3, 5), restored.courses().single().weeks)
        assertEquals("", restored.courses().single().className)
        assertEquals(text, ScheduleShareCodec.encode(restored))
    }

    @Test fun compactTokenRoundTrip() {
        val data = ScheduleShareCodec.from(monday, listOf(classSlot))
        val token = ScheduleShareCodec.encodeToken(data)
        assertTrue(token.startsWith("电院口令 DDKB1:"))
        assertEquals(data, ScheduleShareCodec.decode(token))
    }

    @Test fun importsLegacyTokens() {
        val legacyJson = """{"m":"2026-08-31","c":[{"n":"电力系统分析","d":1,"s":1,"e":2,"w":[1,3,5],"r":"一教 302","t":"王老师","a":"东校区"}]}"""
        val zipped = ByteArrayOutputStream().also { out ->
            GZIPOutputStream(out).use { it.write(legacyJson.toByteArray()) }
        }.toByteArray()
        val encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(zipped)
        val expected = ScheduleShareCodec.from(monday, listOf(classSlot))
        listOf("电院口令 DDKB1:", "东电课表口令 DDKB1:", "Lianx校园口令 DDKB1:", "DDKB1:").forEach { prefix ->
            assertEquals(expected, ScheduleShareCodec.decode(prefix + encoded))
        }
    }

    @Test fun preservesLocalIdentityAndMetadataOnConfirmedReplacement() {
        val previous = CachedSchedule(2026, 1, 123, StudentInfo(name = "本机姓名", studentId = "学生编号"),
            courses = listOf(classSlot), practiceNotes = "本机实践记录")
        val share = ScheduleShareCodec.from(monday, previous.courses + classSlot.copy(name = "电机学"))
        val merged = share.toLocalSchedule(term, previous)
        assertEquals(previous.student, merged.student)
        assertEquals(previous.practiceNotes, merged.practiceNotes)
        assertEquals(classSlot.stableKey, merged.courses.first().stableKey)
        assertEquals(2, merged.courses.size)
        assertEquals(merged, share.toLocalSchedule(term, merged))
        assertEquals(monday.toEpochDay(), merged.firstWeekMonday)
    }

    @Test fun rejectsCorruptLargeAndInvalidInputs() {
        assertTrue(runCatching { ScheduleShareCodec.decode("DDKB2:aa") }.isFailure)
        assertTrue(runCatching { ScheduleShareCodec.decode("DDKB1:broken") }.isFailure)
        assertTrue(runCatching { ScheduleShareCodec.decode("DDKB1:" + "a".repeat(400_000)) }.isFailure)
        val zipped = ByteArrayOutputStream()
        GZIPOutputStream(zipped).use { it.write(ByteArray(257_000)) }
        val token = "DDKB1:" + Base64.getUrlEncoder().encodeToString(zipped.toByteArray())
        assertTrue(runCatching { ScheduleShareCodec.decode(token) }.isFailure)
        assertTrue(runCatching { ScheduleShareCodec.decode("{\"format\":\"other\"}") }.isFailure)
        assertTrue(runCatching { ScheduleShareCodec.from(monday.plusDays(1), listOf(classSlot)) }.isFailure)
        assertTrue(runCatching { ScheduleShareCodec.from(monday, listOf(classSlot.copy(dayOfWeek = 8))) }.isFailure)
    }
}
