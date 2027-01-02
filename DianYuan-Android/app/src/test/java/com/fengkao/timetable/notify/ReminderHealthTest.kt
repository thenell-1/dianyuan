package com.fengkao.timetable.notify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderHealthTest {
    private val allOk = ReminderFacts(
        anyReminderEnabled = true,
        notificationAllowed = true,
        channelSilent = false,
        ringerNormal = true,
        exactAllowed = true,
        ignoringBattery = true,
    )

    private fun check(f: ReminderFacts, key: String) = ReminderHealth.checks(f).single { it.key == key }

    @Test fun unverifiableSoundIsNeverReportedAsNormal() {
        val sound = check(allOk, ReminderHealth.KEY_SOUND)
        assertEquals(ReminderCheckLevel.Unknown, sound.level)
        assertEquals("需确认", sound.statusText)
        assertTrue(sound.detail.contains("系统通知设置"))
        assertTrue(sound.detail.contains("测试提醒"))
    }

    @Test fun silentChannelOrRingerOffShowsClearWarning() {
        val channelSilent = check(allOk.copy(channelSilent = true), ReminderHealth.KEY_SOUND)
        assertEquals(ReminderCheckLevel.Warning, channelSilent.level)
        assertEquals("可能静音或未开振动", channelSilent.statusText)

        val ringerSilent = check(allOk.copy(ringerNormal = false), ReminderHealth.KEY_SOUND)
        assertEquals(ReminderCheckLevel.Warning, ringerSilent.level)
        assertEquals("可能静音或未开振动", ringerSilent.statusText)
    }

    @Test fun permissionDeniedMatchesSystemState() {
        val denied = check(allOk.copy(notificationAllowed = false), ReminderHealth.KEY_NOTIFICATION)
        assertEquals(ReminderCheckLevel.Error, denied.level)
        assertEquals("未授权", denied.statusText)
        val allowed = check(allOk, ReminderHealth.KEY_NOTIFICATION)
        assertEquals(ReminderCheckLevel.Ok, allowed.level)
        assertEquals("已允许", allowed.statusText)
    }

    @Test fun warningBannerShownWhenAnyReminderEnabledAndUnknownOrIssue() {
        // 即使其余都正常，响铃/振动处于「需确认」也必须给出上方警告
        val text = ReminderHealth.warningText(allOk)
        assertNotNull(text)
        assertTrue(text!!.contains("通知响铃与振动（需确认）"))
        assertEquals(1, ReminderHealth.warnings(allOk).size)
    }

    @Test fun exactAlarmAndBatteryStatesAreExplicit() {
        val f = allOk.copy(exactAllowed = false, ignoringBattery = false, ringerNormal = false)
        val checks = ReminderHealth.checks(f).associateBy { it.key }
        assertEquals(ReminderCheckLevel.Warning, checks.getValue(ReminderHealth.KEY_EXACT).level)
        assertEquals("未允许", checks.getValue(ReminderHealth.KEY_EXACT).statusText)
        assertEquals(ReminderCheckLevel.Warning, checks.getValue(ReminderHealth.KEY_BATTERY).level)
        assertEquals("未加入", checks.getValue(ReminderHealth.KEY_BATTERY).statusText)
        assertTrue(ReminderHealth.warningText(f)!!.contains("精确闹钟（未允许）"))
        assertTrue(ReminderHealth.warningText(f)!!.contains("电池优化（未加入）"))
    }

    @Test fun noWarningWhenAllSwitchesOff() {
        val off = allOk.copy(anyReminderEnabled = false, notificationAllowed = false, ringerNormal = false)
        assertNull(ReminderHealth.warningText(off))
        assertTrue(ReminderHealth.warnings(off).isEmpty())
    }
}
