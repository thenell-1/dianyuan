package com.fengkao.timetable.data.ai

import android.content.Context
import com.fengkao.timetable.data.CampusZone
import com.fengkao.timetable.data.local.AppSettings
import com.fengkao.timetable.data.todo.ExtractedNoticeDraft
import com.fengkao.timetable.data.todo.TodoCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

/**
 * 群消息 AI 提炼：调用 OpenAI 兼容接口，把自然语言通知转成结构化待办草稿。
 *
 * 任一环节失败（未配置 / 网络异常 / 返回格式不符）都返回 null，由调用方回退到本机规则引擎。
 */
object GroupNoticeAi {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    suspend fun extract(
        context: Context,
        settings: AppSettings,
        rawText: String,
        termStart: LocalDate,
        knownCourses: List<String>,
        now: ZonedDateTime = ZonedDateTime.now(CampusZone),
    ): List<ExtractedNoticeDraft>? = withContext(Dispatchers.IO) {
        val provider = AiProvider.of(settings.aiProvider)
        if (provider == AiProvider.Off || rawText.isBlank()) return@withContext null
        val apiKey = ApiKeyStore.load(context)?.takeIf { it.isNotBlank() } ?: return@withContext null
        val baseUrl = settings.aiBaseUrl.ifBlank { provider.baseUrl }.trimEnd('/')
        val model = settings.aiModel.ifBlank { provider.defaultModel }
        if (baseUrl.isBlank() || model.isBlank()) return@withContext null

        val prompt = buildPrompt(rawText, termStart, knownCourses, now.toLocalDate())
        val payload = buildJsonObject {
            put("model", model)
            put("temperature", 0.1)
            put("stream", false)
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("role", "system")
                    put("content", "你是校园通知结构化助手，只输出严格 JSON，不要输出任何解释或 Markdown。")
                })
                add(buildJsonObject {
                    put("role", "user")
                    put("content", prompt)
                })
            })
        }

        val request = Request.Builder()
            .url("$baseUrl/chat/completions")
            .addHeader("Authorization", "Bearer $apiKey")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val body = response.body?.string() ?: return@use null
                val content = json.parseToJsonElement(body)
                    .jsonObject["choices"]?.jsonArray
                    ?.firstOrNull()?.jsonObject
                    ?.get("message")?.jsonObject
                    ?.get("content")?.jsonPrimitive?.content
                    ?: return@use null
                parseDrafts(content, now)
            }
        }.getOrNull()
    }

    private fun buildPrompt(
        rawText: String,
        termStart: LocalDate,
        knownCourses: List<String>,
        today: LocalDate,
    ): String {
        val courseHint = if (knownCourses.isEmpty()) "无" else knownCourses.take(40).joinToString("、")
        val weekNo = runCatching {
            ((today.toEpochDay() - termStart.toEpochDay()) / 7 + 1).coerceAtLeast(1)
        }.getOrDefault(1)
        return """
            请从下面的群消息中提炼所有需要学生执行的事项（提交、报名、考试、活动、缴费、领取等）。
            当前日期：$today；本学期第一周周一：$termStart；今天是第 $weekNo 周。
            已知课程：$courseHint。

            输出要求：
            1) 只输出 JSON 数组，不要代码块、不要解释。
            2) 每项字段：title（不超过 24 字）、detail（可选，不超过 80 字）、category（EXAM / ACTIVITY / TODO 三选一）、deadline（"yyyy-MM-dd HH:mm"，无法确定填 null）、timePhrase（原文时间短语，可空）、location（可空）、courseName（可空）、needsDateConfirmation（布尔）、needsTimeConfirmation（布尔）。
            3) 「第 N 周」按本学期第一周周一推算具体日期；含「周末」默认周六；未写具体时刻的考试默认 09:00，其他截止默认 20:00，并把 needsTimeConfirmation 设为 true。
            4) 一条消息包含多个独立事项时分别输出；纯闲聊、收到回复等无行动内容不要输出。
            5) 没有可执行事项时输出空数组 []。

            群消息原文：
            ${rawText.take(6_000)}
        """.trimIndent()
    }

    private fun parseDrafts(content: String, now: ZonedDateTime): List<ExtractedNoticeDraft>? {
        val cleaned = content.trim()
            .removePrefix("```json").removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = cleaned.indexOf('[')
        val end = cleaned.lastIndexOf(']')
        if (start < 0 || end <= start) return null
        val array = runCatching {
            json.parseToJsonElement(cleaned.substring(start, end + 1)).jsonArray
        }.getOrNull() ?: return null

        val drafts = array.mapNotNull { element ->
            val obj = runCatching { element.jsonObject }.getOrNull() ?: return@mapNotNull null
            val title = obj["title"].str()?.trim().orEmpty()
            if (title.isBlank()) return@mapNotNull null
            val category = when (obj["category"].str()?.uppercase()) {
                "EXAM" -> TodoCategory.EXAM
                "ACTIVITY" -> TodoCategory.ACTIVITY
                else -> TodoCategory.TODO
            }
            val deadlineText = obj["deadline"].str()
            val deadlineMillis = parseDeadline(deadlineText)
            ExtractedNoticeDraft(
                title = title.take(48),
                detail = obj["detail"].str()?.take(120).orEmpty(),
                category = category,
                deadlineMillis = deadlineMillis,
                matchedTimePhrase = obj["timePhrase"].str().orEmpty(),
                suggestedLeadMinutes = if (category == TodoCategory.EXAM) 7 * 1440 else 120,
                courseName = obj["courseName"].str().orEmpty(),
                location = obj["location"].str().orEmpty(),
                needsDateConfirmation = obj["needsDateConfirmation"].str()?.toBooleanOrNull() ?: (deadlineMillis == null),
                needsTimeConfirmation = obj["needsTimeConfirmation"].str()?.toBooleanOrNull() ?: false,
            )
        }.distinctBy { Triple(it.title, it.category, it.deadlineMillis) }
        return drafts
    }

    private fun kotlinx.serialization.json.JsonElement?.str(): String? =
        runCatching { this?.jsonPrimitive?.content }.getOrNull()?.takeIf { it != "null" && it.isNotBlank() }

    private fun String.toBooleanOrNull(): Boolean? = when (lowercase()) {
        "true" -> true
        "false" -> false
        else -> null
    }

    private val dateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

    private fun parseDeadline(raw: String?): Long? {
        val text = raw?.trim()?.takeIf { it.isNotBlank() && it != "null" } ?: return null
        val dateTime = runCatching {
            LocalDateTime.parse(text.replace('T', ' ').take(16), dateTimeFormatter)
        }.getOrNull() ?: runCatching {
            LocalDate.parse(text.take(10)).atTime(LocalTime.of(20, 0))
        }.getOrNull() ?: return null
        return dateTime.atZone(CampusZone).toInstant().toEpochMilli()
    }
}
