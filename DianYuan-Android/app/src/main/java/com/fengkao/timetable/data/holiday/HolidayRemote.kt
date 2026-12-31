package com.fengkao.timetable.data.holiday

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.time.Duration
import java.time.LocalDate

/**
 * 假期数据在线更新。
 *
 * 数据源：开源项目 NateScarlet/holiday-cn，内容直接取自国务院办公厅节假日通知，
 * 每年一个 JSON，格式为 `{ "year": 2027, "days": [{ "name": "元旦", "date": "2027-01-01", "isOffDay": true }] }`。
 * 拉到后合并成 [HolidayRange] 并缓存到本地；拉取失败继续用内置数据，不会让页面变空。
 */
object HolidayRemote {

    private const val BASE = "https://raw.githubusercontent.com/NateScarlet/holiday-cn/master/"
    private const val CACHE_FILE = "holiday_remote.json"

    /** 缓存有效期：7 天。假期安排一年只变几次，无需频繁请求 */
    private const val MAX_AGE_MS = 7L * 24 * 3600 * 1000

    private val client = OkHttpClient.Builder()
        .connectTimeout(Duration.ofSeconds(8))
        .readTimeout(Duration.ofSeconds(12))
        .callTimeout(Duration.ofSeconds(20))
        .build()

    // 国内直连 raw.githubusercontent 常被拦，先走可用加速代理
    private val proxies = listOf(
        "https://gh-proxy.com/",
        "https://ghproxy.net/",
        "https://gh-proxy.org/",
    )

    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    data class RemoteYear(val year: Int = 0, val days: List<RemoteDay> = emptyList())

    @Serializable
    data class RemoteDay(val name: String = "", val date: String = "", val isOffDay: Boolean = false)

    @Serializable
    data class Cache(val savedAt: Long = 0L, val years: List<RemoteYear> = emptyList())

    /**
     * 启动或手动刷新时调用。
     *
     * @param force true 表示忽略 7 天缓存，立即联网
     * @return 是否有可用的在线数据
     */
    fun ensureFresh(context: Context, force: Boolean = false): Boolean {
        val file = File(context.filesDir, CACHE_FILE)
        val cached = runCatching {
            if (file.exists()) json.decodeFromString<Cache>(file.readText()) else null
        }.getOrNull()

        if (!force && cached != null && System.currentTimeMillis() - cached.savedAt < MAX_AGE_MS) {
            apply(cached)
            return true
        }

        val thisYear = LocalDate.now().year
        val fetched = buildList {
            // 跨年前后都需要：上一年用于查跨年假期，下一年提前拿到新安排
            listOf(thisYear - 1, thisYear, thisYear + 1).forEach { year ->
                fetchYear(year)?.let { add(it) }
            }
        }
        if (fetched.isNotEmpty()) {
            val fresh = Cache(System.currentTimeMillis(), fetched)
            runCatching { file.writeText(json.encodeToString(Cache.serializer(), fresh)) }
            apply(fresh)
            return true
        }
        // 网络失败：退回未过期缓存
        if (cached != null) {
            apply(cached)
            return true
        }
        return false
    }

    private fun apply(cache: Cache) {
        val ranges = toRanges(cache.years)
        if (ranges.isNotEmpty()) HolidayData.applyRemote(ranges, cache.savedAt)
    }

    private fun fetchYear(year: Int): RemoteYear? {
        val direct = BASE + "$year.json"
        val urls = proxies.map { it + direct } + direct
        for (url in urls) {
            val body = runCatching {
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "DianYuan-Android")
                    .build()
                client.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) null else resp.body?.string()
                }
            }.getOrNull() ?: continue
            val parsed = runCatching { json.decodeFromString<RemoteYear>(body) }.getOrNull() ?: continue
            if (parsed.days.isNotEmpty()) return parsed
        }
        return null
    }

    /** 把逐日记录合并成连续假期段，并把同名的调休上班日挂到对应假期上 */
    fun toRanges(years: List<RemoteYear>): List<HolidayRange> {
        val result = mutableListOf<HolidayRange>()
        years.forEach { year ->
            val days = year.days
                .mapNotNull { day ->
                    runCatching { LocalDate.parse(day.date) to day }.getOrNull()
                }
                .sortedBy { it.first }
            val workdays = days.filter { !it.second.isOffDay }.map { it.first }
            var index = 0
            while (index < days.size) {
                val (start, info) = days[index]
                if (!info.isOffDay) {
                    index++
                    continue
                }
                var end = start
                var next = index + 1
                while (next < days.size &&
                    days[next].second.isOffDay &&
                    days[next].second.name == info.name &&
                    days[next].first == end.plusDays(1)
                ) {
                    end = days[next].first
                    next++
                }
                // 同节日的调休上班日归入本段，供「班」角标使用
                val own = workdays.filter { day ->
                    day.isAfter(start.minusDays(20)) && day.isBefore(end.plusDays(20))
                }
                result += HolidayRange(info.name, start, end, own)
                index = next
            }
        }
        return result
    }
}
