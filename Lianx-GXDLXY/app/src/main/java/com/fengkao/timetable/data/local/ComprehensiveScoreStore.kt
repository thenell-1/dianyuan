package com.fengkao.timetable.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.fengkao.timetable.data.comprehensive.ComprehensiveState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

/**
 * 综测数据持久化：整张状态表序列化为一段 JSON，存于独立的 DataStore（对应 demo 的 localStorage）。
 * 崩溃 / 杀进程后数据不丢；字段增删时 ignoreUnknownKeys 保证向后兼容。
 */
private val Context.comprehensiveScoreDataStore by preferencesDataStore(name = "comprehensive_score")

private val KEY_STATE = stringPreferencesKey("state_json")

private val zcJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    prettyPrint = false
}

internal class ComprehensiveScoreStore(private val context: Context) {

    // 防御：DataStore 底层文件读取若抛 IOException / CorruptionException（如写入中断致文件损坏），
    // 异常会沿 Flow 传到 collectAsState 的收集协程，未捕获即闪退。此处兜底回退默认值，保证页面可打开。
    val state: Flow<ComprehensiveState> = context.comprehensiveScoreDataStore.data
        .map { prefs ->
            prefs[KEY_STATE]?.let { raw ->
                runCatching { zcJson.decodeFromString(ComprehensiveState.serializer(), raw) }.getOrNull()
            } ?: ComprehensiveState()
        }
        .catch { emit(ComprehensiveState()) }

    suspend fun save(state: ComprehensiveState) {
        // 防御：序列化或磁盘写入异常时吞掉，避免防抖落盘协程抛未捕获异常导致闪退。
        runCatching {
            context.comprehensiveScoreDataStore.edit { prefs ->
                prefs[KEY_STATE] = zcJson.encodeToString(ComprehensiveState.serializer(), state)
            }
        }
    }
}
