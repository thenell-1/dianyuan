package com.fengkao.timetable.demo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.fengkao.timetable.TimetableApp
import com.fengkao.timetable.data.TermCalculator
import com.fengkao.timetable.data.model.CachedSchedule
import com.fengkao.timetable.data.model.StudentInfo
import com.fengkao.timetable.ui.MainScaffold
import com.fengkao.timetable.ui.MainViewModel
import com.fengkao.timetable.ui.navigation.DongdianTab
import com.fengkao.timetable.ui.theme.TimetableTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek

/** 演示变体在自己的离线数据区运行正式 Compose 页面。 */
class DemoActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        lifecycleScope.launch {
            val container = (application as TimetableApp).container
            withContext(Dispatchers.IO) {
                val previous = container.cache.load()
                val staleDemo = previous?.student?.studentId == "DEMO-STUDENT" &&
                    (previous.firstWeekMonday == null || previous.courses.any { it.endPeriod > 10 })
                if (previous == null || staleDemo) {
                    val today = TermCalculator.today()
                    val term = TermCalculator.autoTerm(today)
                    val start = today.minusWeeks(12).with(DayOfWeek.MONDAY)
                    val now = System.currentTimeMillis()
                    container.cache.save(
                        CachedSchedule(
                            xnm = term.xnm,
                            term = term.term,
                            fetchedAt = now,
                            student = StudentInfo("演示同学", "DEMO-STUDENT"),
                            courses = DemoFixtures.courses,
                            firstWeekMonday = start.toEpochDay(),
                            importedWeekCount = 18,
                            practiceNotes = "示例：第17–18周进行电力系统课程设计，地点另行通知。",
                        ),
                    )
                    if (previous == null) {
                        DemoFixtures.notes(today, now).forEach { container.notes.upsert(it) }
                        DemoFixtures.todos(start, today, now).forEach { container.todos.upsert(it) }
                    }
                }
            }
            val model = ViewModelProvider(this@DemoActivity)[MainViewModel::class.java]
            model.state.first { it.bootstrapped }
            val tab = when (intent.getStringExtra("screen")) {
                "day" -> DongdianTab.Day
                "tools", "grades" -> DongdianTab.Tools
                "profile" -> DongdianTab.Profile
                else -> DongdianTab.Courses
            }
            model.setTab(tab.ordinal)
            setContent { TimetableTheme { MainScaffold(model) } }
        }
    }
}
