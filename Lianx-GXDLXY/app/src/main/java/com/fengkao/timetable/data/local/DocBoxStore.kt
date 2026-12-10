package com.fengkao.timetable.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** 文件匣条目：内置文件走 assets，导入文件存放在 files/docbox 下。 */
@Serializable
data class DocBoxFile(
    val id: String,
    val title: String,
    val docNo: String = "",
    val category: String = "学校文件",
    val date: String = "",
    val note: String = "",
    val assetName: String = "",
    val fileName: String = "",
) {
    val builtin: Boolean get() = assetName.isNotEmpty()
}

/** 应用内置的学校常用文件。 */
internal object DocBoxBuiltins {
    val items = listOf(
        DocBoxFile(
            id = "builtin-comprehensive",
            title = "学生综合素质测评规则",
            category = "教务",
            note = "德育、智育、发展计分与达标要求",
            assetName = "comprehensive_rules.pdf",
            fileName = "学生综合素质测评规则.pdf",
        ),
        DocBoxFile(
            id = "builtin-erke",
            title = "第二课堂成绩单学分与评级规则",
            docNo = "桂电职院〔2025〕213号",
            category = "团委",
            note = "4+2 毕业要求、学分等级与成绩换算",
            assetName = "erke_rules.pdf",
            fileName = "第二课堂成绩单学分与评级规则.pdf",
        ),
        DocBoxFile(
            id = "builtin-tizhi",
            title = "学生体质健康测试细则",
            category = "体育",
            note = "项目权重、BMI 评分与等级线",
            assetName = "tizhi_rules.pdf",
            fileName = "学生体质健康测试细则.pdf",
        ),
    )
}

private val Context.docBoxDataStore by preferencesDataStore(name = "doc_box")
private val KEY_DOCS = stringPreferencesKey("docs_json")
private val docBoxJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

internal class DocBoxStore(private val context: Context) {

    /** 仅保存用户自行添加的条目，内置条目始终从代码提供。 */
    val userDocuments: Flow<List<DocBoxFile>> = context.docBoxDataStore.data
        .map { prefs ->
            prefs[KEY_DOCS]?.let { raw ->
                runCatching {
                    docBoxJson.decodeFromString(ListSerializer(DocBoxFile.serializer()), raw)
                }.getOrNull()
            } ?: emptyList()
        }
        .catch { emit(emptyList()) }

    suspend fun save(files: List<DocBoxFile>) {
        runCatching {
            context.docBoxDataStore.edit { prefs ->
                prefs[KEY_DOCS] = docBoxJson.encodeToString(ListSerializer(DocBoxFile.serializer()), files)
            }
        }
    }
}
