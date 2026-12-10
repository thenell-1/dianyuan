package com.fengkao.timetable.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.ui.graphics.vector.ImageVector

internal enum class DongdianTab(val title: String, val icon: ImageVector) {
    Courses("课程", Icons.Outlined.CalendarMonth),
    Day("日程", Icons.Outlined.Event),
    Tools("工具箱", Icons.Outlined.Widgets),
    Profile("我的", Icons.Outlined.Person),
}
