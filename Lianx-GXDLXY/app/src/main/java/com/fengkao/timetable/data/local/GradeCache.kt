package com.fengkao.timetable.data.local

import android.content.Context
import com.fengkao.timetable.data.dongdian.TranscriptData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File

internal class GradeCache(context: Context) {
    private val file = File(context.applicationContext.filesDir, "dongdian_grades.json")
    private val json = Json { ignoreUnknownKeys = true }
    private val _flow = MutableStateFlow<TranscriptData?>(null)
    val flow: StateFlow<TranscriptData?> = _flow.asStateFlow()

    init {
        _flow.value = readFromDisk()
    }

    private fun readFromDisk(): TranscriptData? = runCatching {
        if (!file.exists()) null
        else json.decodeFromString(TranscriptData.serializer(), file.readText())
    }.getOrNull()

    suspend fun save(data: TranscriptData) = withContext(Dispatchers.IO) {
        val merged = merge(_flow.value ?: readFromDisk(), data)
        val tmp = File(file.parentFile, "dongdian_grades.tmp")
        tmp.writeText(json.encodeToString(TranscriptData.serializer(), merged))
        if (!tmp.renameTo(file)) {
            file.writeText(tmp.readText())
            tmp.delete()
        }
        _flow.value = merged
    }

    private fun merge(old: TranscriptData?, incoming: TranscriptData): TranscriptData {
        if (old == null) return incoming
        val map = old.semesters.associateBy { it.spec }.toMutableMap()
        for (sem in incoming.semesters) {
            map[sem.spec] = sem
        }
        val sorted = map.values.sortedWith(compareBy({ it.xnm }, { it.term }))
        return TranscriptData(incoming.fetchedAt, sorted)
    }
}
