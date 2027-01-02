package com.fengkao.timetable.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.fengkao.timetable.data.model.BusyBlock
import com.fengkao.timetable.data.TermSpec
import com.fengkao.timetable.data.TermCalculator
import com.fengkao.timetable.data.model.CachedSchedule
import com.fengkao.timetable.data.model.CourseMeta
import com.fengkao.timetable.data.model.PeriodTime
import com.fengkao.timetable.data.model.defaultPeriodTimes
import com.fengkao.timetable.data.model.validPeriodTimes
import com.fengkao.timetable.data.model.legacyDefaultPeriods
import com.fengkao.timetable.data.model.CustomCourse
import com.fengkao.timetable.data.model.ExamNote
import com.fengkao.timetable.data.ScheduleAdjustments
import com.fengkao.timetable.data.model.ScheduleAdjustment
import com.fengkao.timetable.data.comprehensive.ComprehensiveParams
import com.fengkao.timetable.data.comprehensive.defaultComprehensiveParams
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.time.LocalDate

data class AppSettings(
    /** 外观：system / light / dark */
    val themeMode: String = "system",
    /** 0 表示自动推算学期起始日 */
    val termStartEpochDay: Long = 0L,
    val termStartXnm: Int = 0,
    val termStartTerm: Int = 0,
    val lastXnm: Int = 0,
    val lastTerm: Int = 0,
    val lastSyncAt: Long = 0L,
    /** 课表自动同步：默认开启，仅复用 WebView 登录态，不保存账号密码 */
    val autoSyncEnabled: Boolean = true,
    /** 自动同步间隔天数（1–7），即「1 次 / N 天」 */
    val syncIntervalDays: Int = 1,
    /** 最近一次课表同步成功时间（毫秒） */
    val scheduleSyncedAt: Long = 0L,
    /** 最近一次课表同步尝试时间（毫秒），用于前台重试节流，避免频繁访问教务 */
    val scheduleSyncTriedAt: Long = 0L,
    val periodTimesJson: String = "",
    /** 学期总周数（默认 16 周） */
    val termWeeks: Int = 16,
    /** 课表是否显示周六周日（默认显示工作日） */
    val showWeekend: Boolean = false,
    /** 启动时是否显示浅色开屏过渡动画 */
    val splashEnabled: Boolean = true,
    /** 本地隐藏的课程（stableKey 集合，仅影响显示，不影响同步数据） */
    val hiddenCourses: Set<String> = emptySet(),
    /** 工具箱自定义排序（CampusTool.name 列表；空表示默认顺序） */
    val toolOrder: List<String> = emptyList(),
    /** 桌面 Widget 课程显示简称（课名→简称） */
    val nameOverrides: Map<String, String> = emptyMap(),
    /** 每门课的本地标签：类型 / 学分 / 硬核标记（统计页画像用） */
    val courseMeta: Map<String, CourseMeta> = emptyMap(),
    /** 总学费（元），用于学费回本统计 */
    val tuitionFee: Int = 6000,
    /** 用户手动添加的课程（本地，与教务课表合并显示） */
    val customCourses: List<com.fengkao.timetable.data.model.CustomCourse> = emptyList(),
    /** 临时调课记录（按周生效，独立于教务课表，不覆盖原始数据） */
    val scheduleAdjustments: List<ScheduleAdjustment> = emptyList(),
    /** 统计页「空闲时间块分析」：用户手动添加的每周重复事务占用 */
    val busyBlocks: List<BusyBlock> = emptyList(),
    val customTermStarts: Map<String, String> = emptyMap(),
    val remindBefore: Boolean = true,
    /** 课前提醒提前的分钟数（自定义，默认 15） */
    val remindBeforeMinutes: Int = 15,
    val remindAtStart: Boolean = true,
    val remindEarly: Boolean = false,
    val exams: List<ExamNote> = emptyList(),
    val onboardingStep: OnboardingStep? = null,
    val toolsTipSeen: Boolean = false,
    val widgetsTipSeen: Boolean = false,
    /** 柔釉皮肤 id，默认 salt-mint（海盐薄荷） */
    val skinId: String = "salt-mint",
    /** 综测规则参数（权重 / 等级线 / 达标线 / 发展换算），默认见 defaultComprehensiveParams() */
    val comprehensiveParams: ComprehensiveParams = defaultComprehensiveParams(),
    /** 首次启动权限引导是否已看过/跳过 */
    val permissionGuideSeen: Boolean = false,
    /** 用户「跳过此版本」的更新版本号；启动弹窗时低于等于该值的版本不再打扰 */
    val skippedUpdateVersionCode: Int = 0,
) {
    fun customTermStart(term: TermSpec): LocalDate? {
        val custom = customTermStarts[term.storageKey]?.toLongOrNull()
        val ownerXnm = termStartXnm.takeIf { it > 0 } ?: lastXnm
        val ownerTerm = termStartTerm.takeIf { it > 0 } ?: lastTerm
        val legacy = termStartEpochDay.takeIf { ownerXnm == term.xnm && ownerTerm == term.term }
        return dateOf(custom ?: legacy)
    }

    fun termStartFor(term: TermSpec, schedule: CachedSchedule? = null): LocalDate =
        customTermStart(term)
            ?: dateOf(schedule?.takeIf { it.xnm == term.xnm && it.term == term.term }?.firstWeekMonday)
            ?: TermCalculator.defaultTermStart(term.xnm, term.term)

    fun effectiveTermWeeks(schedule: CachedSchedule?): Int = maxOf(termWeeks, schedule?.importedWeekCount ?: 0)

    /** 仅取属于指定学期的自排课程（P1-06：切学期不串课表） */
    fun customCoursesFor(term: TermSpec): List<CustomCourse> =
        customCourses.filter { it.termKey == term.storageKey }

    private fun dateOf(epoch: Long?): LocalDate? =
        epoch?.takeIf { it > 0 }?.let { runCatching { LocalDate.ofEpochDay(it) }.getOrNull() }

    fun periodTimes(): List<PeriodTime> =
        if (periodTimesJson.isBlank()) defaultPeriodTimes()
        else runCatching {
            json.decodeFromString(ListSerializer(PeriodTime.serializer()), periodTimesJson)
        }.getOrNull()?.takeIf { validPeriodTimes(it) && it != legacyDefaultPeriods } ?: defaultPeriodTimes()
}

private val json = Json { ignoreUnknownKeys = true }

private val examSerializer = ListSerializer(ExamNote.serializer())

private fun examsFrom(raw: String?): List<ExamNote> =
    raw?.let { runCatching { json.decodeFromString(examSerializer, it) }.getOrNull() }.orEmpty()

private val HIDDEN_SERIALIZER = ListSerializer(String.serializer())
private val strMapSerializer = MapSerializer(String.serializer(), String.serializer())

/** 旧数据的一次性迁移：把 termKey 为空的自排课程归入指定学期（纯函数，便于单测）。 */
internal fun migrateCustomCourses(courses: List<CustomCourse>, termKey: String): List<CustomCourse> =
    courses.map { if (it.termKey.isBlank()) it.copy(termKey = termKey) else it }

private fun readTermStarts(raw: String?): Map<String, String> =
    raw?.let { runCatching { json.decodeFromString(strMapSerializer, it) }.getOrNull() }.orEmpty()

private val metaMapSerializer = MapSerializer(String.serializer(), CourseMeta.serializer())

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "timetable_settings")

class SettingsStore(private val context: Context) {

    private object Keys {
        val themeMode = stringPreferencesKey("theme_mode")
        val termStart = longPreferencesKey("term_start_epoch_day")
        val termStartXnm = intPreferencesKey("term_start_xnm")
        val termStartTerm = intPreferencesKey("term_start_term")
        val customTermStarts = stringPreferencesKey("custom_term_starts")
        val lastXnm = intPreferencesKey("last_xnm")
        val lastTerm = intPreferencesKey("last_term")
        val lastSyncAt = longPreferencesKey("last_sync_at")
        val autoSyncEnabled = booleanPreferencesKey("schedule_auto_sync_enabled")
        val syncIntervalDays = intPreferencesKey("schedule_sync_interval_days")
        val scheduleSyncedAt = longPreferencesKey("schedule_synced_at")
        val scheduleSyncTriedAt = longPreferencesKey("schedule_sync_tried_at")
        val periodTimes = stringPreferencesKey("period_times_json")
        val onboardingStep = stringPreferencesKey("onboarding_step")
        val toolsTipSeen = booleanPreferencesKey("onboarding_tools_seen")
        val widgetsTipSeen = booleanPreferencesKey("onboarding_widgets_seen")
        val remindBefore = booleanPreferencesKey("class_reminder_before")
        val remindBeforeMinutes = intPreferencesKey("class_reminder_before_minutes")
        val remindAtStart = booleanPreferencesKey("class_reminder_start")
        val remindEarly = booleanPreferencesKey("class_reminder_early")
        val exams = stringPreferencesKey("local_exams")
        val termWeeks = intPreferencesKey("term_weeks")
        val showWeekend = booleanPreferencesKey("show_weekend")
        val splashEnabled = booleanPreferencesKey("splash_enabled")
        val hiddenCourses = stringPreferencesKey("hidden_courses_json")
        val toolOrder = stringPreferencesKey("tool_order_json")
        val nameOverrides = stringPreferencesKey("name_overrides_json")
        val courseMeta = stringPreferencesKey("course_meta_json")
        val tuitionFee = intPreferencesKey("tuition_fee")
        val customCourses = stringPreferencesKey("custom_courses_json")
        val scheduleAdjustments = stringPreferencesKey("schedule_adjustments_json")
        val busyBlocks = stringPreferencesKey("busy_blocks_json")
        val skinId = stringPreferencesKey("skin_id")
        val comprehensiveParams = stringPreferencesKey("comprehensive_params_json")
        val permissionGuideSeen = booleanPreferencesKey("permission_guide_seen")
        val skippedUpdateVersionCode = intPreferencesKey("skipped_update_version_code")
    }

    val flow: Flow<AppSettings> = context.dataStore.data.map { p ->
        AppSettings(
            themeMode = p[Keys.themeMode] ?: "system",
            termStartEpochDay = p[Keys.termStart] ?: 0L,
            termStartXnm = p[Keys.termStartXnm] ?: 0,
            termStartTerm = p[Keys.termStartTerm] ?: 0,
            customTermStarts = readTermStarts(p[Keys.customTermStarts]),
            lastXnm = p[Keys.lastXnm] ?: 0,
            lastTerm = p[Keys.lastTerm] ?: 0,
            lastSyncAt = p[Keys.lastSyncAt] ?: 0L,
            autoSyncEnabled = p[Keys.autoSyncEnabled] ?: true,
            syncIntervalDays = (p[Keys.syncIntervalDays] ?: 1).coerceIn(1, 7),
            scheduleSyncedAt = p[Keys.scheduleSyncedAt] ?: 0L,
            scheduleSyncTriedAt = p[Keys.scheduleSyncTriedAt] ?: 0L,
            periodTimesJson = p[Keys.periodTimes].orEmpty(),
            onboardingStep = OnboardingStep.entries.firstOrNull { it.name == p[Keys.onboardingStep] },
            toolsTipSeen = p[Keys.toolsTipSeen] ?: false,
            widgetsTipSeen = p[Keys.widgetsTipSeen] ?: false,
            remindBefore = p[Keys.remindBefore] ?: true,
            remindBeforeMinutes = (p[Keys.remindBeforeMinutes] ?: 15).coerceIn(1, 120),
            remindAtStart = p[Keys.remindAtStart] ?: true,
            remindEarly = p[Keys.remindEarly] ?: false,
            exams = examsFrom(p[Keys.exams]),
            termWeeks = (p[Keys.termWeeks] ?: 16).coerceIn(4, 30),
            showWeekend = p[Keys.showWeekend] ?: false,
            splashEnabled = p[Keys.splashEnabled] ?: true,
            hiddenCourses = p[Keys.hiddenCourses]
                ?.let { raw -> runCatching { json.decodeFromString(HIDDEN_SERIALIZER, raw) }.getOrNull() }
                ?.toSet()
                ?: emptySet(),
            toolOrder = p[Keys.toolOrder]
                ?.let { raw -> runCatching { json.decodeFromString(HIDDEN_SERIALIZER, raw) }.getOrNull() }
                ?: emptyList(),
            courseMeta = p[Keys.courseMeta]
                ?.let { raw ->
                    runCatching {
                        Json.decodeFromString(metaMapSerializer, raw)
                    }.getOrNull()
                }
                ?: emptyMap(),
            tuitionFee = p[Keys.tuitionFee] ?: 6000,
            customCourses = p[Keys.customCourses]
                ?.let { raw ->
                    runCatching {
                        Json.decodeFromString(ListSerializer(com.fengkao.timetable.data.model.CustomCourse.serializer()), raw)
                    }.getOrNull()
                }
                ?: emptyList(),
            scheduleAdjustments = p[Keys.scheduleAdjustments]
                ?.let { raw ->
                    runCatching {
                        Json.decodeFromString(ListSerializer(ScheduleAdjustment.serializer()), raw)
                    }.getOrNull()
                }
                ?: emptyList(),
            nameOverrides = p[Keys.nameOverrides]
                ?.let { raw ->
                    runCatching {
                        Json.decodeFromString(strMapSerializer, raw)
                    }.getOrNull()
                }
                ?: emptyMap(),
            busyBlocks = p[Keys.busyBlocks]
                ?.let { raw ->
                    runCatching {
                        json.decodeFromString(ListSerializer(BusyBlock.serializer()), raw)
                    }.getOrNull()
                }
                ?: emptyList(),
            skinId = p[Keys.skinId] ?: "salt-mint",
            comprehensiveParams = p[Keys.comprehensiveParams]
                ?.let { raw -> runCatching { json.decodeFromString(ComprehensiveParams.serializer(), raw) }.getOrNull() }
                ?: defaultComprehensiveParams(),
            permissionGuideSeen = p[Keys.permissionGuideSeen] ?: false,
            skippedUpdateVersionCode = p[Keys.skippedUpdateVersionCode] ?: 0,
        )
    }

    suspend fun first(): AppSettings = flow.first()

    suspend fun setThemeMode(value: String) = context.dataStore.edit { it[Keys.themeMode] = value }

    suspend fun setSkin(value: String) = context.dataStore.edit { it[Keys.skinId] = value }
    suspend fun setTermStartEpochDay(value: Long, term: TermSpec) = context.dataStore.edit {
        val dates = readTermStarts(it[Keys.customTermStarts]).toMutableMap()
        dates[term.storageKey] = value.toString()
        it[Keys.customTermStarts] = json.encodeToString(strMapSerializer, dates)
    }

    suspend fun setLastSync(xnm: Int, term: Int, at: Long) = context.dataStore.edit {
        val previousRank = (it[Keys.lastXnm] ?: 0) * 3 + (it[Keys.lastTerm] ?: 0)
        val incomingRank = xnm * 3 + term
        if (incomingRank > previousRank || (incomingRank == previousRank && at >= (it[Keys.lastSyncAt] ?: 0L))) {
            if ((it[Keys.termStart] ?: 0L) > 0 && it[Keys.termStartXnm] == null && previousRank > 0) {
                it[Keys.termStartXnm] = it[Keys.lastXnm] ?: 0
                it[Keys.termStartTerm] = it[Keys.lastTerm] ?: 0
            }
            it[Keys.lastXnm] = xnm
            it[Keys.lastTerm] = term
            it[Keys.lastSyncAt] = at
        }
    }

    suspend fun setAutoSyncEnabled(value: Boolean) =
        context.dataStore.edit { it[Keys.autoSyncEnabled] = value }

    suspend fun setSyncIntervalDays(days: Int) =
        context.dataStore.edit { it[Keys.syncIntervalDays] = days.coerceIn(1, 7) }

    suspend fun setScheduleSyncedAt(at: Long) =
        context.dataStore.edit { it[Keys.scheduleSyncedAt] = at }

    suspend fun setScheduleSyncTriedAt(at: Long) =
        context.dataStore.edit { it[Keys.scheduleSyncTriedAt] = at }

    suspend fun setPeriodTimes(list: List<PeriodTime>) = context.dataStore.edit {
        require(validPeriodTimes(list))
        if (list == defaultPeriodTimes()) it.remove(Keys.periodTimes)
        else it[Keys.periodTimes] = json.encodeToString(ListSerializer(PeriodTime.serializer()), list)
    }

    suspend fun saveExam(exam: ExamNote) = context.dataStore.edit {
        val exams = examsFrom(it[Keys.exams]).filterNot { existing -> existing.id == exam.id } + exam
        it[Keys.exams] = json.encodeToString(examSerializer, exams)
    }

    suspend fun deleteExam(id: String) = context.dataStore.edit {
        val exams = examsFrom(it[Keys.exams]).filterNot { existing -> existing.id == id }
        it[Keys.exams] = json.encodeToString(examSerializer, exams)
    }

    suspend fun advanceOnboarding() = context.dataStore.edit { prefs ->
        val current = prefs[Keys.onboardingStep]
        if (current == null || current == OnboardingStep.Import.name) {
            prefs[Keys.onboardingStep] = OnboardingStep.Agenda.name
        }
    }

    suspend fun finishOnboarding() = context.dataStore.edit { it[Keys.onboardingStep] = OnboardingStep.Done.name }

    suspend fun hideOnboardingTip(tip: OnboardingTip) = context.dataStore.edit {
        val key = when (tip) {
            OnboardingTip.Tools -> Keys.toolsTipSeen
            OnboardingTip.Widgets -> Keys.widgetsTipSeen
        }
        it[key] = true
    }

    suspend fun restartOnboarding() = context.dataStore.edit {
        it[Keys.onboardingStep] = OnboardingStep.Import.name
        it.remove(Keys.toolsTipSeen)
        it.remove(Keys.widgetsTipSeen)
    }

    suspend fun setClassReminder(kind: com.fengkao.timetable.data.ClassReminderKind, value: Boolean) =
        context.dataStore.edit {
            val key = when (kind) {
                com.fengkao.timetable.data.ClassReminderKind.Before -> Keys.remindBefore
                com.fengkao.timetable.data.ClassReminderKind.Start -> Keys.remindAtStart
                com.fengkao.timetable.data.ClassReminderKind.Early -> Keys.remindEarly
            }
            it[key] = value
        }

    /** 课前提醒提前分钟数（1–120，自定义） */
    suspend fun setRemindBeforeMinutes(minutes: Int) = context.dataStore.edit {
        it[Keys.remindBeforeMinutes] = minutes.coerceIn(1, 120)
    }

    internal suspend fun restoreSchedulePreferences(backup: ScheduleBackup) = context.dataStore.edit {
        val serializer = ListSerializer(CustomCourse.serializer())
        val current = it[Keys.customCourses]?.let { raw ->
            runCatching { json.decodeFromString(serializer, raw) }.getOrDefault(emptyList())
        }.orEmpty()
        if (backup.manualCourses.isNotEmpty()) {
            // 旧备份（无 termKey）归入当前激活学期；带 termKey 的保持原学期归属
            val target = activeTermKey(it)
            val incoming = migrateCustomCourses(backup.manualCourses, target)
            it[Keys.customCourses] = json.encodeToString(serializer, (current + incoming).distinct())
        }
        val currentPeriods = AppSettings(periodTimesJson = it[Keys.periodTimes].orEmpty()).periodTimes()
        val importedPeriods = backup.customPeriods
        if (importedPeriods != null && currentPeriods == defaultPeriodTimes()) {
            it[Keys.periodTimes] = json.encodeToString(ListSerializer(PeriodTime.serializer()), importedPeriods)
        }
    }

    suspend fun setTermWeeks(weeks: Int) = context.dataStore.edit {
        it[Keys.termWeeks] = weeks.coerceIn(4, 30)
    }

    suspend fun setShowWeekend(value: Boolean) = context.dataStore.edit {
        it[Keys.showWeekend] = value
    }

    suspend fun setSplashEnabled(value: Boolean) {
        // 同步写入 SharedPreferences 镜像，供冷启动在 DataStore 加载前即时判断
        com.fengkao.timetable.ui.LaunchSplashState.setEnabled(context, value)
        context.dataStore.edit { it[Keys.splashEnabled] = value }
    }

    suspend fun setHiddenCourses(hidden: Set<String>) = context.dataStore.edit {
        if (hidden.isEmpty()) it.remove(Keys.hiddenCourses)
        else it[Keys.hiddenCourses] = json.encodeToString(HIDDEN_SERIALIZER, hidden.toList())
    }

    suspend fun setToolOrder(order: List<String>) = context.dataStore.edit {
        if (order.isEmpty()) it.remove(Keys.toolOrder)
        else it[Keys.toolOrder] = json.encodeToString(HIDDEN_SERIALIZER, order)
    }

    /** 设置课程标签（类型/学分/硬核） */
    suspend fun setCourseMeta(fullName: String, meta: CourseMeta) = context.dataStore.edit { p ->
        val cur = runCatching {
            Json.decodeFromString(metaMapSerializer, p[Keys.courseMeta] ?: "{}")
        }.getOrNull() ?: emptyMap()
        p[Keys.courseMeta] = json.encodeToString(metaMapSerializer, cur + (fullName to meta))
    }

    /** 当前激活学期（lastXnm/lastTerm 有效时用其作为 storageKey，否则按校历推算） */
    private fun activeTermKey(p: Preferences): String {
        val xnm = p[Keys.lastXnm] ?: 0
        val term = p[Keys.lastTerm] ?: 0
        return if (xnm > 0 && term > 0) "${xnm}_$term" else TermCalculator.autoTerm().storageKey
    }

    /** 旧数据一次性迁移：把 termKey 为空的自排课程归入当前激活学期并持久化（幂等） */
    suspend fun migrateLegacyCustomCourses() = context.dataStore.edit { p ->
        val serializer = ListSerializer(CustomCourse.serializer())
        val cur = runCatching { json.decodeFromString(serializer, p[Keys.customCourses] ?: "[]") }.getOrNull() ?: return@edit
        if (cur.none { it.termKey.isBlank() }) return@edit
        p[Keys.customCourses] = json.encodeToString(serializer, migrateCustomCourses(cur, activeTermKey(p)))
    }

    /** 添加/删除用户手动课程 */
    suspend fun addCustomCourse(c: CustomCourse) = context.dataStore.edit { p ->
        val serializer = ListSerializer(CustomCourse.serializer())
        val cur = runCatching { json.decodeFromString(serializer, p[Keys.customCourses] ?: "[]") }.getOrNull() ?: emptyList()
        val normalized = if (c.termKey.isBlank()) c.copy(termKey = activeTermKey(p)) else c
        p[Keys.customCourses] = json.encodeToString(serializer, cur + normalized)
    }

    suspend fun removeCustomCourse(c: com.fengkao.timetable.data.model.CustomCourse) = context.dataStore.edit { p ->
        val cur = runCatching {
            Json.decodeFromString(ListSerializer(com.fengkao.timetable.data.model.CustomCourse.serializer()), p[Keys.customCourses] ?: "[]")
        }.getOrNull() ?: emptyList()
        val next = cur.filterNot { it == c }
        if (next.isEmpty()) p.remove(Keys.customCourses)
        else p[Keys.customCourses] = json.encodeToString(
            ListSerializer(com.fengkao.timetable.data.model.CustomCourse.serializer()),
            next,
        )
    }

    /** 整体替换一组自排课程：一次写入里先移除旧记录再追加新记录（编辑自排课程用）；仅影响传入条目所在的学期 */
    suspend fun replaceCustomCourses(
        remove: List<CustomCourse>,
        add: List<CustomCourse>,
    ) = context.dataStore.edit { p ->
        val serializer = ListSerializer(CustomCourse.serializer())
        val cur = runCatching { json.decodeFromString(serializer, p[Keys.customCourses] ?: "[]") }.getOrNull() ?: emptyList()
        val target = activeTermKey(p)
        val incoming = add.map { if (it.termKey.isBlank()) it.copy(termKey = target) else it }
        val next = cur.filterNot { it in remove } + incoming
        if (next.isEmpty()) p.remove(Keys.customCourses)
        else p[Keys.customCourses] = json.encodeToString(serializer, next)
    }

    /** 临时调课规则独立管道：Cancel/Move/AddExtra 三种，同目标覆盖、不同目标共存 */
    suspend fun addScheduleAdjustment(adj: ScheduleAdjustment) = context.dataStore.edit { p ->
        val cur = runCatching {
            Json.decodeFromString(ListSerializer(ScheduleAdjustment.serializer()), p[Keys.scheduleAdjustments] ?: "[]")
        }.getOrNull() ?: emptyList()
        p[Keys.scheduleAdjustments] = json.encodeToString(
            ListSerializer(ScheduleAdjustment.serializer()),
            ScheduleAdjustments.upsert(cur, adj),
        )
    }

    suspend fun removeScheduleAdjustment(predicate: (ScheduleAdjustment) -> Boolean) = context.dataStore.edit { p ->
        val cur = runCatching {
            Json.decodeFromString(ListSerializer(ScheduleAdjustment.serializer()), p[Keys.scheduleAdjustments] ?: "[]")
        }.getOrNull() ?: emptyList()
        val next = cur.filterNot(predicate)
        if (next.isEmpty()) p.remove(Keys.scheduleAdjustments)
        else p[Keys.scheduleAdjustments] = json.encodeToString(
            ListSerializer(ScheduleAdjustment.serializer()),
            next,
        )
    }

    /** 设置总学费（元） */
    suspend fun setTuitionFee(fee: Int) = context.dataStore.edit {
        it[Keys.tuitionFee] = fee.coerceIn(0, 1_000_000)
    }

    /** 设置事务占用列表（空闲时间块分析用；空列表则清除 key） */
    suspend fun setBusyBlocks(list: List<BusyBlock>) = context.dataStore.edit {
        if (list.isEmpty()) it.remove(Keys.busyBlocks)
        else it[Keys.busyBlocks] = json.encodeToString(ListSerializer(BusyBlock.serializer()), list)
    }

    /** 设置某门课在桌面 Widget 上的显示简称（short 为空则恢复全称） */
    suspend fun setNameOverride(fullName: String, short: String) = context.dataStore.edit { p ->
        val cur = runCatching {
            Json.decodeFromString(strMapSerializer, p[Keys.nameOverrides] ?: "{}")
        }.getOrNull() ?: emptyMap()
        val next = if (short.isBlank()) cur - fullName else cur + (fullName to short)
        if (next.isEmpty()) p.remove(Keys.nameOverrides)
        else p[Keys.nameOverrides] = json.encodeToString(strMapSerializer, next)
    }

    /** 保存综测规则参数；等于默认值时清除 key（保持 DataStore 干净，便于后续默认值升级自动生效）。 */
    suspend fun setComprehensiveParams(params: ComprehensiveParams) = context.dataStore.edit {
        runCatching {
            if (params == defaultComprehensiveParams()) it.remove(Keys.comprehensiveParams)
            else it[Keys.comprehensiveParams] = json.encodeToString(ComprehensiveParams.serializer(), params)
        }
    }

    suspend fun setPermissionGuideSeen() = context.dataStore.edit {
        it[Keys.permissionGuideSeen] = true
    }

    /** 记录用户「跳过此版本」的版本号，之后启动不再弹窗提醒该版本及更旧版本 */
    suspend fun setSkippedUpdateVersion(code: Int) = context.dataStore.edit {
        it[Keys.skippedUpdateVersionCode] = code
    }
}
