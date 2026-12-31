package com.fengkao.timetable.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.fengkao.timetable.data.tizhi.TizhiInput
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

/** 体测评级本地存储：保存最近一次录入的身高体重与七项成绩，卸载即清除。 */
private val Context.tizhiGradeDataStore by preferencesDataStore(name = "tizhi_grade")

private val KEY_INPUT = stringPreferencesKey("input_json")

private val tzJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

internal class TizhiGradeStore(private val context: Context) {

    val input: Flow<TizhiInput> = context.tizhiGradeDataStore.data
        .map { prefs ->
            prefs[KEY_INPUT]?.let { raw ->
                runCatching { tzJson.decodeFromString(TizhiInput.serializer(), raw) }.getOrNull()
            } ?: TizhiInput()
        }
        .catch { emit(TizhiInput()) }

    suspend fun save(input: TizhiInput) {
        runCatching {
            context.tizhiGradeDataStore.edit { prefs ->
                prefs[KEY_INPUT] = tzJson.encodeToString(TizhiInput.serializer(), input)
            }
        }
    }
}
