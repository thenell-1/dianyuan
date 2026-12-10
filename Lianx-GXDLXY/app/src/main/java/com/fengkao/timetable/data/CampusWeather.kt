package com.fengkao.timetable.data

import android.content.Context
import com.fengkao.timetable.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.time.Duration
import kotlin.math.roundToInt

@Serializable
data class CampusWeather(val degrees: Int, val code: Int, val savedAt: Long) {
    val condition: String get() = when (code) {
        0 -> "晴"
        1, 2 -> "少云"
        3 -> "阴"
        45, 48 -> "雾"
        in 51..57 -> "毛毛雨"
        in 61..67, in 80..82 -> "雨"
        in 71..77, 85, 86 -> "雪"
        in 95..99 -> "雷雨"
        else -> "天气更新中"
    }

    val label: String get() = "南宁市 · $degrees° $condition"

    companion object {
        fun fromOpenMeteo(body: String, now: Long): CampusWeather {
            val current = WeatherJson.decodeFromString<Response>(body).current
            require(current.temperature_2m.isFinite() && current.temperature_2m in -90.0..70.0)
            return CampusWeather(current.temperature_2m.roundToInt(), current.weather_code, now)
        }

        private val WeatherJson = Json { ignoreUnknownKeys = true }
    }

    @Serializable private data class Response(val current: Current)
    @Serializable private data class Current(val temperature_2m: Double, val weather_code: Int)
}

internal class CampusWeatherRepository(context: Context) {
    private val prefs = context.getSharedPreferences("campus_weather", Context.MODE_PRIVATE)
    private val state = MutableStateFlow<CampusWeather?>(null)
    val current = state.asStateFlow()
    private val json = Json
    private val lock = Mutex()
    private val client = OkHttpClient.Builder().callTimeout(Duration.ofSeconds(8)).build()
    private var lastAttempt = 0L

    /**
     * 南宁（广西电力职业技术学院）实时天气。
     *
     * 优先使用中国气象局 CMA GRAPES 模型，其次回退到 Open-Meteo 默认模型。
     * 之前只请求默认模型，华南地区偶尔会出现明显偏差；CMA 模型对国内站点更贴合。
     */
    private val urls = listOf(
        "https://api.open-meteo.com/v1/forecast?latitude=22.817&longitude=108.366&current=temperature_2m,weather_code&timezone=Asia%2FShanghai&models=cma_grapes_global",
        "https://api.open-meteo.com/v1/forecast?latitude=22.817&longitude=108.366&current=temperature_2m,weather_code&timezone=Asia%2FShanghai&models=best_match",
    )

    fun cached(): CampusWeather? {
        if (BuildConfig.BUILD_TYPE == "demo") return CampusWeather(7, 0, 0)
        return state.value ?: prefs.getString("current", null)
            ?.let { raw -> runCatching { json.decodeFromString<CampusWeather>(raw) }.getOrNull() }
    }

    suspend fun refresh() = lock.withLock {
        if (BuildConfig.BUILD_TYPE == "demo") {
            state.value = CampusWeather(7, 0, 0)
            return@withLock
        }
        val now = System.currentTimeMillis()
        withContext(Dispatchers.IO) {
            if (state.value == null) {
                state.value = cached()
            }
            if (now - (state.value?.savedAt ?: 0) in 0 until 30 * 60_000L ||
                now - lastAttempt in 0 until 5 * 60_000L) return@withContext
            lastAttempt = now
            try {
                val snapshot = fetchFirstAvailable(now)
                state.value = snapshot
                prefs.edit().putString("current", json.encodeToString(CampusWeather.serializer(), snapshot)).apply()
            } catch (e: CancellationException) {
                throw e
            } catch (_: IOException) {
                // 离线时保留上一次成功的观测结果。
            } catch (_: IllegalArgumentException) {
                // 响应结构异常时同样保留缓存，等待下一次刷新。
            }
        }
    }

    private fun fetchFirstAvailable(now: Long): CampusWeather {
        var lastError: Exception? = null
        for (url in urls) {
            try {
                val request = Request.Builder().url(url).build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) throw IOException("Weather request failed: ${response.code}")
                    return CampusWeather.fromOpenMeteo(response.body?.string().orEmpty(), now)
                }
            } catch (e: IOException) {
                lastError = e
            } catch (e: IllegalArgumentException) {
                lastError = e
            }
        }
        throw lastError ?: IOException("Weather request failed")
    }
}
