package com.fengkao.timetable.ui.profile

import org.junit.Assert.*
import org.junit.Test

class ProfileNavigationTest {
    @Test fun nestedBackReturnsToActualCaller() {
        val root = listOf(ProfilePage.HOME.name)
        val schedule = pushProfilePage(root, ProfilePage.SCHEDULE)
        assertEquals(schedule, popProfilePage(pushProfilePage(schedule, ProfilePage.TERM)))
        val about = pushProfilePage(root, ProfilePage.ABOUT)
        assertEquals(about, popProfilePage(pushProfilePage(about, ProfilePage.LICENSES)))
    }
    @Test fun repeatedTapDoesNotAddDuplicatePage() {
        val stack = listOf(ProfilePage.HOME.name, ProfilePage.REMINDERS.name)
        assertEquals(stack, pushProfilePage(stack, ProfilePage.REMINDERS))
    }
    @Test fun backAtRootKeepsRoot() { assertEquals(listOf("HOME"), popProfilePage(listOf("HOME"))) }
    @Test fun savedRouteNamesRestoreAllDestinations() {
        ProfilePage.entries.forEach { page -> assertEquals(page, ProfilePage.valueOf(page.name)) }
    }
}
