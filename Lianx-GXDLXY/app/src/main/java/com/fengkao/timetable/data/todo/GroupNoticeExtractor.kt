package com.fengkao.timetable.data.todo

import com.fengkao.timetable.data.CampusZone
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlin.math.min

/**
 * 群消息提炼结果草稿：供用户在弹窗中核对或一键加入课表待办。
 */
data class ExtractedNoticeDraft(
    val title: String,
    val detail: String,
    val category: TodoCategory,
    val deadlineMillis: Long?,
    val matchedTimePhrase: String,
    val examWeek: Int? = null,
    val examDayOfWeek: Int? = null,
    val suggestedLeadMinutes: Int = 120,
    val courseName: String = "",
    val location: String = "",
    val needsDateConfirmation: Boolean = false,
    val needsTimeConfirmation: Boolean = false,
)

/**
 * 按句子中的行动和时间线索生成本机草稿。
 *
 * 支持识别：
 * - 教学周表达：「第14周周末考电机学」「第十五周周三下午」「16周周六」→ 自动结合第一周周一换算日期
 * - 显式日期：「2026年11月28日 20:00」「11月28日晚8点半前」「12.05 17:30截止」「11/30 23:59」
 * - 相对日期：「今晚10点前」「明天下午5点」「后天中午12点」「本周五18:00前」「下周三晚」
 * - 事项浓缩：自动剥离 @全体成员 / 问候语 / 收到请回复，提炼核心动宾短语、书名号主题、地点与提交方式
 */
object GroupNoticeExtractor {

    private val noisePrefixes = listOf(
        Regex("""^(?:@全体成员|@所有人|全体成员|各位同学(?:们)?(?:大家)?(?:早上好|上午好|中午好|下午好|晚上好|好)?|同学们(?:好)?|大家(?:好|注意(?:一下)?)|紧急通知|重要通知|班级通知|通知|温馨提示)\s*[!！,，:：。.\s]*"""),
    )
    private val noiseSentences = Regex("""^(?:收到请回复|请大家相互转告|请同学们互相转告|望周知|特此通知|谢谢大家|辛苦大家|勿忘)[!！。.\s]*$""")

    private val bookTitleRegex = Regex("""[《【「]([^》】」]{2,28})[》】」]""")
    private val aboutNoticeRegex = Regex("""关于(?:开展|举办|组织|做好|收集|提交|报名)?(.{3,28}?)(?:的通知|的公告|的通知如下|通知|事宜|工作)""")
    private val actionClauseRegex = Regex(
        """(?:请(?:各位|全体|相关|申请|报名|参赛)?(?:同学|成员|队长|班委|大家)?(?:务必|按时|抓紧|尽快|记得|注意)?(?:于|在)?[^，。；;\n]{0,18}?)((?:提交|上交|交至|发至|发送|填写|填报|报名|参加|完成|上传|汇总|携带|打印|确认|核对|准备|复习)[^，。；;!！\n]{2,26})"""
    )
    private val examCourseRegex = Regex("""(?:考试科目[:：]?|考试[:：]|考(?!试|场)|测验[:：]?)\s*([A-Za-z0-9\u4e00-\u9fa5（）()]{2,18})""")
    private val placeOrChannelRegex = Regex(
        """(?:交至|交到|地点[:：在]?|教室[:：在]?|发至邮箱|发送至|邮箱[:：]?|群相册|小程序|问卷星|腾讯文档)\s*([^\s，。；;!！\n]{2,32})"""
    )

    // 教学周：「第14周周末」「第十四周周六」「14周周五」
    private val teachingWeekRegex = Regex(
        """第?\s*([0-9]{1,2}|[一二三四五六七八九十]{1,3})\s*周\s*(?:的)?\s*(周末|周[一二三四五六日天]|星期[一二三四五六日天]|礼拜[一二三四五六日天])?"""
    )

    // 显式年月日 / 月日：「2026年11月28日」「11月28号」「2026-11-28」「11.28」（排除 1.2 这种章节号，要求后面跟时间或截止词或月日格式）
    private val explicitYmdRegex = Regex("""(20\d{2})\s*[-/.年]\s*(\d{1,2})\s*[-/.月]\s*(\d{1,2})\s*[日号]?""")
    private val explicitMdChineseRegex = Regex("""(\d{1,2})\s*月\s*(\d{1,2})\s*[日号]""")
    private val explicitMdDotSlashRegex = Regex("""(?<!\d)(\d{1,2})\s*[./]\s*(\d{1,2})(?!\d)(?=\s*(?:日|号|前|截止|之前|上午|中午|下午|晚上|晚|早|\d{1,2}\s*[:：点时]))""")

    // 相对日期：「今天」「今晚」「明天」「明早」「后天」「大后天」「本周五」「下周三」「周日」
    private val relativeDayRegex = Regex(
        """(今天|今日|今晚|今早|明天|明日|明早|明晚|后天|大后天|(?:本周|这周|下周)\s*(?:周末|[一二三四五六日天]|周[一二三四五六日天]|星期[一二三四五六日天])|(?:周|星期|礼拜)[一二三四五六日天]|周末)"""
    )

    // 时刻：「下午5点半」「晚上8:30」「20:00」「17点」「中午12点」
    private val timeOfDayRegex = Regex(
        """(凌晨|早上|早晨|上午|中午|下午|傍晚|晚上|今晚|明晚|晚|早)?\s*(\d{1,2}|[一二三四五六七八九十两]{1,2})\s*(?:[:：]\s*(\d{1,2})|[点时]\s*(?:(半)|(\d{1,2})\s*分?)?)"""
    )
    private val actionObject = Regex("""(?:提交|上交|上传|填写|填报|完成|交(?:上|下|齐)?|带上|携带|打印|报名(?:参加)?)\s*([^，。；;！!\n]{2,24})""")
    private val periodBucketRegex = Regex("""(早上|上午|中午|下午|晚上|今晚|明晚|晚间)""")

    private val actionSignal = Regex("报名|登记|提交|上交|交至|交到|交表|交材料|上传|发送|发至|填报|填写|参会|参加|签到|集合|交作业|交实验|交报告|交截图|截止|之前|前交|考试|期末考|期中考|补考|随堂考|随堂测|考场|测验|定于|改到|改为|推迟|延期|记得|务必|复习|完成|携带|带上|打印|报告|的通知")
    private val acknowledgement = Regex("^(?:[收到好的嗯。，！!\u3000 ]+|收到请回复|请回复收到|谢谢大家|辛苦大家|转发|望周知)[！!。\u3000 ]*$")
    private val postponed = Regex("改(?:到|为|至|期至)|(?:推迟|延期|延后|调整)(?:到|至|为)")
    private val cancelled = Regex("(?:已取消|取消了|暂缓|不再举行|另行通知|待定|不用再交|无需提交|不用报名|延后待定)")
    private val quotedHeader = Regex("""^(?:\[?\d{1,2}:\d{2}\]?\s*|[^：:\n]{1,16}[:：]\s*\d{1,2}:\d{2}\s*)$""")
    private val exactLocation = Regex("""(?:考试地点|考场|地点|教室)\s*(?:[:：是为在]\s*)?([^，。；;！!\n]{2,36})""")
    private val lateClause = Regex(".*(?:截止|DDL|ddl|之前|前(?:交|报|发|填|上传|提交|完成|报名)|交(?:表|材料|实验|报告)|于.{1,25}前).*")
    private val testClause = Regex(".*(?:考试|期末考|期中考|补考|随堂(?:测|考)|考场|测验|周[一二三四五六日天末]考).*")

    fun extractAll(
        rawText: String,
        termStart: LocalDate,
        knownCourses: List<String> = emptyList(),
        now: ZonedDateTime = ZonedDateTime.now(CampusZone),
    ): List<ExtractedNoticeDraft> {
        val normalized = normalize(rawText)
        val lines = normalized.split(Regex("[\\n。；;！!]+")).map { it.trim() }.filter {
            it.isNotBlank() && !acknowledgement.matches(it) && !quotedHeader.matches(it)
        }
        if (lines.none { actionSignal.containsMatchIn(it) }) return emptyList()
        if (lines.any { cancelled.containsMatchIn(it) } && lines.none { postponed.containsMatchIn(it) }) {
            return emptyList()
        }
        val correction = lines.indexOfLast { postponed.containsMatchIn(it) }
        if (correction >= 0) return listOf(extract(lines.joinToString("。"), termStart, knownCourses, now))
        val examLines = lines.filter { testClause.matches(it) }
        val actionLines = lines.filter { lateClause.matches(it) && !testClause.matches(it) }
        val examDue = examLines.firstOrNull { extract(it, termStart, knownCourses, now).deadlineMillis != null }
        val actionable = actionLines.filter { extract(it, termStart, knownCourses, now).deadlineMillis != null }
        if ((examDue != null && actionable.isNotEmpty()) || actionable.size > 1) {
            val independent = actionable + if (examDue == null) emptyList() else examLines
            val candidates = actionable.map { line ->
                val draft = extract(line, termStart, knownCourses, now)
                val topic = lines.firstOrNull { it !in independent && aboutNoticeRegex.containsMatchIn(it) }
                if (topic == null || draft.title.contains("报名")) draft else draft.copy(
                    title = (extractTitle(topic, draft.category, "", "") + " · " + draft.title).take(48),
                )
            }
            val exam = examDue?.let { extract(examLines.joinToString("。"), termStart, knownCourses, now) }
            return (candidates + listOfNotNull(exam)).distinctBy { Triple(it.title, it.category, it.deadlineMillis) }
        }
        val result = extract(lines.joinToString("。"), termStart, knownCourses, now)
        return listOfNotNull(result.takeIf { it.title.isNotBlank() })
    }

    private fun normalize(rawText: String): String = rawText.take(12_000)
        .replace("\r\n", "\n")
        .map { if (it in '０'..'９') '0' + (it - '０') else it }
        .joinToString("").trim()

    fun extract(
        rawText: String,
        termStart: LocalDate,
        knownCourses: List<String> = emptyList(),
        now: ZonedDateTime = ZonedDateTime.now(CampusZone),
    ): ExtractedNoticeDraft {
        val cleaned = normalize(rawText)
        if (cleaned.isBlank()) {
            return ExtractedNoticeDraft(
                title = "",
                detail = "",
                category = TodoCategory.TODO,
                deadlineMillis = null,
                matchedTimePhrase = "",
                suggestedLeadMinutes = 60,
            )
        }

        val category = detectCategory(cleaned)
        val matchedCourse = knownCourses
            .filter { it.length >= 2 && cleaned.contains(it) }
            .maxByOrNull { it.length }
            .orEmpty()

        val timeMatch = extractTime(cleaned, termStart, category, now)
        val title = extractTitle(cleaned, category, matchedCourse, timeMatch?.matchedPhrase.orEmpty())
        val detail = extractDetail(cleaned, title)

        val suggestedLead = when (category) {
            TodoCategory.EXAM -> 7 * 1440 // 考试默认提前 7 天开启备考提醒
            TodoCategory.ACTIVITY -> {
                val diffHours = timeMatch?.millis?.let { (it - now.toInstant().toEpochMilli()) / 3_600_000L } ?: 24L
                when {
                    diffHours <= 4L -> 30
                    diffHours <= 30L -> 120
                    else -> 1440
                }
            }
            TodoCategory.TODO -> 60
        }

        return ExtractedNoticeDraft(
            title = title,
            detail = detail,
            category = category,
            deadlineMillis = timeMatch?.millis,
            matchedTimePhrase = timeMatch?.matchedPhrase.orEmpty(),
            examWeek = timeMatch?.examWeek,
            examDayOfWeek = timeMatch?.examDayOfWeek,
            suggestedLeadMinutes = suggestedLead,
            courseName = matchedCourse,
            location = exactLocation.find(cleaned)?.groupValues?.get(1)?.trim().orEmpty(),
            needsDateConfirmation = timeMatch?.needsDateConfirmation ?: true,
            needsTimeConfirmation = timeMatch?.needsTimeConfirmation ?: true,
        )
    }

    private fun detectCategory(text: String): TodoCategory {
        val examKeywords = Regex("""期末考|期中考|随堂测|随堂考|机考|补考|缓考|闭卷|开卷|备考|周末考|周[一二三四五六日天]考|考试时间|考试地点|考场|考试|测验""")
        val hasTeachingWeekExam = teachingWeekRegex.containsMatchIn(text) && text.contains("考")
        if (examKeywords.containsMatchIn(text) || hasTeachingWeekExam) {
            return TodoCategory.EXAM
        }
        val activityKeywords = Regex("""报名|竞赛|比赛|挑战杯|创新创业|志愿|综测|奖学金|助学金|团日|青年大学习|活动|讲座|收集|汇总表|申报|截止|DDL|ddl|材料|表格|问卷""")
        if (activityKeywords.containsMatchIn(text)) {
            return TodoCategory.ACTIVITY
        }
        return TodoCategory.TODO
    }

    private data class TimeParseResult(
        val millis: Long,
        val matchedPhrase: String,
        val examWeek: Int? = null,
        val examDayOfWeek: Int? = null,
        val needsDateConfirmation: Boolean,
        val needsTimeConfirmation: Boolean,
    )

    private fun extractTime(
        text: String,
        termStart: LocalDate,
        category: TodoCategory,
        now: ZonedDateTime,
    ): TimeParseResult? {
        val today = now.toLocalDate()

        // 优先拆分含「截止 / 前 / 考试时间 / 时间」的关键句，提高多日期通知里的命中准确度
        val clauses = text.split(Regex("""[\n。；;！!]""")).map { it.trim() }.filter { it.isNotEmpty() }
        val prioritized = clauses.filterNot { quotedHeader.matches(it) }.sortedByDescending { clause ->
            var score = 0
            if (postponed.containsMatchIn(clause)) score += 100
            if (category == TodoCategory.EXAM && testClause.matches(clause)) score += 20
            if (actionSignal.containsMatchIn(clause)) score += 4
            if (Regex("截止|之前|前交|前发|前填|前提交|前完成|前报|逾期|DDL|ddl|考试时间").containsMatchIn(clause)) score += 10
            if (Regex("时间[:：]|定于|将于|考").containsMatchIn(clause)) score += 5
            score
        }

        for (clause in prioritized) {
            val correction = postponed.findAll(clause).lastOrNull()
            val parts = clause.split(Regex("[，,]")).map(String::trim)
            val joinedEnds = if (parts.size > 1) parts.zipWithNext { left, right ->
                if (!lateClause.matches(left) && lateClause.matches(right) && !hasDate(right)) "$left $right" else ""
            }.filter(String::isNotEmpty) else emptyList()
            val relevant = parts.sortedByDescending { part ->
                (if (lateClause.matches(part)) 8 else 0) +
                    (if (actionSignal.containsMatchIn(part)) 4 else 0) +
                    (if (hasDate(part)) 2 else 0)
            }
            val candidates = if (correction != null) {
                listOf(clause.substring(correction.range.last + 1))
            } else {
                val dated = relevant.filter(::hasDate)
                (dated.filter { timeOfDayRegex.containsMatchIn(it) && actionSignal.containsMatchIn(it) } +
                    joinedEnds + dated + clause).distinct()
            }
            for (candidate in candidates) {
                parseClauseTime(candidate, termStart, category, today)?.let { return it }
            }
        }
        return null
    }

    private fun hasDate(text: String): Boolean =
        listOf(explicitYmdRegex, explicitMdChineseRegex, explicitMdDotSlashRegex, teachingWeekRegex, relativeDayRegex)
            .any { it.containsMatchIn(text) }

    private fun parseClauseTime(
        clause: String,
        termStart: LocalDate,
        category: TodoCategory,
        today: LocalDate,
    ): TimeParseResult? {
        var resolvedDate: LocalDate? = null
        var datePhrase = ""
        var examWeek: Int? = null
        var examDow: Int? = null
        var uncertainDate = false

        // 1) 显式年月日
        explicitYmdRegex.find(clause)?.let { m ->
            val y = m.groupValues[1].toIntOrNull()
            val mo = m.groupValues[2].toIntOrNull()
            val d = m.groupValues[3].toIntOrNull()
            if (y != null && mo != null && d != null) {
                resolvedDate = runCatching { LocalDate.of(y, mo, d) }.getOrNull()
                datePhrase = m.value.trim()
            }
        }

        // 2) 显式月日（中文「11月28日」或「11.28」）
        if (resolvedDate == null) {
            val mdMatch = explicitMdChineseRegex.find(clause) ?: explicitMdDotSlashRegex.find(clause)
            if (mdMatch != null) {
                val mo = mdMatch.groupValues[1].toIntOrNull()
                val d = mdMatch.groupValues[2].toIntOrNull()
                if (mo != null && d != null) {
                    var candidate = runCatching { LocalDate.of(today.year, mo, d) }.getOrNull()
                    if (candidate != null && candidate.isBefore(today.minusDays(90))) {
                        candidate = candidate.plusYears(1)
                    }
                    resolvedDate = candidate
                    datePhrase = mdMatch.value.trim()
                }
            }
        }

        // 3) 教学周表达（「第14周周末」「第15周周三」）
        if (resolvedDate == null) {
            teachingWeekRegex.find(clause)?.let { m ->
                val w = parseChineseOrArabicInt(m.groupValues[1])
                if (w != null && w in 1..30) {
                    val dayRaw = m.groupValues[2]
                    uncertainDate = dayRaw.isBlank() || dayRaw == "周末"
                    val dow = when {
                        dayRaw.contains("周末") -> 6 // 周末默认定位到周六
                        dayRaw.isNotBlank() -> parseWeekdayChar(dayRaw.last())
                        else -> 6 // 只写「第14周考」默认落在该周周六提醒
                    }
                    examWeek = w
                    examDow = dow
                    resolvedDate = CampusTodo.dateForTeachingWeek(termStart, w, dow)
                    datePhrase = m.value.trim()
                }
            }
        }

        // 4) 相对日期（「今晚」「明天」「本周五」「下周三」）
        if (resolvedDate == null) {
            relativeDayRegex.find(clause)?.let { m ->
                val token = m.groupValues[1].replace(" ", "")
                uncertainDate = token.contains("周末")
                resolvedDate = when {
                    token in listOf("今天", "今日", "今晚", "今早") -> today
                    token in listOf("明天", "明日", "明早", "明晚") -> today.plusDays(1)
                    token == "后天" -> today.plusDays(2)
                    token == "大后天" -> today.plusDays(3)
                    token == "周末" || token == "本周周末" || token == "这周周末" -> {
                        val delta = (6 - today.dayOfWeek.value + 7) % 7
                        today.plusDays(delta.toLong())
                    }
                    token == "下周周末" -> {
                        val delta = (6 - today.dayOfWeek.value + 7) % 7
                        today.plusDays(delta.toLong() + 7L)
                    }
                    token.startsWith("本周") || token.startsWith("这周") ->
                        today.minusDays((today.dayOfWeek.value - 1).toLong())
                            .plusDays((parseWeekdayChar(token.last()) - 1).toLong())
                    token.startsWith("下周") -> {
                        val target = parseWeekdayChar(token.last())
                        val currentMonday = today.minusDays((today.dayOfWeek.value - 1).toLong())
                        currentMonday.plusWeeks(1).plusDays((target - 1).toLong())
                    }
                    else -> {
                        val target = parseWeekdayChar(token.last())
                        val delta = (target - today.dayOfWeek.value + 7) % 7
                        today.plusDays(delta.toLong())
                    }
                }
                datePhrase = m.value.trim()
            }
        }

        // 5) 时刻提取（若只有「20:00前交」但没写日期，默认今天）
        val searchTail = if (datePhrase.isNotEmpty()) {
            val idx = clause.indexOf(datePhrase)
            if (idx >= 0) clause.substring(idx) else clause
        } else {
            clause
        }
        val clockEvidence = timeOfDayRegex.find(searchTail) ?: timeOfDayRegex.find(clause)
        val (hour, minute, timePhrase) = parseHourMinute(searchTail, clause, category)
        val clockValue = clockEvidence?.groupValues?.get(2)?.let(::parseChineseOrArabicInt)
        val ambiguousClock = clockEvidence == null || clockValue == null ||
            (clockValue in 1..12 && clockEvidence.groupValues[1].isBlank() &&
                !clockEvidence.value.trim().startsWith("0"))

        if (resolvedDate == null) {
            // 仅当明确带有时刻 + 截止/提交语义时，才把无日期时刻默认成今天
            val hasExplicitClock = timePhrase.isNotBlank() &&
                Regex("前|截止|交|发|填|报|签").containsMatchIn(clause)
            if (!hasExplicitClock) return null
            resolvedDate = today
            uncertainDate = true
        }

        val date = resolvedDate ?: return null
        val millis = CampusTodo.millisOf(date, hour, minute)
        val combinedPhrase = when {
            datePhrase.isBlank() || timePhrase.startsWith(datePhrase) -> timePhrase
            timePhrase.isBlank() || datePhrase.endsWith(timePhrase) -> datePhrase
            else -> "$datePhrase $timePhrase"
        }

        return TimeParseResult(
            millis = millis,
            matchedPhrase = combinedPhrase,
            examWeek = examWeek,
            examDayOfWeek = examDow,
            needsDateConfirmation = uncertainDate,
            needsTimeConfirmation = ambiguousClock,
        )
    }

    private fun parseHourMinute(
        tail: String,
        fullClause: String,
        category: TodoCategory,
    ): Triple<Int, Int, String> {
        val m = timeOfDayRegex.find(tail) ?: timeOfDayRegex.find(fullClause)
        if (m != null) {
            val meridiem = m.groupValues[1]
            val rawHour = parseChineseOrArabicInt(m.groupValues[2])
            if (rawHour != null && rawHour in 0..24) {
                val colonMin = m.groupValues[3].toIntOrNull()
                val isHalf = m.groupValues[4].isNotEmpty()
                val chineseMin = m.groupValues[5].toIntOrNull()
                var minute = colonMin ?: if (isHalf) 30 else (chineseMin ?: 0)
                var hour = rawHour
                if (hour == 24) {
                    hour = 23
                    minute = 59
                } else if (hour in 1..11 && meridiem in listOf("下午", "傍晚", "晚上", "今晚", "明晚", "晚")) {
                    hour += 12
                } else if (hour == 12 && meridiem == "凌晨") {
                    hour = 0
                }
                return Triple(hour.coerceIn(0, 23), minute.coerceIn(0, 59), m.value.trim())
            }
        }

        val bucket = periodBucketRegex.find(tail)?.groupValues?.getOrNull(1)
            ?: periodBucketRegex.find(fullClause)?.groupValues?.getOrNull(1)
        if (bucket != null) {
            return when (bucket) {
                "早上", "上午" -> Triple(9, 0, bucket)
                "中午" -> Triple(12, 0, bucket)
                "下午" -> Triple(17, 0, bucket)
                else -> Triple(20, 0, bucket)
            }
        }

        // 未注明具体几点：考试默认早上 09:00，活动/待办截止默认晚上 20:00
        return if (category == TodoCategory.EXAM) Triple(9, 0, "") else Triple(20, 0, "")
    }

    private fun extractTitle(
        text: String,
        category: TodoCategory,
        matchedCourse: String,
        matchedTimePhrase: String,
    ): String {
        // 1) 考试类别优先拼出「科目 + 考试」
        if (category == TodoCategory.EXAM) {
            if (matchedCourse.isNotBlank()) {
                return "${matchedCourse}考试"
            }
            examCourseRegex.find(text)?.groupValues?.getOrNull(1)?.trim()?.let { rawCourse ->
                val clean = rawCourse.trim('，', '。', '！', '!', ' ')
                    .removeSuffix("考试")
                if (clean.length in 2..16 && clean !in listOf("试通知", "试安排", "试时间")) {
                    return "${clean}考试"
                }
            }
        }

        // 2) 「关于...的通知」直接拿主题
        aboutNoticeRegex.find(text)?.groupValues?.getOrNull(1)?.trim()?.let { topic ->
            if (topic.length in 3..26) return topic
        }

        // 3) 书名号/方括号主题 + 动作补充（排除【通知】【重要通知】这类纯标签）
        val bracketTopic = bookTitleRegex.findAll(text)
            .map { it.groupValues[1].trim() }
            .firstOrNull {
                it.length >= 3 && !Regex("^(?:全体|重要|紧急|班级|团支书|班长)?(?:通知|提示|公告|提醒)$").matches(it)
            }
        val actionPhrase = actionClauseRegex.find(text)?.groupValues?.getOrNull(1)?.trim()

        if (bracketTopic != null && actionPhrase != null && !actionPhrase.contains(bracketTopic)) {
            val combined = "$bracketTopic · ${cleanAction(actionPhrase)}"
            if (combined.length <= 28) return combined
        }
        if (actionPhrase != null) {
            val cleanedAction = cleanAction(actionPhrase)
            if (cleanedAction.length >= 4) {
                return if (matchedCourse.isNotBlank() && !cleanedAction.contains(matchedCourse)) {
                    "$matchedCourse：$cleanedAction".take(28)
                } else {
                    cleanedAction.take(28)
                }
            }
        }
        actionObject.find(text)?.value?.let { action ->
            val clean = cleanAction(action.substringBefore("，").substringBefore("截止").substringBefore("改到"))
            if (clean.length >= 4) return clean.take(28)
        }
        if (bracketTopic != null) return bracketTopic.take(28)

        // 4) 兜底：取清洗掉噪音前缀和时间词后的第一句有效短语
        val lines = text.lines()
            .map { stripLeadingNoise(it.trim()) }
            .filter { it.isNotBlank() && !noiseSentences.matches(it) }
        val firstLine = lines.firstOrNull().orEmpty()
        val firstClause = firstLine.split(Regex("""[，。；;！!]"""))
            .map { stripLeadingNoise(it.trim()) }
            .firstOrNull { candidate ->
                candidate.length >= 3 && candidate != matchedTimePhrase
            }
            ?: firstLine
        val withoutTime = if (matchedTimePhrase.isNotBlank()) {
            firstClause.replace(matchedTimePhrase, "").replace(Regex("""^(?:于|在|请于|请在|截止时间[:：]?)"""), "").trim()
        } else {
            firstClause
        }
        return withoutTime.ifBlank { firstLine }.take(28)
    }

    private fun cleanAction(raw: String): String =
        raw.replace(Regex("""(?:哈|呀|哦|啦|吧|呢|谢谢|逾期不候)+$"""), "")
            .trim('，', '。', '！', '!', ' ', '：', ':')

    private fun stripLeadingNoise(input: String): String {
        var cur = input
        for (regex in noisePrefixes) {
            cur = cur.replaceFirst(regex, "")
        }
        return cur.trim()
    }

    private fun extractDetail(text: String, title: String): String {
        val extras = mutableListOf<String>()
        placeOrChannelRegex.findAll(text).forEach { m ->
            val v = m.value.trim().trim('，', '。', '；')
            if (v.isNotBlank() && v !in extras) extras += v
        }
        val compact = text.lines()
            .map { stripLeadingNoise(it.trim()) }
            .filter { it.isNotBlank() && !noiseSentences.matches(it) }
            .joinToString(" ")
        val summary = if (extras.isNotEmpty()) {
            extras.take(2).joinToString(" · ")
        } else if (compact.length > title.length + 6) {
            compact.take(min(90, compact.length))
        } else {
            ""
        }
        return if (summary == title) "" else summary
    }

    private fun parseWeekdayChar(ch: Char): Int = when (ch) {
        '一' -> 1
        '二' -> 2
        '三' -> 3
        '四' -> 4
        '五' -> 5
        '六' -> 6
        else -> 7
    }

    internal fun parseChineseOrArabicInt(raw: String): Int? {
        val s = raw.trim()
        s.toIntOrNull()?.let { return it }
        if (s == "两") return 2
        val map = mapOf(
            '零' to 0, '一' to 1, '二' to 2, '两' to 2, '三' to 3, '四' to 4,
            '五' to 5, '六' to 6, '七' to 7, '八' to 8, '九' to 9,
        )
        if (s == "十") return 10
        if ('十' in s) {
            val parts = s.split('十')
            val tens = if (parts[0].isEmpty()) 1 else map[parts[0].first()] ?: return null
            val ones = if (parts.getOrNull(1).isNullOrEmpty()) 0 else map[parts[1].first()] ?: return null
            return tens * 10 + ones
        }
        if (s.length == 1) return map[s[0]]
        return null
    }
}
