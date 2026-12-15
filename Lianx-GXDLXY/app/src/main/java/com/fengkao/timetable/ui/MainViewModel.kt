package com.fengkao.timetable.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fengkao.timetable.TimetableApp
import com.fengkao.timetable.BuildConfig
import com.fengkao.timetable.data.ClassReminderKind
import com.fengkao.timetable.data.local.ScheduleBackup
import com.fengkao.timetable.data.local.ScheduleShareCodec
import com.fengkao.timetable.data.local.SharedSchedule
import com.fengkao.timetable.data.local.toLocalSchedule
import com.fengkao.timetable.data.comprehensive.ComprehensiveParams
import com.fengkao.timetable.data.model.ExamNote
import com.fengkao.timetable.data.todo.CampusTodo
import com.fengkao.timetable.notify.ClassReminders
import android.net.Uri
import com.fengkao.timetable.data.TermCalculator
import com.fengkao.timetable.data.TermSpec
import com.fengkao.timetable.data.local.AppSettings
import com.fengkao.timetable.data.local.OnboardingTip
import com.fengkao.timetable.data.sync.ScheduleSyncEngine
import com.fengkao.timetable.data.sync.ScheduleSyncScheduler
import com.fengkao.timetable.data.sync.SyncOutcome
import com.fengkao.timetable.data.sync.isScheduleSyncPeak
import com.fengkao.timetable.data.model.CachedSchedule
import com.fengkao.timetable.data.model.PeriodTime
import com.fengkao.timetable.data.model.CourseChange
import com.fengkao.timetable.ui.navigation.DongdianTab
import com.fengkao.timetable.widget.WidgetUpdater
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import com.fengkao.timetable.data.CampusZone

/** 前台自动同步重试最小间隔：6 小时 */
private const val FOREGROUND_RETRY_GAP_MS = 6L * 60L * 60L * 1000L

data class MainUiState(
    val bootstrapped: Boolean = false,
    val selectedTab: Int = 0,
    val settings: AppSettings = AppSettings(),
    /** 当前展示的学期 */
    val term: TermSpec? = null,
    /** 当前展示的周次 */
    val week: Int = 1,
    /** 当前学期的课表缓存 */
    val schedule: CachedSchedule? = null,
    val availableTerms: Set<TermSpec> = emptySet(),
    val courseChanges: List<CourseChange> = emptyList(),
    val courseChangesLoaded: Boolean = false,
    /** 课程笔记（作业 / 笔记 / 考点），全量常驻：一门课几十条，没必要按需查盘 */
    val courseNotes: List<com.fengkao.timetable.data.model.CourseNote> = emptyList(),
    val courseNotesLoaded: Boolean = false,
    /** 课表待办、活动截止与可调备考提醒 */
    val campusTodos: List<CampusTodo> = emptyList(),
    val campusTodosLoaded: Boolean = false,
    /** 来自桌面 Widget 深链的课程 stableKey，打开详情后即消费置空 */
    val widgetCourseKey: String? = null,

    /** 点击笔记提醒 → 打开对应课程详情（值为课程名） */
    val noteCourseRequested: String? = null,
    /** 点击待办/备考通知 → 首页自动下拉展开待办抽屉 */
    val openTodoManagerRequested: Boolean = false,

    /** 正在手动触发课表同步 */
    val syncingSchedule: Boolean = false,
    /** 手动同步的结果提示（成功后自动清除） */
    val syncMessage: String? = null,
) {
    val termWeeks: Int get() = settings.effectiveTermWeeks(schedule)
}

/** 应用更新界面状态。info 非空即检测到更高版本。 */
data class UpdateUiState(
    val info: com.fengkao.timetable.data.update.AppUpdateInfo? = null,
    val checking: Boolean = false,
    val downloading: Boolean = false,
    val progress: Float = 0f,
    val dismissedThisSession: Boolean = false,
    val message: String? = null,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val container get() = (getApplication() as TimetableApp).container

    private val _state = MutableStateFlow(MainUiState())
    val state: StateFlow<MainUiState> = _state.asStateFlow()

    private val today: LocalDate = TermCalculator.today()
    internal val weather get() = container.weather.current
    internal val grades get() = container.grades.flow
    internal suspend fun refreshWeather() = container.weather.refresh()

    // ---------------------------------------------------------------- 应用更新
    private val _updateState = MutableStateFlow(UpdateUiState())
    val updateState: StateFlow<UpdateUiState> = _updateState.asStateFlow()
    private var updateChecked = false

    /**
     * 检查更新。启动时调用一次（[manual] = false），「我的」页手动点按传 true 以显示结果提示。
     * 仅当远端 versionCode 大于当前包时才填充 [UpdateUiState.info]。
     */
    fun checkForUpdate(manual: Boolean = false) = viewModelScope.launch {
        if (!manual) {
            if (updateChecked) return@launch
            updateChecked = true
        } else {
            _updateState.update { it.copy(checking = true, message = null) }
        }
        val info = container.update.checkLatest()
        val skipped = container.settings.first().skippedUpdateVersionCode
        _updateState.update { st ->
            when {
                info == null ->
                    st.copy(checking = false, message = if (manual) "检查失败，请检查网络后重试" else st.message)
                info.versionCode <= BuildConfig.VERSION_CODE ->
                    st.copy(checking = false, info = null, message = if (manual) "当前已是最新版本 v${BuildConfig.VERSION_NAME}" else st.message)
                // 启动自动检查时，用户已「跳过」的版本不再打扰；手动检查则照常提示
                !manual && info.versionCode <= skipped ->
                    st.copy(checking = false, info = null, message = null)
                else -> st.copy(checking = false, info = info, message = null)
            }
        }
    }

    /** 「稍后」：本次启动不再弹出（不落盘，下次启动仍会检查）。 */
    fun dismissUpdateForSession() {
        _updateState.update { it.copy(dismissedThisSession = true) }
    }

    /** 从「我的」页主动打开更新对话框（若已检测到新版本）。 */
    fun presentUpdateDialog() {
        _updateState.update { it.copy(dismissedThisSession = false) }
    }

    /** 「跳过此版本」：持久化记录，之后该版本及更旧版本不再弹窗。 */
    fun skipUpdateVersion() {
        val code = _updateState.value.info?.versionCode ?: return
        _updateState.update { it.copy(info = null, dismissedThisSession = true) }
        viewModelScope.launch { container.settings.setSkippedUpdateVersion(code) }
    }

    /** 应用内下载并调起安装。未授予安装权限时跳转授权页并给出提示。 */
    fun downloadAndInstallUpdate() = viewModelScope.launch {
        val info = _updateState.value.info ?: return@launch
        if (!container.update.canInstallPackages()) {
            val opened = container.update.openInstallSettings()
            _updateState.update {
                it.copy(
                    message = if (opened) "请先允许「安装未知来源应用」，授权后返回再点更新"
                    else "无法打开授权页，请到 系统设置 → 应用 → 电院 → 安装未知应用 手动开启",
                )
            }
            return@launch
        }
        _updateState.update { it.copy(downloading = true, progress = 0f, message = null) }
        val file = container.update.download(info) { p ->
            _updateState.update { it.copy(progress = p) }
        }
        _updateState.update { it.copy(downloading = false) }
        if (file == null) {
            _updateState.update { it.copy(message = "下载失败，请检查网络，或改用夸克网盘下载") }
            return@launch
        }
        runCatching { container.update.install(file) }
            .onFailure { _updateState.update { it.copy(message = "安装失败：${it.message}") } }
    }

    fun clearUpdateMessage() {
        _updateState.update { it.copy(message = null) }
    }

    init {
        viewModelScope.launch {
            bootstrap().join()
            maybeAutoSyncOnLaunch()
        }
        viewModelScope.launch {
            container.settings.flow.collect { settings ->
                com.fengkao.timetable.ui.theme.ThemePreference.mode =
                    com.fengkao.timetable.ui.theme.ThemeMode.of(settings.themeMode)
                com.fengkao.timetable.ui.theme.ThemePreference.skinId = settings.skinId
                _state.update { it.copy(settings = settings) }
            }
        }
    }


    fun loadCourseChanges() = viewModelScope.launch {
        val changes = withContext(Dispatchers.IO) { container.changes.load() }
        _state.update { it.copy(courseChanges = changes, courseChangesLoaded = true) }
    }

    fun loadCourseNotes() = viewModelScope.launch {
        val notes = withContext(Dispatchers.IO) { container.notes.all() }
        _state.update { it.copy(courseNotes = notes, courseNotesLoaded = true) }
    }

    /** 新增或覆盖一条课程笔记。 */
    fun saveCourseNote(note: com.fengkao.timetable.data.model.CourseNote) = viewModelScope.launch {
        withContext(Dispatchers.IO) {
            container.notes.upsert(note)
            // 提醒落库后立刻重排闹钟，否则设了提醒也不会响
            com.fengkao.timetable.notify.NoteReminders.reschedule(getApplication())
        }
        loadCourseNotes()
    }

    fun deleteCourseNote(id: String) = viewModelScope.launch {
        withContext(Dispatchers.IO) {
            container.notes.delete(id)
            com.fengkao.timetable.notify.NoteReminders.reschedule(getApplication())
        }
        loadCourseNotes()
    }

    fun setCourseNoteDone(id: String, done: Boolean) = viewModelScope.launch {
        withContext(Dispatchers.IO) {
            container.notes.setDone(id, done)
            // 已完成的提醒要撤掉，未完成的要重新排队
            com.fengkao.timetable.notify.NoteReminders.reschedule(getApplication())
        }
        loadCourseNotes()
    }

    /** 把相册选中的图片复制进私有目录，返回落盘后的绝对路径。 */
    suspend fun importNoteImage(bytes: ByteArray): String? =
        withContext(Dispatchers.IO) { container.notes.addImageBytes(bytes) }

    fun loadCampusTodos() = viewModelScope.launch {
        val list = withContext(Dispatchers.IO) { container.todos.all() }
        _state.update { it.copy(campusTodos = list, campusTodosLoaded = true) }
    }

    fun saveCampusTodo(todo: CampusTodo) = viewModelScope.launch {
        withContext(Dispatchers.IO) {
            container.todos.upsert(todo)
            com.fengkao.timetable.notify.NoteReminders.reschedule(getApplication())
        }
        loadCampusTodos()
    }

    fun deleteCampusTodo(id: String) = viewModelScope.launch {
        withContext(Dispatchers.IO) {
            container.todos.delete(id)
            com.fengkao.timetable.notify.NoteReminders.reschedule(getApplication())
        }
        loadCampusTodos()
    }

    fun setCampusTodoDone(id: String, done: Boolean) = viewModelScope.launch {
        withContext(Dispatchers.IO) {
            container.todos.setDone(id, done)
            com.fengkao.timetable.notify.NoteReminders.reschedule(getApplication())
        }
        loadCampusTodos()
    }

    /**
     * ICS 导入等批量写入：同标题 + 同时刻已存在则跳过（去重），
     * 全程只重排一次提醒、刷新一次列表，避免上百条逐条落盘回灌。
     */
    fun importIcsTodos(todos: List<CampusTodo>, onDone: (imported: Int, skipped: Int) -> Unit = { _, _ -> }) =
        viewModelScope.launch {
            val (imported, skipped) = withContext(Dispatchers.IO) {
                val keys = container.todos.all().mapTo(HashSet()) { it.title to it.deadlineMillis }
                var imp = 0
                var skip = 0
                for (todo in todos) {
                    val key = todo.title to todo.deadlineMillis
                    if (key in keys) {
                        skip++
                    } else {
                        container.todos.upsert(todo)
                        keys += key
                        imp++
                    }
                }
                if (imp > 0) com.fengkao.timetable.notify.NoteReminders.reschedule(getApplication())
                imp to skip
            }
            loadCampusTodos()
            onDone(imported, skipped)
        }

    private fun bootstrap() = viewModelScope.launch {
        val settings = container.settings.first()
        val calendarTerm = TermCalculator.autoTerm(today)
        val (schedule, availableTerms, todos) = withContext(Dispatchers.IO) {
            container.todos.migrateLegacyExamsIfNeeded(settings.exams)
            Triple(
                container.cache.load(calendarTerm) ?: container.cache.load(),
                container.cache.availableTerms(),
                container.todos.all(),
            )
        }
        val term = schedule?.let { TermSpec(it.xnm, it.term) } ?: calendarTerm
        _state.update {
            it.copy(
                bootstrapped = true,
                settings = settings,
                term = term,
                week = currentWeek(settings, term, schedule),
                schedule = schedule,
                availableTerms = availableTerms,
                campusTodos = todos,
                campusTodosLoaded = true,
            )
        }
        refreshWidgets()
    }

    private fun refreshWidgets() {
        WidgetUpdater.requestUpdateAll(getApplication())
        ClassReminders.reschedule(getApplication())
        com.fengkao.timetable.ui.tools.CampusToolAlarms.reschedule(getApplication())
    }

    internal fun setClassReminder(kind: ClassReminderKind, enabled: Boolean) = viewModelScope.launch {
        container.settings.setClassReminder(kind, enabled)
        reloadSettings()
    }

    internal fun saveExam(exam: ExamNote) = viewModelScope.launch { container.settings.saveExam(exam) }
    internal fun deleteExam(id: String) = viewModelScope.launch { container.settings.deleteExam(id) }

    internal suspend fun backupTo(uri: Uri) = withContext(Dispatchers.IO) {
        val backup = ScheduleBackup.from(container.cache, container.settings.first())
        val stream = getApplication<TimetableApp>().contentResolver.openOutputStream(uri, "wt")
            ?: throw java.io.IOException("No output stream")
        stream.bufferedWriter(Charsets.UTF_8).use { it.write(backup.encode()) }
    }

    internal suspend fun readBackup(uri: Uri): ScheduleBackup = withContext(Dispatchers.IO) {
        val stream = getApplication<TimetableApp>().contentResolver.openInputStream(uri)
            ?: throw java.io.IOException("No input stream")
        stream.use { ScheduleBackup.read(it) }
    }

    internal suspend fun applyBackup(backup: ScheduleBackup): Int {
        val count = withContext(Dispatchers.IO) { container.cache.importMissing(backup.semesters) }
        container.settings.restoreSchedulePreferences(backup)
        bootstrap().join()
        return count
    }

    internal fun createShareToken(): String {
        val current = state.value
        val term = current.term ?: TermCalculator.autoTerm()
        val courses = current.schedule?.courses.orEmpty() + current.settings.customCourses.map { it.toCourseBlock() }
        val visible = courses.filterNot { it.stableKey in current.settings.hiddenCourses }
        return ScheduleShareCodec.encode(ScheduleShareCodec.from(current.settings.termStartFor(term, current.schedule), visible))
    }

    internal suspend fun applySharedSchedule(data: SharedSchedule, term: TermSpec) {
        withContext(Dispatchers.IO) {
            container.cache.saveShared(data, term)
            container.settings.setTermStartEpochDay(data.mondayDate.toEpochDay(), term)
        }
        val settings = container.settings.first()
        _state.update { it.copy(settings = settings) }
        acceptImportedTerm(term).join()
    }

    private fun currentWeek(settings: AppSettings, term: TermSpec, schedule: CachedSchedule?): Int =
        TermCalculator.weekOf(settings.termStartFor(term, schedule), TermCalculator.today())
            .coerceIn(1, settings.effectiveTermWeeks(schedule))

    fun termStartOf(settings: AppSettings, term: TermSpec): LocalDate =
        settings.termStartFor(term, _state.value.schedule)

    fun selectTerm(term: TermSpec) {
        if (term == _state.value.term) return
        _state.update { it.copy(term = term, week = currentWeek(it.settings, term, null), schedule = null) }
        viewModelScope.launch {
            val cached = withContext(Dispatchers.IO) { container.cache.load(term) }
            _state.update {
                if (it.term == term) it.copy(schedule = cached, week = currentWeek(it.settings, term, cached))
                else it
            }
        }
    }

    fun acceptImportedTerm(term: TermSpec) = viewModelScope.launch {
        val cached = withContext(Dispatchers.IO) { container.cache.load(term) } ?: return@launch
        _state.update {
            it.copy(
                selectedTab = DongdianTab.Courses.ordinal,
                term = term,
                week = currentWeek(it.settings, term, cached),
                schedule = cached,
                availableTerms = it.availableTerms + term,
            )
        }
        if (cached.courses.isNotEmpty()) container.settings.advanceOnboarding()
        refreshWidgets()
    }


    // ------------------------------------------------------------ UI 状态操作

    internal fun advanceOnboarding() = viewModelScope.launch { container.settings.advanceOnboarding() }

    internal fun finishOnboarding() = viewModelScope.launch { container.settings.finishOnboarding() }

    internal fun hideOnboardingTip(tip: OnboardingTip) = viewModelScope.launch {
        container.settings.hideOnboardingTip(tip)
    }

    internal fun restartOnboarding() = viewModelScope.launch {
        container.settings.restartOnboarding()
        setTab(DongdianTab.Courses.ordinal)
    }

    fun setTab(index: Int) = _state.update { it.copy(selectedTab = index.coerceIn(DongdianTab.entries.indices)) }

    private var widgetNavigation: Job? = null

    /** Open the semester used by the widget, including after a cold start. */
    fun openCourseFromWidget(key: String?, term: TermSpec? = null, day: Boolean = false) {
        widgetNavigation?.cancel()
        widgetNavigation = viewModelScope.launch {
            val ready = state.first { it.bootstrapped }
            val target = term ?: ready.term ?: TermCalculator.autoTerm()
            val cached = withContext(Dispatchers.IO) { container.cache.load(target) }
            _state.update {
                it.copy(selectedTab = if (day) DongdianTab.Day.ordinal else DongdianTab.Courses.ordinal, widgetCourseKey = key,
                    term = target, schedule = cached, week = currentWeek(it.settings, target, cached))
            }
        }
    }

    fun consumeWidgetCourseKey() =
        _state.update { it.copy(widgetCourseKey = null) }


    /** 笔记提醒通知点击 → 首页打开该课程详情 */
    fun openNotesForCourse(course: String) =
        _state.update { it.copy(selectedTab = DongdianTab.Courses.ordinal, noteCourseRequested = course) }

    fun consumeNoteCourseRequest() =
        _state.update { it.copy(noteCourseRequested = null) }

    fun requestOpenTodoManager() =
        _state.update { it.copy(selectedTab = DongdianTab.Day.ordinal, openTodoManagerRequested = true) }

    fun consumeOpenTodoManager() =
        _state.update { it.copy(openTodoManagerRequested = false) }

    fun selectWeek(week: Int) =
        _state.update { it.copy(week = week.coerceIn(1, it.termWeeks)) }

    fun changeWeek(delta: Int) = selectWeek(_state.value.week + delta)

    fun jumpToday() {
        _state.update {
            val term = it.term ?: return@update it
            it.copy(week = currentWeek(it.settings, term, it.schedule))
        }
    }

    fun setThemeMode(mode: com.fengkao.timetable.ui.theme.ThemeMode) {
        // 先落内存偏好，界面立即切换；随后写入设置供冷启动读取。
        com.fengkao.timetable.ui.theme.ThemePreference.mode = mode
        viewModelScope.launch {
            container.settings.setThemeMode(mode.stored)
            WidgetUpdater.requestUpdateAll(getApplication())
        }
    }

    fun setSkin(id: String) {
        // 先落内存偏好，界面立即换肤；随后写入设置供冷启动读取
        com.fengkao.timetable.ui.theme.ThemePreference.skinId = id
        viewModelScope.launch {
            container.settings.setSkin(id)
            refreshWidgets()
        }
    }

    /** 删除某一学期的本地课表缓存；若删的是当前学期，自动切到剩余最新学期。 */
    fun removeTerm(term: TermSpec) = viewModelScope.launch {
        val remaining = withContext(Dispatchers.IO) {
            container.cache.remove(term)
            container.cache.availableTerms()
        }
        _state.update { st ->
            if (st.term == term) {
                val next = remaining.maxByOrNull { it.rank } ?: TermCalculator.autoTerm()
                st.copy(availableTerms = remaining, term = next, schedule = null)
            } else {
                st.copy(availableTerms = remaining)
            }
        }
        val current = _state.value.term
        if (current != null) {
            val cached = withContext(Dispatchers.IO) { container.cache.load(current) }
            _state.update { st ->
                if (st.term == current) st.copy(schedule = cached, week = currentWeek(st.settings, current, cached)) else st
            }
        }
        refreshWidgets()
    }

    /**
     * 按「考试周」区间生成备考草稿：仅取工作日，每天两场（09:00 / 14:30）依次填充，
     * 课程数超出时段时顺延到下一个考试日。结果仅作预览，确认后才写入待办。
     */
    fun buildExamDrafts(
        examStart: java.time.LocalDate,
        examEnd: java.time.LocalDate,
        courseNames: List<String>,
        durationMinutes: Int,
    ): List<com.fengkao.timetable.data.todo.ExamDraft> {
        val days = generateSequence(examStart) { it.plusDays(1) }
            .takeWhile { !it.isAfter(examEnd) }
            .filter { it.dayOfWeek.value <= 5 }
            .toList()
        if (days.isEmpty() || courseNames.isEmpty()) return emptyList()
        val slots = listOf(9 to 0, 14 to 30)
        val duration = durationMinutes.coerceIn(30, 300)
        return courseNames.mapIndexed { index, name ->
            val day = days[(index / slots.size) % days.size]
            val (hour, minute) = slots[index % slots.size]
            com.fengkao.timetable.data.todo.ExamDraft(
                courseName = name,
                date = day,
                startHour = hour,
                startMinute = minute,
                durationMinutes = duration,
            )
        }
    }

    /**
     * 保存备考草稿：逐条写入考试待办；[reviewReminder] 为 true 时额外生成考前 3 天、考前 1 天的复习提醒。
     * 已存在同课程同日期考试提醒的条目会被跳过，避免重复。
     */
    fun saveExamDrafts(
        drafts: List<com.fengkao.timetable.data.todo.ExamDraft>,
        reviewReminder: Boolean,
        onDone: (addedExams: Int, addedReviews: Int) -> Unit = { _, _ -> },
    ) = viewModelScope.launch {
        if (drafts.isEmpty()) {
            onDone(0, 0)
            return@launch
        }
        val st = _state.value
        val existing = withContext(Dispatchers.IO) { container.todos.all() }
        val now = System.currentTimeMillis()
        val batch = mutableListOf<CampusTodo>()
        var exams = 0
        var reviews = 0

        drafts.forEach { d ->
            val displayName = st.settings.nameOverrides[d.courseName] ?: d.courseName
            val startMs = CampusTodo.millisOf(d.date, d.startHour, d.startMinute)
            val endMs = startMs + d.durationMinutes * 60_000L
            val duplicated = existing.any {
                it.category == com.fengkao.timetable.data.todo.TodoCategory.EXAM &&
                    it.courseName == d.courseName && it.deadlineDate == d.date
            }
            if (duplicated) return@forEach

            batch += CampusTodo(
                id = java.util.UUID.randomUUID().toString(),
                title = displayName,
                category = com.fengkao.timetable.data.todo.TodoCategory.EXAM,
                courseName = d.courseName,
                deadlineMillis = startMs,
                endTimeMillis = endMs,
                remindLeadMinutes = 1440,
                remindAtMillis = CampusTodo.computeRemindAt(startMs, 1440),
                location = d.location,
                createdAt = now,
                updatedAt = now,
            )
            exams++

            if (reviewReminder) {
                listOf(3, 1).forEach { daysBefore ->
                    val remindMs = CampusTodo.millisOf(d.date.minusDays(daysBefore.toLong()), 9, 0)
                    if (remindMs <= now) return@forEach
                    batch += CampusTodo(
                        id = java.util.UUID.randomUUID().toString(),
                        title = "复习 · $displayName（考前${daysBefore}天）",
                        category = com.fengkao.timetable.data.todo.TodoCategory.TODO,
                        courseName = d.courseName,
                        deadlineMillis = remindMs,
                        remindLeadMinutes = 0,
                        remindAtMillis = remindMs,
                        createdAt = now,
                        updatedAt = now,
                    )
                    reviews++
                }
            }
        }

        if (batch.isNotEmpty()) {
            withContext(Dispatchers.IO) {
                batch.forEach { container.todos.upsert(it) }
                com.fengkao.timetable.notify.NoteReminders.reschedule(getApplication())
            }
            loadCampusTodos()
        }
        onDone(exams, reviews)
    }

    fun setTermStartEpochDay(value: Long) {
        viewModelScope.launch {
            val term = _state.value.term ?: TermCalculator.autoTerm()
            container.settings.setTermStartEpochDay(value, term)
            reloadSettings()
            jumpToday()
        }
    }

    fun setPeriodTimes(list: List<PeriodTime>) {
        viewModelScope.launch {
            container.settings.setPeriodTimes(list)
            reloadSettings()
        }
    }

    /** 学期周数（4..30），调整后回到“当前周” */
    fun setTermWeeks(weeks: Int) {
        viewModelScope.launch {
            container.settings.setTermWeeks(weeks)
            reloadSettings()
            jumpToday()
        }
    }

    /** 保存综测规则参数（权重 / 等级线 / 达标线等） */
    fun setComprehensiveParams(params: ComprehensiveParams) {
        viewModelScope.launch {
            container.settings.setComprehensiveParams(params)
            reloadSettings()
        }
    }

    /** 是否在课表中显示周六周日 */
    fun setShowWeekend(value: Boolean) {
        viewModelScope.launch {
            container.settings.setShowWeekend(value)
            reloadSettings()
        }
    }

    /** 日程页是否使用新版 dashboard 布局 */
    fun setDayNewLayout(value: Boolean) {
        viewModelScope.launch {
            container.settings.setDayNewLayout(value)
            reloadSettings()
        }
    }

    /** 是否显示开屏过渡动画 */
    fun setSplashEnabled(value: Boolean) {
        viewModelScope.launch {
            container.settings.setSplashEnabled(value)
            reloadSettings()
        }
    }

    /** 工具箱自定义排序（CampusTool.name 列表） */
    fun setToolOrder(order: List<String>) {
        viewModelScope.launch {
            container.settings.setToolOrder(order)
            reloadSettings()
        }
    }

    /** 隐藏/恢复一门课（仅本地显示，不影响同步） */
    fun toggleCourseHidden(key: String) {
        viewModelScope.launch {
            val s = container.settings.first()
            val next = if (key in s.hiddenCourses) s.hiddenCourses - key else s.hiddenCourses + key
            container.settings.setHiddenCourses(next)
            reloadSettings()
        }
    }

    /** 统计页：设置课程标签（类型/学分/硬核） */
    fun setCourseMeta(fullName: String, meta: com.fengkao.timetable.data.model.CourseMeta) = viewModelScope.launch {
        container.settings.setCourseMeta(fullName, meta)
        reloadSettings()
    }

    /** 自定义课程简称：short 为空时恢复官方课名；仅影响本机显示 */
    fun setCourseDisplayName(fullName: String, short: String) = viewModelScope.launch {
        container.settings.setNameOverride(fullName, short)
        reloadSettings()
    }

    /** 统计页：设置总学费（元） */
    fun setTuitionFee(fee: Int) = viewModelScope.launch {
        container.settings.setTuitionFee(fee)
        reloadSettings()
    }

    /** 添加用户手动课程（本地存储，与教务课表合并显示） */
    fun addCustomCourse(c: com.fengkao.timetable.data.model.CustomCourse) = viewModelScope.launch {
        container.settings.addCustomCourse(c)
        container.settings.advanceOnboarding()
        reloadSettings()
    }

    /** 删除用户手动课程 */
    fun removeCustomCourse(c: com.fengkao.timetable.data.model.CustomCourse) = viewModelScope.launch {
        container.settings.removeCustomCourse(c)
        reloadSettings()
    }

    /** 整体替换一组自排课程：用于编辑自排课程（移除旧时段、写入新时段）或批量删除 */
    fun replaceCustomCourses(
        remove: List<com.fengkao.timetable.data.model.CustomCourse>,
        add: List<com.fengkao.timetable.data.model.CustomCourse>,
    ) = viewModelScope.launch {
        container.settings.replaceCustomCourses(remove, add)
        reloadSettings()
    }

    /** 添加临时调课规则（Cancel / Move / AddExtra），独立存储不覆盖原始课表 */
    fun addScheduleAdjustment(adj: com.fengkao.timetable.data.model.ScheduleAdjustment) = viewModelScope.launch {
        container.settings.addScheduleAdjustment(adj)
        reloadSettings()
    }

    /** 删除临时调课规则，predicate 过滤匹配项 */
    fun removeScheduleAdjustment(predicate: (com.fengkao.timetable.data.model.ScheduleAdjustment) -> Boolean) = viewModelScope.launch {
        container.settings.removeScheduleAdjustment(predicate)
        reloadSettings()
    }

    /** 恢复全部被隐藏的课程 */
    fun restoreAllCourses() {
        viewModelScope.launch {
            container.settings.setHiddenCourses(emptySet())
            reloadSettings()
        }
    }

    /** 统计页「空闲时间块分析」：添加每周重复的事务占用 */
    fun addBusyBlock(title: String, dayOfWeek: Int, startMin: Int, endMin: Int) {
        if (title.isBlank() || endMin <= startMin) return
        viewModelScope.launch {
            val s = container.settings.first()
            val nextId = (s.busyBlocks.maxOfOrNull { it.id } ?: 0L) + 1
            val block = com.fengkao.timetable.data.model.BusyBlock(
                id = nextId,
                title = title.trim(),
                dayOfWeek = dayOfWeek.coerceIn(1, 7),
                startMin = startMin.coerceIn(0, 24 * 60),
                endMin = endMin.coerceIn(0, 24 * 60),
            )
            container.settings.setBusyBlocks(s.busyBlocks + block)
            reloadSettings()
        }
    }

    /** 统计页「空闲时间块分析」：删除事务占用 */
    fun removeBusyBlock(id: Long) {
        viewModelScope.launch {
            val s = container.settings.first()
            container.settings.setBusyBlocks(s.busyBlocks.filterNot { it.id == id })
            reloadSettings()
        }
    }

    // ------------------------------------------------------------ 课表自动同步

    /** 冷启动时若已到期，就在前台顺手更新一次；失败不打扰用户，交给后台周期任务。 */
    private suspend fun maybeAutoSyncOnLaunch() {
        val settings = container.settings.first()
        if (!settings.autoSyncEnabled) return
        if (_state.value.schedule == null) return
        val now = System.currentTimeMillis()
        val intervalMs = settings.syncIntervalDays * 24L * 60L * 60L * 1000L
        if (settings.scheduleSyncedAt > 0 && now - settings.scheduleSyncedAt < intervalMs) return
        // 前台重试节流：6 小时内只尝试一次，避免反复冷启动反复请求教务
        if (settings.scheduleSyncTriedAt > 0 && now - settings.scheduleSyncTriedAt < FOREGROUND_RETRY_GAP_MS) return
        if (isScheduleSyncPeak(LocalDateTime.now(CampusZone))) return
        container.settings.setScheduleSyncTriedAt(now)
        if (ScheduleSyncEngine.sync(getApplication()) is SyncOutcome.Success) {
            bootstrap().join()
        }
    }

    fun setAutoSyncEnabled(enabled: Boolean) = viewModelScope.launch {
        container.settings.setAutoSyncEnabled(enabled)
        ScheduleSyncScheduler.ensureScheduled(getApplication(), update = true)
        reloadSettings()
    }

    fun setSyncIntervalDays(days: Int) = viewModelScope.launch {
        container.settings.setSyncIntervalDays(days)
        ScheduleSyncScheduler.ensureScheduled(getApplication(), update = true)
        reloadSettings()
    }

    fun setAiProvider(id: String) = viewModelScope.launch {
        container.settings.setAiProvider(id)
        reloadSettings()
    }

    fun setAiBaseUrl(url: String) = viewModelScope.launch {
        container.settings.setAiBaseUrl(url)
        reloadSettings()
    }

    fun setAiModel(model: String) = viewModelScope.launch {
        container.settings.setAiModel(model)
        reloadSettings()
    }

    fun dismissPermissionGuide() = viewModelScope.launch {
        container.settings.setPermissionGuideSeen()
        reloadSettings()
    }

    /** 群消息 AI 提炼：未配置或调用失败返回 null，由界面回退本机规则。 */
    suspend fun aiExtractNotice(
        raw: String,
        termStart: LocalDate,
        knownCourses: List<String>,
    ): List<com.fengkao.timetable.data.todo.ExtractedNoticeDraft>? =
        withContext(Dispatchers.IO) {
            com.fengkao.timetable.data.ai.GroupNoticeAi.extract(
                getApplication(), _state.value.settings, raw, termStart, knownCourses,
            )
        }

    /** 设置页「立即更新」：手动兜底，不受自动同步开关限制。 */
    fun syncScheduleNow() {
        if (_state.value.syncingSchedule) return
        viewModelScope.launch {
            _state.update { it.copy(syncingSchedule = true, syncMessage = null) }
            when (val outcome = ScheduleSyncEngine.sync(getApplication())) {
                is SyncOutcome.Success -> {
                    bootstrap().join()
                    _state.update {
                        it.copy(
                            syncingSchedule = false,
                            syncMessage = "已更新 ${outcome.courseCount} 个课程时段",
                        )
                    }
                }

                SyncOutcome.NotLoggedIn -> _state.update {
                    it.copy(syncingSchedule = false, syncMessage = "登录状态已过期，请重新登录教务系统")
                }

                is SyncOutcome.Failed -> _state.update {
                    it.copy(syncingSchedule = false, syncMessage = "同步失败：${outcome.reason}")
                }
            }
        }
    }

    private suspend fun reloadSettings() {
        val s = container.settings.first()
        _state.update { it.copy(settings = s) }
        refreshWidgets()
    }
}
