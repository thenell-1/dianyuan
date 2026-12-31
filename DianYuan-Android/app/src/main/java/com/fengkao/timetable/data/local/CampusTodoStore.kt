package com.fengkao.timetable.data.local

import android.content.Context
import com.fengkao.timetable.data.model.ExamNote
import com.fengkao.timetable.data.todo.CampusTodo
import com.fengkao.timetable.data.todo.TodoCategory
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

/**
 * 本机待办、活动截止与考试备考提醒持久化存储。
 */
class CampusTodoStore(context: Context) {

    private val appContext = context.applicationContext
    private val file: File = File(appContext.filesDir, "campus_todos.json")
    private val migratedMarker: File = File(appContext.filesDir, ".exams_migrated_v1")
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(CampusTodo.serializer())

    @Synchronized
    fun all(): List<CampusTodo> = runCatching {
        if (!file.exists()) return emptyList()
        json.decodeFromString(serializer, file.readText())
    }.getOrDefault(emptyList())

    @Synchronized
    fun save(items: List<CampusTodo>) {
        runCatching {
            file.writeText(json.encodeToString(serializer, items))
        }
    }

    @Synchronized
    fun upsert(todo: CampusTodo) {
        val next = all().toMutableList()
        val index = next.indexOfFirst { it.id == todo.id }
        if (index >= 0) next[index] = todo else next += todo
        save(next)
    }

    @Synchronized
    fun delete(id: String) {
        val next = all().filterNot { it.id == id }
        save(next)
    }

    @Synchronized
    fun setDone(id: String, done: Boolean) {
        val now = System.currentTimeMillis()
        val next = all().map {
            if (it.id == id) it.copy(done = done, updatedAt = now) else it
        }
        save(next)
    }

    @Synchronized
    fun markReminded(ids: Set<String>, atMillis: Long) {
        if (ids.isEmpty()) return
        val next = all().map {
            if (it.id in ids) it.copy(remindedAt = atMillis) else it
        }
        save(next)
    }

    /** 将旧成绩页中的考试便签无损迁移为可调节备考提醒（仅首次执行一次）。 */
    @Synchronized
    fun migrateLegacyExamsIfNeeded(exams: List<ExamNote>) {
        if (migratedMarker.exists()) return
        runCatching { migratedMarker.writeText("1") }
        if (exams.isEmpty()) return
        val current = all().toMutableList()
        val existingIds = current.mapTo(HashSet()) { it.id }
        val now = System.currentTimeMillis()
        var changed = false
        for (exam in exams) {
            val todoId = "exam_${exam.id}"
            if (todoId in existingIds) continue
            val deadline = CampusTodo.millisOf(exam.date, 9, 0)
            val leadMinutes = 7 * 1440 // 默认提前 7 天备考提醒
            val detail = exam.memo
            current += CampusTodo(
                id = todoId,
                title = exam.course,
                detail = detail,
                category = TodoCategory.EXAM,
                courseName = exam.course,
                location = exam.place,
                deadlineMillis = deadline,
                remindLeadMinutes = leadMinutes,
                remindAtMillis = CampusTodo.computeRemindAt(deadline, leadMinutes),
                createdAt = now,
                updatedAt = now,
            )
            changed = true
        }
        if (changed) save(current)
    }
}
