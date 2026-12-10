package com.fengkao.timetable.ui.tools

import android.content.ClipboardManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fengkao.timetable.data.TermCalculator
import com.fengkao.timetable.data.todo.ExtractedNoticeDraft
import com.fengkao.timetable.data.todo.GroupNoticeExtractor
import com.fengkao.timetable.ui.MainViewModel
import com.fengkao.timetable.ui.profile.SettingsHint
import com.fengkao.timetable.ui.profile.SettingsSection
import com.fengkao.timetable.ui.theme.InkDark
import com.fengkao.timetable.ui.theme.InkGray
import com.fengkao.timetable.ui.todo.CampusTodoEditorSheet
import kotlinx.coroutines.launch

/**
 * 群消息提炼（独立工具页）：粘贴群通知 → 提取待办/考试 → 逐条确认保存。
 * 配置了 AI 服务商时优先调用模型，失败自动回退本机规则。
 */
@Composable
internal fun GroupNoticeScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val term = state.term ?: TermCalculator.autoTerm()
    val termStart = viewModel.termStartOf(state.settings, term)
    val knownCourses = remember(state.schedule, state.settings.customCourses) {
        (state.schedule?.courses.orEmpty().map { it.name } +
            state.settings.customCourses.map { it.name }).distinct()
    }

    var notice by rememberSaveable { mutableStateOf("") }
    var drafts by remember { mutableStateOf<List<ExtractedNoticeDraft>>(emptyList()) }
    var tried by rememberSaveable { mutableStateOf(false) }
    var extracting by remember { mutableStateOf(false) }
    var aiNote by remember { mutableStateOf<String?>(null) }
    var editingIndex by remember { mutableStateOf<Int?>(null) }

    val scope = rememberCoroutineScope()
    val aiEnabled = state.settings.aiProvider != "off"

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SettingsSection("群通知原文") {
            Column(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = notice,
                    onValueChange = {
                        notice = it.take(12_000)
                        tried = false
                        aiNote = null
                    },
                    placeholder = { Text("粘贴群里的通知、作业或考试消息", color = InkGray, fontSize = 13.sp) },
                    minLines = 5,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                )
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    TextButton(onClick = {
                        val clipboard = context.getSystemService(ClipboardManager::class.java)
                        clipboard?.primaryClip?.takeIf { it.itemCount > 0 }
                            ?.getItemAt(0)?.text?.let {
                                notice = it.toString().take(12_000)
                                tried = false
                                aiNote = null
                            }
                    }) { Text("粘贴") }
                    Spacer(Modifier.weight(1f))
                    Button(
                        enabled = notice.isNotBlank() && !extracting,
                        shape = RoundedCornerShape(12.dp),
                        onClick = {
                            tried = true
                            if (!aiEnabled) {
                                drafts = GroupNoticeExtractor.extractAll(notice, termStart, knownCourses)
                            } else {
                                scope.launch {
                                    extracting = true
                                    aiNote = null
                                    val result = runCatching {
                                        viewModel.aiExtractNotice(notice, termStart, knownCourses)
                                    }.getOrNull()
                                    extracting = false
                                    if (!result.isNullOrEmpty()) {
                                        aiNote = "AI 提炼 ${result.size} 条"
                                        drafts = result
                                    } else {
                                        aiNote = "AI 不可用，已用本机规则"
                                        drafts = GroupNoticeExtractor.extractAll(notice, termStart, knownCourses)
                                    }
                                }
                            }
                        },
                    ) {
                        if (extracting) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("提炼中…")
                        } else {
                            Text("提取事项")
                        }
                    }
                }
                aiNote?.let { Text(it, color = InkGray, fontSize = 12.sp) }
            }
        }

        if (tried && !extracting && drafts.isEmpty()) {
            SettingsHint("未识别到事项，补全“做什么、何时”后再试。")
        }

        if (drafts.isNotEmpty()) {
            SettingsSection("待确认 · ${drafts.size} 条") {
                drafts.forEachIndexed { index, draft ->
                    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                        OutlinedButton(
                            onClick = { editingIndex = index },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                                Text(draft.title, color = InkDark, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                                Text(
                                    when {
                                        draft.needsDateConfirmation -> "待确认日期"
                                        draft.needsTimeConfirmation -> "待确认时间"
                                        else -> "核对后保存"
                                    },
                                    color = InkGray, fontSize = 11.5.sp,
                                )
                            }
                        }
                    }
                }
            }
        }

        SettingsHint(
            if (aiEnabled) "AI 只做整理，内容需逐条确认；失败时自动改用本机规则。"
            else "使用本机规则提炼；可在“学习工具 → AI 提炼”配置模型。",
        )
    }

    editingIndex?.let { index ->
        drafts.getOrNull(index)?.let { draft ->
            CampusTodoEditorSheet(
                existing = null,
                initialCategory = draft.category,
                prefillDraft = draft,
                termStart = termStart,
                currentWeek = state.week,
                termWeeks = state.termWeeks,
                knownCourses = knownCourses,
                onDismiss = { editingIndex = null },
                onSave = { todo ->
                    viewModel.saveCampusTodo(todo)
                    drafts = drafts.filterIndexed { i, _ -> i != index }
                    editingIndex = null
                },
            )
        }
    }
}
