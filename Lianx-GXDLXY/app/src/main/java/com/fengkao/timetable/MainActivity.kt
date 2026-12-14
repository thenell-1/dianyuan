package com.fengkao.timetable

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.fengkao.timetable.data.sync.ScheduleSyncScheduler
import com.fengkao.timetable.ui.LaunchSplashOverlay
import com.fengkao.timetable.ui.LaunchSplashState
import com.fengkao.timetable.ui.MainScaffold
import com.fengkao.timetable.ui.MainViewModel
import com.fengkao.timetable.ui.theme.SageBg
import com.fengkao.timetable.ui.theme.TimetableTheme
import com.fengkao.timetable.widget.WidgetClicks
import com.fengkao.timetable.widget.WidgetUpdater
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleWidgetIntent(intent)
        setContent {
            TimetableTheme {
                AppRoot(viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWidgetIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        // 打开 App 时更新桌面课表。
        WidgetUpdater.requestUpdateAll(this)
        com.fengkao.timetable.notify.ClassReminders.reschedule(this)
        com.fengkao.timetable.notify.NoteReminders.reschedule(this)
        com.fengkao.timetable.ui.tools.CampusToolAlarms.reschedule(this)
        // 确保自动同步的周期任务存在（关闭开关时会自动取消）
        lifecycleScope.launch { ScheduleSyncScheduler.ensureScheduled(this@MainActivity) }
        // 课前提醒兜底：每 15 分钟重排一次，避免单条闹钟链断掉后提醒永久失效
        com.fengkao.timetable.notify.ReminderRepairScheduler.ensureScheduled(this)
    }

    /** 桌面小组件与提醒通知 */
    private fun handleWidgetIntent(intent: Intent?) {
        when (intent?.action) {
            WidgetClicks.ACTION_OPEN_COURSE -> {
                val key = intent.getStringExtra(WidgetClicks.EXTRA_COURSE_KEY)
                if (!key.isNullOrBlank()) viewModel.openCourseFromWidget(key, WidgetClicks.term(intent))
            }
            WidgetClicks.ACTION_OPEN_WEEK -> viewModel.openCourseFromWidget(null, WidgetClicks.term(intent))
            WidgetClicks.ACTION_OPEN_DAY -> viewModel.openCourseFromWidget(null, WidgetClicks.term(intent), day = true)
            com.fengkao.timetable.notify.NoteReminders.ACTION_OPEN_NOTES ->
                intent.getStringExtra(com.fengkao.timetable.notify.NoteReminders.EXTRA_COURSE)
                    ?.takeIf { it.isNotBlank() }
                    ?.let { viewModel.openNotesForCourse(it) }
            com.fengkao.timetable.notify.NoteReminders.ACTION_OPEN_TODOS ->
                viewModel.requestOpenTodoManager()
        }
    }
}

@Composable
private fun AppRoot(viewModel: MainViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showSplash by remember { mutableStateOf(!LaunchSplashState.hasPlayed) }

    Box(Modifier.fillMaxSize()) {
        when {
            !state.bootstrapped -> Box(
                Modifier.fillMaxSize().background(if (showSplash) Color(0xFF082047) else SageBg),
                contentAlignment = Alignment.Center,
            ) {
                if (!showSplash) {
                    CircularProgressIndicator(color = com.fengkao.timetable.ui.theme.BrandGreen)
                }
            }

            else -> MainScaffold(viewModel, startupReady = !showSplash)
        }

        if (showSplash) {
            LaunchSplashOverlay(
                readyToExit = state.bootstrapped,
                onFinished = {
                    LaunchSplashState.hasPlayed = true
                    showSplash = false
                },
            )
        }
    }
}
