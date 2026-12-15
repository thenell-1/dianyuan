package com.fengkao.timetable.ui.profile

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.fengkao.timetable.ui.theme.BrandGreen
import com.fengkao.timetable.ui.theme.CardWhite
import com.fengkao.timetable.ui.theme.InkDark
import com.fengkao.timetable.ui.theme.InkGray
import com.fengkao.timetable.ui.theme.SageBg
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fengkao.timetable.BuildConfig
import com.fengkao.timetable.data.TermCalculator
import com.fengkao.timetable.ui.MainViewModel
import com.fengkao.timetable.ui.discover.DiscoverScreen
import com.fengkao.timetable.ui.navigation.PageStack
import com.fengkao.timetable.ui.theme.ThemeMode

@Composable
internal fun ProfileScreen(viewModel: MainViewModel, onImport: () -> Unit,
    onNestedChange: (Boolean) -> Unit = {},
    onTool: (com.fengkao.timetable.ui.tools.CampusToolRoute) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val update by viewModel.updateState.collectAsStateWithLifecycle()
    val pageStates = rememberSaveableStateHolder()
    var stack by rememberSaveable { mutableStateOf(listOf(ProfilePage.HOME.name)) }
    // 净化历史栈：旧版本持久化的 MANAGEMENT 等已删除页面键会让标题兜底成「我的」
    val activeStack = remember(stack) { sanitizeProfileStack(stack) }
    LaunchedEffect(activeStack) { if (activeStack != stack) stack = activeStack }
    // 二级页面为全屏内容，通知外层隐藏底部 tab；回到「我的」首页时恢复
    LaunchedEffect(stack.size) { onNestedChange(stack.size > 1) }
    DisposableEffect(Unit) { onDispose { onNestedChange(false) } }
    var roomShare by rememberSaveable { mutableStateOf(false) }
    if (roomShare) com.fengkao.timetable.ui.import.ScheduleShareDialog(viewModel) { roomShare = false }
    var syncConfirm by rememberSaveable { mutableStateOf(false) }
    if (syncConfirm) {
        AlertDialog(
            onDismissRequest = { syncConfirm = false },
            title = { Text("同步课表？", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold) },
            text = { Text("将联网访问教务系统，并复用你此前登录留下的会话，不会自动登录或保存账号密码。登录失效时会通知你，不会静默重登。") },
            confirmButton = {
                TextButton(onClick = {
                    syncConfirm = false
                    viewModel.syncScheduleNow()
                }) { Text("开始同步") }
            },
            dismissButton = { TextButton(onClick = { syncConfirm = false }) { Text("取消") } },
        )
    }
    var editor by rememberSaveable { mutableStateOf<String?>(null) }
    var feedback by rememberSaveable { mutableStateOf(false) }
    if (feedback) FeedbackDialog { feedback = false }
    fun go(page: ProfilePage) { stack = pushProfilePage(stack, page) }
    fun back() { stack = popProfilePage(stack) }
    val settings = state.settings
    val term = state.term ?: TermCalculator.autoTerm()
    val start = viewModel.termStartOf(settings, term)
    val today = TermCalculator.today()
    val currentWeek = TermCalculator.weekOf(start, today)
    val weekText = when {
        today.isBefore(start) -> "尚未开学"
        currentWeek > state.termWeeks -> "学期已结束"
        else -> "当前第 $currentWeek 周"
    }
    SettingsTheme {
        PageStack(activeStack, ::back) { key ->
            val page = ProfilePage.entries.firstOrNull { it.name == key } ?: ProfilePage.HOME
            if (page == ProfilePage.INSIGHTS) {
                DiscoverScreen(viewModel, onBack = ::back)
            } else {
                pageStates.SaveableStateProvider(page.name) {
                    SettingsPage(
                        title = page.title,
                        onBack = if (page == ProfilePage.HOME) null else ::back,
                        trailing = if (page == ProfilePage.TOOL_ORDER) {
                            {
                                androidx.compose.material3.TextButton(
                                    onClick = { viewModel.setToolOrder(emptyList()) },
                                ) { Text("恢复默认", fontSize = 12.sp) }
                            }
                        } else null,
                    ) {
                        when (page) {
                            ProfilePage.HOME -> {
                                SettingsSection("个性化") {
                                    SettingsItem(
                                        "外观与皮肤",
                                        Icons.Outlined.DarkMode,
                                        "12 套柔釉皮肤 · 浅色/深色",
                                        value = com.fengkao.timetable.ui.theme.skinOf(settings.skinId).name,
                                        divider = true,
                                    ) { editor = "theme" }
                                    SettingsSwitchItem(
                                        "开屏动画",
                                        Icons.Outlined.PlayCircle,
                                        "启动时播放浅色过渡，关闭可更快进入",
                                        settings.splashEnabled,
                                        viewModel::setSplashEnabled,
                                        divider = true,
                                    )
                                    SettingsItem("桌面小组件", Icons.Outlined.Widgets, "预览并添加到桌面") { go(ProfilePage.WIDGETS) }
                                }
                                SettingsSection("教务与课表") {
                                    SettingsItem("课表管理", Icons.Outlined.School, "多学期课表 · 同步 · 备考提醒", divider = true) { go(ProfilePage.IMPORT) }
                                    SettingsItem("课表设置", Icons.Outlined.CalendarMonth, "学期、上课时间、课表显示与备份") { go(ProfilePage.SCHEDULE) }
                                }
                                SettingsSection("工具与规则") {
                                    SettingsItem("工具箱排序", Icons.Outlined.Reorder, "调整校园工具在工具箱中的先后", divider = true) { go(ProfilePage.TOOL_ORDER) }
                                    SettingsItem("综测规则参数", Icons.Outlined.Tune, "权重·等级线·达标线 可调") { editor = "comprehensive" }
                                }
                                SettingsSection("通知与权限") {
                                    SettingsItem("提醒与权限", Icons.Outlined.Notifications, "通知、精确闹钟、电池优化") { go(ProfilePage.PERMISSIONS) }
                                }
                                SettingsSection("关于与支持") {
                                    SettingsItem(
                                        "意见反馈",
                                        Icons.Outlined.Feedback,
                                        "GitHub · 邮箱 · QQ 群",
                                        divider = true,
                                    ) { feedback = true }
                                    SettingsItem(
                                        "检查更新",
                                        Icons.Outlined.Refresh,
                                        subtitle = if (update.info != null) {
                                            "发现新版本 v${update.info?.versionName}"
                                        } else {
                                            "当前版本 v${BuildConfig.VERSION_NAME}"
                                        },
                                        value = when {
                                            update.checking -> "检查中…"
                                            update.info != null -> "去更新"
                                            else -> update.message
                                        },
                                        valueColor = if (update.info != null) BrandGreen else InkGray,
                                        divider = true,
                                    ) {
                                        if (update.info != null) viewModel.presentUpdateDialog()
                                        else viewModel.checkForUpdate(manual = true)
                                    }
                                    SettingsItem("关于与开源致谢", Icons.Outlined.Info) { go(ProfilePage.ABOUT) }
                                }
                            }
                            ProfilePage.IMPORT -> {
                                SettingsSection("自动同步") {
                                    SettingsSwitchItem(
                                        "自动更新课表",
                                        Icons.Outlined.Autorenew,
                                        "到点后台静默更新，复用教务登录状态，不保存账号密码",
                                        settings.autoSyncEnabled,
                                        viewModel::setAutoSyncEnabled,
                                        divider = true,
                                    )
                                    SettingsItem(
                                        "更新间隔",
                                        Icons.Outlined.Schedule,
                                        value = "1 次 / ${settings.syncIntervalDays} 天",
                                    ) { editor = "syncInterval" }
                                    SettingsItem(
                                        "立即更新",
                                        Icons.Outlined.Refresh,
                                        if (state.syncingSchedule) "正在同步…" else "手动触发一次，可立即看到最新课表",
                                        enabled = !state.syncingSchedule,
                                    ) { syncConfirm = true }
                                    SettingsValue("上次同步", lastSyncText(settings.scheduleSyncedAt))
                                }
                                state.syncMessage?.let { SettingsHint(it) }
                                SettingsHint("仅在联网且教务登录有效时更新；登录过期会发通知，重新登录一次即可恢复。")
                                SettingsSection {
                                    SettingsItem("打开教务系统", Icons.Outlined.School, divider = true, onClick = onImport)
                                }
                                SettingsSection("考试与备考") {
                                    Row(
                                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text("一键生成备考提醒", color = InkDark, fontSize = 14.sp)
                                            Text(
                                                "设定考试周，预览确认后写入，可加复习提醒",
                                                color = InkGray,
                                                fontSize = 11.sp,
                                            )
                                        }
                                        TextButton(onClick = { go(ProfilePage.EXAM_BATCH) }) { Text("去生成") }
                                    }
                                }
                                val cached = state.schedule
                                if (cached?.firstWeekMonday != null) {
                                    SettingsSection("当前学期") {
                                        SettingsValue("已导入课表", term.label)
                                        SettingsValue("第一周周一", start.toString())
                                    }
                                }
                                TermManagementSection(state, viewModel, term)
                                cached?.practiceNotes?.takeIf { it.isNotBlank() }?.let {
                                    SettingsSection("实践备注") { SettingsHint(it) }
                                }
                            }
                            ProfilePage.WIDGETS -> WidgetStyleCenter(viewModel)
                            ProfilePage.TOOLS -> com.fengkao.timetable.ui.tools.CampusToolsScreen(onTool, settings.toolOrder)
                            ProfilePage.SCHEDULE -> {
                                SettingsSection("学期与时间") {
                                    SettingsItem("学期设置", Icons.Outlined.CalendarMonth, weekText, divider = true) { go(ProfilePage.TERM) }
                                    SettingsItem("上课时间", Icons.Outlined.Schedule) { go(ProfilePage.PERIODS) }
                                }
                                SettingsSection("课表显示") {
                                    SettingsItem("上课提醒", Icons.Outlined.Notifications, divider = true) { go(ProfilePage.REMINDERS) }
                                    SettingsSwitchItem("显示周末", Icons.Outlined.DateRange, "在课表中显示周六和周日",
                                        settings.showWeekend, viewModel::setShowWeekend, divider = true)
                                    SettingsSwitchItem("新版日程界面", Icons.Outlined.Dashboard, "概览卡片式日程布局；关闭后恢复经典列表布局",
                                        settings.dayNewLayout, viewModel::setDayNewLayout)
                                }
                                SettingsSection("课程与分享") {
                                    SettingsItem("管理已添加课程", Icons.AutoMirrored.Outlined.List, divider = true) { go(ProfilePage.COURSES) }
                                    SettingsItem("分享课表给室友", Icons.Outlined.CalendarMonth) { roomShare = true }
                                }
                                BackupActions(viewModel)
                            }
                            ProfilePage.TERM -> SettingsSection {
                                SettingsValue("当前学期", term.label)
                                SettingsItem("第一周周一", Icons.Outlined.Event, value = start.toString(), divider = true) { editor = "date" }
                                SettingsItem("学期周数", Icons.Outlined.DateRange, value = "${settings.termWeeks} 周") { editor = "weeks" }
                            }
                            ProfilePage.PERIODS -> SettingsSection {
                                settings.periodTimes().forEach {
                                    SettingsValue("第 ${it.period} 节", "${it.startText()} – ${it.endText()}")
                                }
                                SettingsItem("编辑上课时间", Icons.Outlined.Edit) { editor = "periods" }
                            }
                            ProfilePage.REMINDERS -> ClassReminderSettings(settings, viewModel)
                            ProfilePage.EXAM_BATCH -> ExamBatchPage(viewModel)
                            ProfilePage.TOOL_ORDER -> ToolOrderPage(settings, viewModel)
                            ProfilePage.COURSES -> CourseManagement(state, viewModel)
                            ProfilePage.AI -> AiSettingsPage(viewModel, settings)
                            ProfilePage.PERMISSIONS -> {
                                val permissionContext = androidx.compose.ui.platform.LocalContext.current
                                SettingsSection("提醒权限") {
                                    SettingsHint("点击对应项会直接弹出系统权限询问或打开系统设置页。")
                                    com.fengkao.timetable.ui.NotificationPermissionItem()
                                    SettingsItem("精确闹钟", Icons.Outlined.Alarm, "保证提醒准时，不被系统延后", divider = true) {
                                        com.fengkao.timetable.ui.requestExactAlarmSettings(permissionContext)
                                    }
                                    SettingsItem("忽略电池优化", Icons.Outlined.BatteryStd, "可选，减少后台提醒被清理") {
                                        com.fengkao.timetable.ui.openBatteryOptimizationSettings(permissionContext)
                                    }
                                }
                                SettingsHint("全部权限都可稍后设置，不影响查看课表与离线功能。")
                            }
                            ProfilePage.ABOUT -> AboutPage { go(ProfilePage.LICENSES) }
                            ProfilePage.LICENSES -> LicensesPage()
                            ProfilePage.INSIGHTS -> Unit
                        }
                    }
                }
            }
        }
        ProfileEditors(editor, settings, start, viewModel) { editor = null }
    }
}

/** 「上次同步」时间文案；0 表示从未同步 */
private fun lastSyncText(at: Long): String =
    if (at <= 0) "尚未同步"
    else java.time.Instant.ofEpochMilli(at)
        .atZone(com.fengkao.timetable.data.CampusZone)
        .format(java.time.format.DateTimeFormatter.ofPattern("M月d日 HH:mm"))

private const val FEEDBACK_GITHUB = "https://github.com/thenell-1/dianyuan/issues"
private const val FEEDBACK_EMAIL = "1852752590@qq.com"
private const val FEEDBACK_QQ_GROUP = "1124744611"

/** 意见反馈弹窗：GitHub Issues / 邮箱 / QQ 群三种联系方式（不含赞助）。 */
@Composable
private fun FeedbackDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    fun toast(msg: String) = Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    fun copy(label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, text))
        toast("已复制$label：$text")
    }
    fun open(url: String) {
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.onFailure { toast("无法打开链接，请手动访问：$url") }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(24.dp), color = CardWhite) {
            Column(
                Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("意见反馈", color = InkDark, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("问题反馈", color = InkGray, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Text(
                    "如果您在使用过程中遇到任何问题或有改进建议，欢迎通过以下方式联系我。",
                    color = InkGray,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    modifier = Modifier.padding(bottom = 2.dp),
                )
                FeedbackOption(
                    Icons.Outlined.BugReport,
                    "在 GitHub 上提交问题",
                    "github.com/thenell-1/dianyuan/issues",
                ) { open(FEEDBACK_GITHUB) }
                FeedbackOption(
                    Icons.Outlined.Email,
                    "邮件反馈",
                    FEEDBACK_EMAIL,
                ) {
                    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$FEEDBACK_EMAIL"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(intent) }
                        .onFailure { copy("邮箱", FEEDBACK_EMAIL) }
                }
                FeedbackOption(
                    Icons.Outlined.Groups,
                    "QQ 群交流",
                    "群号 $FEEDBACK_QQ_GROUP（点击复制）",
                ) { copy("QQ 群号", FEEDBACK_QQ_GROUP) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("关闭") }
                }
            }
        }
    }
}

@Composable
private fun FeedbackOption(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SageBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, null, tint = BrandGreen, modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = InkDark, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = InkGray, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
        }
        Icon(
            Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            null,
            tint = InkGray,
            modifier = Modifier.size(20.dp),
        )
    }
}
