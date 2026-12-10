package com.fengkao.timetable.ui.onboarding

import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.fengkao.timetable.data.local.OnboardingStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingTest {
    @Test fun freshLaunchStartsWithImportAndExistingScheduleStartsWithAgenda() {
        assertEquals(OnboardingStep.Import, OnboardingStep.current(null, hasSchedule = false, demo = false))
        assertEquals(OnboardingStep.Agenda, OnboardingStep.current(null, hasSchedule = true, demo = false))
        assertEquals(OnboardingStep.Import, OnboardingStep.current(null, hasSchedule = true, demo = true))
    }

    @Test fun persistedSkipAndReplayTakePriorityOverScheduleAvailability() {
        assertEquals(OnboardingStep.Done, OnboardingStep.current(OnboardingStep.Done, hasSchedule = false, demo = false))
        assertEquals(OnboardingStep.Import, OnboardingStep.current(OnboardingStep.Import, hasSchedule = true, demo = false))
        assertEquals(OnboardingStep.Agenda, OnboardingStep.current(OnboardingStep.Agenda, hasSchedule = true, demo = true))
    }

    @Test fun headerCalloutStaysInsideScreenAndLeavesButtonClickable() {
        val button = IntRect(550, 50, 695, 155)
        val popup = IntSize(300, 150)
        val location = GuidePopupPosition(16, false).calculatePosition(
            button, IntSize(720, 1250), LayoutDirection.Ltr, popup,
        )
        assertEquals(button.bottom + 16, location.y)
        assertTrue(location.x + popup.width <= 720 - 16)
    }

    @Test fun bottomBarCalloutStaysAboveTheRealTab() {
        val tab = IntRect(168, 1100, 320, 1220)
        val popup = IntSize(300, 150)
        val location = GuidePopupPosition(16, true).calculatePosition(
            tab, IntSize(720, 1250), LayoutDirection.Ltr, popup,
        )
        assertEquals(tab.top - popup.height - 16, location.y)
    }
}
