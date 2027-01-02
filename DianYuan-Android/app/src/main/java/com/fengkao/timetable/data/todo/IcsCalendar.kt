package com.fengkao.timetable.data.todo

import com.fengkao.timetable.data.CampusZone
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.TemporalAdjusters

/**
 * 极简 ICS（iCalendar）解析器：只取 VEVENT 事件。
 * 支持 DTSTART/DTEND（DATE、浮动时间、UTC、TZID）、SUMMARY/LOCATION/DESCRIPTION，
 * 以及常见 RRULE（DAILY / WEEKLY + INTERVAL/COUNT/UNTIL/BYDAY）。
 */
object IcsCalendar {

    /** 一条重复规则的已解析结果；untilMillis / count 为空表示无该限制。 */
    data class IcsRrule(
        val freq: String,
        val interval: Int,
        val count: Int?,
        val untilMillis: Long?,
        val byDay: List<Int>, // 1=周一..7=周日
    )

    data class IcsEvent(
        val title: String,
        val location: String,
        val description: String,
        val startMillis: Long,
        val endMillis: Long,
        val allDay: Boolean,
        val rrule: IcsRrule?,
    ) {
        /** 预览用重复说明；无规则返回 null。 */
        fun recurrenceLabel(): String? {
            val r = rrule ?: return null
            return when (r.freq) {
                "WEEKLY" -> if (r.interval <= 1) "每周重复" else "每 ${r.interval} 周重复"
                "DAILY" -> if (r.interval <= 1) "每天重复" else "每 ${r.interval} 天重复"
                "MONTHLY" -> "按月重复（暂只导入首次）"
                else -> "重复规则暂不支持（只导入首次）"
            }
        }

        /**
         * 展开重复：只保留「今天起 horizonDays 天内」的场次，单事件最多 maxCount 条。
         * 返回 (开始, 结束) 毫秒对；一次性事件返回自身一条。
         */
        fun expandOccurrences(
            today: LocalDate,
            horizonDays: Int = 180,
            maxCount: Int = 60,
        ): List<Pair<Long, Long>> {
            val r = rrule ?: return listOf(startMillis to endMillis)
            if (r.freq !in setOf("DAILY", "WEEKLY")) return listOf(startMillis to endMillis)

            val todayStart = today.atStartOfDay(CampusZone).toInstant().toEpochMilli()
            val horizonEnd = today.plusDays(horizonDays.toLong())
                .atStartOfDay(CampusZone).toInstant().toEpochMilli()
            val startZdt = Instant.ofEpochMilli(startMillis).atZone(CampusZone)
            val startDate = startZdt.toLocalDate()
            val startTime = startZdt.toLocalTime()
            val duration = (endMillis - startMillis).coerceAtLeast(0L)

            val out = mutableListOf<Pair<Long, Long>>()
            var produced = 0 // 含过去的场次，COUNT 按全部场次计
            var guard = 0

            fun emit(occStart: Long, occEnd: Long) {
                produced++
                if (occStart >= todayStart) {
                    out += occStart to occEnd
                }
            }

            when (r.freq) {
                "WEEKLY" -> {
                    val days = (r.byDay.ifEmpty { listOf(startZdt.dayOfWeek.value) }).sorted()
                    var week = startDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                    while (guard++ < 2000) {
                        for (d in days) {
                            val date = week.plusDays((d - 1).toLong())
                            val occStart = LocalDateTime.of(date, startTime)
                                .atZone(CampusZone).toInstant().toEpochMilli()
                            if (occStart < startMillis) continue // 首周早于 DTSTART 的日子不算场次
                            if (occStart > horizonEnd || (r.untilMillis != null && occStart > r.untilMillis)) return out
                            emit(occStart, occStart + duration)
                            if (r.count != null && produced >= r.count) return out
                            if (out.size >= maxCount) return out
                        }
                        week = week.plusWeeks(r.interval.toLong())
                    }
                }

                "DAILY" -> {
                    var date = startDate
                    while (guard++ < 2000) {
                        val occStart = LocalDateTime.of(date, startTime)
                            .atZone(CampusZone).toInstant().toEpochMilli()
                        if (occStart > horizonEnd || (r.untilMillis != null && occStart > r.untilMillis)) return out
                        // BYDAY 对 DAILY 起过滤作用，被过滤的日子不计入场次
                        if (r.byDay.isEmpty() || date.dayOfWeek.value in r.byDay) {
                            emit(occStart, occStart + duration)
                            if (r.count != null && produced >= r.count) return out
                            if (out.size >= maxCount) return out
                        }
                        date = date.plusDays(r.interval.toLong())
                    }
                }
            }
            return out
        }
    }

    /** ICS 文件读取上限：2 MB，超过直接拒绝，避免超大文件或误选文件导致内存峰值 / OOM */
    const val MAX_FILE_BYTES = 2 * 1024 * 1024
    const val TOO_LARGE_MESSAGE = "文件过大，请精简后重试"

    /** 带上限的文本读取：不信 metadata，按实际字节计数保护。 */
    fun readBoundedText(stream: java.io.InputStream, maxBytes: Int = MAX_FILE_BYTES): String {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8_192)
        while (true) {
            val n = stream.read(buffer)
            if (n < 0) break
            require(out.size() + n <= maxBytes) { TOO_LARGE_MESSAGE }
            out.write(buffer, 0, n)
        }
        return out.toString(Charsets.UTF_8.name()).removePrefix("\uFEFF")
    }

    private val dateOnly = Regex("^\\d{8}$")
    private val dateTimeUtc = Regex("^\\d{8}T\\d{6}$")

    /** 解析整个 ICS 文本，返回 VEVENT 列表（无标题事件命名为「未命名日程」）。 */
    fun parse(text: String): List<IcsEvent> {
        // RFC 折行：以空格/制表符开头的行是上一行的续行
        val lines = mutableListOf<String>()
        for (raw in text.replace("\r\n", "\n").replace('\r', '\n').split('\n')) {
            when {
                raw.isEmpty() -> {}
                (raw.startsWith(" ") || raw.startsWith("\t")) && lines.isNotEmpty() ->
                    lines[lines.size - 1] += raw.substring(1)
                else -> lines += raw
            }
        }

        val events = mutableListOf<IcsEvent>()
        var inEvent = false
        var title = ""
        var location = ""
        var desc = ""
        var start: Long? = null
        var end: Long? = null
        var allDay = false
        var rrule: IcsRrule? = null

        fun finish() {
            val s = start ?: return
            val e = end
            val endMs = when {
                e != null && e > s -> e
                allDay -> s + 24L * 3_600_000L
                else -> s
            }
            events += IcsEvent(
                title = title.ifBlank { "未命名日程" },
                location = location,
                description = desc,
                startMillis = s,
                endMillis = endMs,
                allDay = allDay,
                rrule = rrule,
            )
        }

        for (line in lines) {
            val colon = line.indexOf(':')
            if (colon <= 0) continue
            val left = line.substring(0, colon)
            val value = line.substring(colon + 1)
            val parts = left.split(';')
            val name = parts[0].uppercase()
            val params = parts.drop(1).mapNotNull { p ->
                val i = p.indexOf('=')
                if (i > 0) p.substring(0, i).uppercase() to p.substring(i + 1) else null
            }.toMap()

            if (!inEvent) {
                if (name == "BEGIN" && value.trim().equals("VEVENT", ignoreCase = true)) {
                    inEvent = true
                    title = ""; location = ""; desc = ""
                    start = null; end = null; allDay = false; rrule = null
                }
                continue
            }
            when {
                name == "END" && value.trim().equals("VEVENT", ignoreCase = true) -> {
                    finish()
                    inEvent = false
                }
                name == "SUMMARY" -> title = decodeText(value)
                name == "LOCATION" -> location = decodeText(value)
                name == "DESCRIPTION" -> desc = decodeText(value)
                name == "DTSTART" -> {
                    start = parseDateTime(value, params)
                    allDay = params["VALUE"] == "DATE" || dateOnly.matches(value.trim())
                }
                name == "DTEND" -> end = parseDateTime(value, params)
                name == "RRULE" -> if (rrule == null) rrule = parseRrule(value)
            }
        }
        return events
    }

    /** ICS 文本转义还原（\n 换行、\, \; 与 \\ 本义）。 */
    private fun decodeText(v: String): String = v
        .replace(Regex("\\\\[nN]"), "\n")
        .replace("\\,", ",")
        .replace("\\;", ";")
        .replace("\\\\", "\\")

    /** 解析 DTSTART/DTEND/UNTIL 一类的时间值，失败返回 null。 */
    private fun parseDateTime(value: String, params: Map<String, String>): Long? {
        val v = value.trim()
        if (params["VALUE"] == "DATE" || dateOnly.matches(v)) {
            val d = parseDateParts(v.substring(0, 4), v.substring(4, 6), v.substring(6, 8)) ?: return null
            return d.atStartOfDay(CampusZone).toInstant().toEpochMilli()
        }
        val isUtc = v.endsWith("Z")
        val body = v.removeSuffix("Z")
        if (!dateTimeUtc.matches(body)) return null
        val date = parseDateParts(body.substring(0, 4), body.substring(4, 6), body.substring(6, 8)) ?: return null
        val time = runCatching {
            LocalTime.of(body.substring(9, 11).toInt(), body.substring(11, 13).toInt(), body.substring(13, 15).toInt())
        }.getOrNull() ?: return null
        val zone: ZoneId = when {
            isUtc -> ZoneOffset.UTC
            else -> params["TZID"]?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: CampusZone
        }
        return LocalDateTime.of(date, time).atZone(zone).toInstant().toEpochMilli()
    }

    private fun parseDateParts(y: String, m: String, d: String): LocalDate? = runCatching {
        LocalDate.of(y.toInt(), m.toInt(), d.toInt())
    }.getOrNull()

    /** 解析 RRULE 值，如 FREQ=WEEKLY;INTERVAL=2;BYDAY=MO,WE;UNTIL=20260630T155959Z;COUNT=10 */
    private fun parseRrule(v: String): IcsRrule? {
        val map = v.split(';').mapNotNull { p ->
            val i = p.indexOf('=')
            if (i > 0) p.substring(0, i).uppercase() to p.substring(i + 1) else null
        }.toMap()
        val freq = map["FREQ"]?.uppercase() ?: return null
        return IcsRrule(
            freq = freq,
            interval = map["INTERVAL"]?.toIntOrNull()?.coerceAtLeast(1) ?: 1,
            count = map["COUNT"]?.toIntOrNull()?.takeIf { it > 0 },
            untilMillis = map["UNTIL"]?.let { parseDateTime(it, emptyMap()) },
            byDay = map["BYDAY"]?.split(',')?.mapNotNull { token ->
                when (token.trim().uppercase().takeLast(2)) {
                    "MO" -> 1; "TU" -> 2; "WE" -> 3; "TH" -> 4
                    "FR" -> 5; "SA" -> 6; "SU" -> 7
                    else -> null
                }
            }.orEmpty(),
        )
    }
}
