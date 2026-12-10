package com.fengkao.timetable.data.local

import com.fengkao.timetable.data.TermCalculator
import com.fengkao.timetable.data.TermSpec
import com.fengkao.timetable.data.model.CachedSchedule
import com.fengkao.timetable.data.model.CourseBlock
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Base64
import java.util.zip.GZIPInputStream
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 课表分享数据（标准 JSON 格式）。
 *
 * 统一使用可读字段名，方便跨设备、跨系统解析；旧版「电院口令 / .ddkb」仍可导入，
 * 但新导出的内容一律为 JSON 文件。
 */
@Serializable
internal data class SharedSchedule(
    val format: String = FORMAT,
    val version: Int = 1,
    val monday: String,
    val courses: List<SharedCourse>,
) {
    val mondayDate: LocalDate get() = LocalDate.parse(monday)

    fun suggestedTerm(): TermSpec = ((mondayDate.year - 1)..mondayDate.year).flatMap { year ->
        (1..3).map { TermSpec(year, it) }
    }.minBy { kotlin.math.abs(TermCalculator.defaultTermStart(it.xnm, it.term).toEpochDay() - mondayDate.toEpochDay()) }

    fun courses(): List<CourseBlock> = courses.map { course ->
        CourseBlock(course.name, course.place, course.teacher, course.campus,
            course.dayOfWeek, course.startPeriod, course.endPeriod,
            course.weeks, course.weeks.joinToString(",") + "周")
    }

    companion object {
        const val FORMAT = "gxdlxy-timetable-share"
        const val VERSION = 1
    }
}

@Serializable
internal data class SharedCourse(
    val name: String,
    val dayOfWeek: Int,
    val startPeriod: Int,
    val endPeriod: Int,
    val weeks: List<Int>,
    val place: String = "",
    val teacher: String = "",
    val campus: String = "",
)

internal object ScheduleShareCodec {
    /** 旧版口令前缀，仅用于兼容导入，不再导出。 */
    private const val Prefix = "电院口令 DDKB1:"
    private const val LegacyPrefix = "东电课表口令 DDKB1:"
    private const val PreviousPrefix = "Lianx校园口令 DDKB1:"
    private const val MaxInput = 400_000
    private const val MaxJson = 256_000
    private val json = Json { ignoreUnknownKeys = true }
    private val pretty = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    fun from(monday: LocalDate, courses: List<CourseBlock>) = SharedSchedule(
        monday = monday.toString(),
        courses = courses.map {
            SharedCourse(it.name, it.dayOfWeek, it.startPeriod, it.endPeriod,
                it.weeks.distinct().sorted(), it.place, it.teacher, it.campus)
        }.distinct(),
    ).also(::validate)

    /** 导出为标准 JSON 文本（UTF-8，可直接保存为 .json 文件）。 */
    fun encode(data: SharedSchedule): String {
        validate(data)
        return pretty.encodeToString(SharedSchedule.serializer(), data).also {
            require(it.toByteArray().size <= MaxJson)
        }
    }

    fun decode(input: String): SharedSchedule {
        val text = input.trim().removePrefix("\uFEFF")
        require(text.isNotEmpty() && text.length <= MaxInput)
        if (text.startsWith(Prefix) || text.startsWith(LegacyPrefix) ||
            text.startsWith(PreviousPrefix) || text.startsWith("DDKB1:")
        ) {
            return decodeLegacyToken(text).also(::validate)
        }
        require(text.startsWith("{")) { "不是课表 JSON" }
        require(text.toByteArray().size <= MaxJson) { "课表 JSON 超过大小限制" }
        return json.decodeFromString(SharedSchedule.serializer(), text).also {
            require(it.format == SharedSchedule.FORMAT) { "不是电院课表分享文件" }
            require(it.version == SharedSchedule.VERSION) { "不支持的课表版本" }
            validate(it)
        }
    }

    fun read(stream: InputStream): SharedSchedule =
        decode(readBounded(stream, MaxInput).toString(Charsets.UTF_8).removePrefix("\uFEFF"))

    /** 兼容旧版 GZIP + Base64 口令；仅导入使用。 */
    private fun decodeLegacyToken(text: String): SharedSchedule {
        val encoded = text.substringAfter("DDKB1:").filterNot(Char::isWhitespace)
        val zipped = Base64.getUrlDecoder().decode(encoded)
        val raw = GZIPInputStream(zipped.inputStream()).use { readBounded(it, MaxJson) }
        val legacy = json.decodeFromString(LegacySharedSchedule.serializer(), raw.toString(Charsets.UTF_8))
        return SharedSchedule(
            monday = legacy.m,
            courses = legacy.c.map {
                SharedCourse(it.n, it.d, it.s, it.e, it.w, it.r, it.t, it.a)
            },
        ).also(::validate)
    }

    private fun readBounded(stream: InputStream, limit: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val n = stream.read(buffer)
            if (n == -1) return out.toByteArray()
            require(out.size() + n <= limit) { "课表内容超过大小限制" }
            out.write(buffer, 0, n)
        }
    }

    private fun validate(data: SharedSchedule) {
        val monday = data.mondayDate
        require(monday.year in 2000..2100 && monday.dayOfWeek == DayOfWeek.MONDAY)
        require(data.courses.size in 1..400)
        require(data.courses.all {
            it.name.isNotBlank() && listOf(it.name, it.place, it.teacher, it.campus).all { value ->
                value.length <= 160 && value.none(Char::isISOControl)
            } && it.dayOfWeek in 1..7 && it.startPeriod in 1..20 && it.endPeriod in it.startPeriod..20 &&
                it.weeks.size in 1..40 && it.weeks.all { week -> week in 1..40 }
        })
    }

    /** 旧版口令 JSON（短字段名），只用于读取历史分享内容。 */
    @Serializable
    private data class LegacySharedSchedule(val m: String, val c: List<LegacyCourse>)

    @Serializable
    private data class LegacyCourse(
        val n: String, val d: Int, val s: Int, val e: Int, val w: List<Int>,
        val r: String = "", val t: String = "", val a: String = "",
    )
}

internal fun SharedSchedule.toLocalSchedule(term: TermSpec, previous: CachedSchedule?): CachedSchedule {
    val oldBySlot = previous?.courses.orEmpty().associateBy {
        listOf(it.name, it.dayOfWeek, it.startPeriod, it.endPeriod, it.teacher, it.place)
    }
    val incoming = courses().distinct().map { course ->
        val old = oldBySlot[listOf(course.name, course.dayOfWeek, course.startPeriod, course.endPeriod, course.teacher, course.place)]
        course.copy(className = old?.className.orEmpty())
    }
    return (previous ?: CachedSchedule(xnm = term.xnm, term = term.term)).copy(
        courses = incoming, firstWeekMonday = mondayDate.toEpochDay(),
        importedWeekCount = incoming.maxOf { it.weeks.max() },
    )
}
