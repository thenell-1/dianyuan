package com.fengkao.timetable.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.fengkao.timetable.data.erke.ErkeCredits
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

/** 二课六类学分本地存储：仅保存手动录入的学分，卸载即清除。 */
private val Context.erkeGradeDataStore by preferencesDataStore(name = "erke_grade")

private val K_THOUGHT = floatPreferencesKey("thought")
private val K_WORK = floatPreferencesKey("work")
private val K_VOLUNTEER = floatPreferencesKey("volunteer")
private val K_SPORTS = floatPreferencesKey("sports")
private val K_SKILL = floatPreferencesKey("skill")
private val K_OTHER = floatPreferencesKey("other")

/** 旧版“创新创业”独立分类的残留键：读取时并入其他类别，保存时清除。 */
private val K_LEGACY_INNOVATION = floatPreferencesKey("innovation")

internal class ErkeGradeStore(private val context: Context) {

    // 读取异常时回退空数据，保证页面始终可打开
    val credits: Flow<ErkeCredits> = context.erkeGradeDataStore.data
        .map { p ->
            ErkeCredits(
                thought = (p[K_THOUGHT] ?: 0f).toDouble(),
                work = (p[K_WORK] ?: 0f).toDouble(),
                volunteer = (p[K_VOLUNTEER] ?: 0f).toDouble(),
                sports = (p[K_SPORTS] ?: 0f).toDouble(),
                skill = (p[K_SKILL] ?: 0f).toDouble(),
                // 创新创业并入其他类别，保证旧数据不丢失
                other = (p[K_OTHER] ?: 0f).toDouble() + (p[K_LEGACY_INNOVATION] ?: 0f).toDouble(),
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
                p[K_SKILL] = credits.skill.toFloat()
                p[K_OTHER] = credits.other.toFloat()
                p.remove(K_LEGACY_INNOVATION)
            }
        }
    }
}
