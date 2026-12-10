package com.fengkao.timetable.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.fengkao.timetable.data.erke.ErkeCredits
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

/** 二课七类学分本地存储：仅保存手动录入的学分，卸载即清除。 */
private val Context.erkeGradeDataStore by preferencesDataStore(name = "erke_grade")

private val K_THOUGHT = floatPreferencesKey("thought")
private val K_WORK = floatPreferencesKey("work")
private val K_VOLUNTEER = floatPreferencesKey("volunteer")
private val K_SPORTS = floatPreferencesKey("sports")
private val K_INNOVATION = floatPreferencesKey("innovation")
private val K_SKILL = floatPreferencesKey("skill")
private val K_OTHER = floatPreferencesKey("other")

internal class ErkeGradeStore(private val context: Context) {

    // 读取异常时回退空数据，保证页面始终可打开
    val credits: Flow<ErkeCredits> = context.erkeGradeDataStore.data
        .map { p ->
            ErkeCredits(
                thought = (p[K_THOUGHT] ?: 0f).toDouble(),
                work = (p[K_WORK] ?: 0f).toDouble(),
                volunteer = (p[K_VOLUNTEER] ?: 0f).toDouble(),
                sports = (p[K_SPORTS] ?: 0f).toDouble(),
                innovation = (p[K_INNOVATION] ?: 0f).toDouble(),
                skill = (p[K_SKILL] ?: 0f).toDouble(),
                other = (p[K_OTHER] ?: 0f).toDouble(),
            )
        }
        .catch { emit(ErkeCredits()) }

    suspend fun save(credits: ErkeCredits) {
        runCatching {
            context.erkeGradeDataStore.edit { p ->
                p[K_THOUGHT] = credits.thought.toFloat()
                p[K_WORK] = credits.work.toFloat()
                p[K_VOLUNTEER] = credits.volunteer.toFloat()
                p[K_SPORTS] = credits.sports.toFloat()
                p[K_INNOVATION] = credits.innovation.toFloat()
                p[K_SKILL] = credits.skill.toFloat()
                p[K_OTHER] = credits.other.toFloat()
            }
        }
    }
}
