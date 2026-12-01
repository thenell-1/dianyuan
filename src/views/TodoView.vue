<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useTodoStore } from '../stores/todos'
import { useSettingsStore } from '../stores/settings'
import { chatCompletion } from '../api/ai'
import type { TodoItem } from '../types'
import AppModal from '../components/AppModal.vue'

const store = useTodoStore()
const settings = useSettingsStore()
const router = useRouter()

onMounted(() => store.load())

/* F9 AI 待办排期（外部 LLM API，方案 §4.4；仅用户主动触发时发送待办文本） */
const aiRunning = ref(false)
const aiResult = ref('')
const aiError = ref('')
const showAi = ref(false)
const undone = computed(() => store.todos.filter((t) => !t.done))
async function runAi() {
  if (!settings.aiConfigured) {
    alert('请先在"设置"中配置 AI 服务（接口地址 / API Key / 模型名）')
    router.push('/settings')
    return
  }
  if (undone.value.length === 0) {
    alert('当前没有进行中的待办')
    return
  }
  if (
    !confirm(
      '隐私提示：以下未完成待办的标题、备注与截止日期将上传至你所配置的 AI 服务商用于排期分析，是否继续？',
    )
  )
    return
  showAi.value = true
  aiRunning.value = true
  aiResult.value = ''
  aiError.value = ''
  try {
    const payload = undone.value.map((t) => ({
      title: t.title,
      detail: t.detail,
      due: t.due || '未设置',
    }))
    aiResult.value = await chatCompletion(settings.ai, [
      {
        role: 'system',
        content:
          '你是班级待办排期助手。根据用户提供的待办列表（含标题、备注、截止日期），输出：1) 建议完成顺序（按优先级排序）；2) 每项的建议完成时段与简短理由；3) 对缺失截止日期或临近截止事项的提醒。用简洁的中文编号列表输出，不要输出多余寒暄。',
      },
      { role: 'user', content: JSON.stringify(payload, null, 2) },
    ])
  } catch (err) {
    aiError.value = err instanceof Error ? err.message : '请求失败，请检查网络与 AI 配置'
  } finally {
    aiRunning.value = false
  }
}

function todayStr(): string {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}
function isOverdue(t: TodoItem): boolean {
  return !t.done && !!t.due && t.due < todayStr()
}
function isDueToday(t: TodoItem): boolean {
  return !t.done && t.due === todayStr()
}
function dueLabel(t: TodoItem): string {
  if (!t.due) return ''
  if (isOverdue(t)) return `已逾期 · ${t.due}`
  if (isDueToday(t)) return '今天截止'
  return t.due
}

/* 新增 */
const title = ref('')
const due = ref('')
async function add() {
  if (!title.value.trim()) return
  await store.addTodo({ title: title.value.trim(), detail: '', due: due.value })
  title.value = ''
  due.value = ''
}

/* 编辑 */
const showEdit = ref(false)
const editing = ref<TodoItem | null>(null)
const form = reactive({ title: '', detail: '', due: '' })
function openEdit(t: TodoItem) {
  editing.value = t
  Object.assign(form, { title: t.title, detail: t.detail, due: t.due })
  showEdit.value = true
}
async function save() {
  if (!editing.value || !form.title.trim()) return
  await store.updateTodo(editing.value.id!, { ...form, title: form.title.trim() })
  showEdit.value = false
}
async function remove() {
  if (!editing.value || !confirm('确认删除该待办？')) return
  await store.removeTodo(editing.value.id!)
  showEdit.value = false
}

const filters = [
  { value: 'all', label: '全部' },
  { value: 'active', label: '进行中' },
  { value: 'done', label: '已完成' },
] as const
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div class="head-line">
        <h1>待办通知</h1>
        <span v-if="store.activeCount" class="chip chip-accent">{{ store.activeCount }} 项进行中</span>
      </div>
      <div class="toolbar">
        <input
          v-model="title"
          class="input"
          type="text"
          placeholder="添加待办 / 通知…"
          @keyup.enter="add"
        />
        <input v-model="due" class="input" type="date" title="截止日期" />
        <button class="btn btn-sm btn-primary" @click="add">添加</button>
      </div>
      <div class="seg">
        <button
          v-for="f in filters"
          :key="f.value"
          :class="{ on: store.filter === f.value }"
          @click="store.filter = f.value"
        >
          {{ f.label }}
        </button>
      </div>
      <div class="toolbar">
        <button class="btn btn-sm" :disabled="undone.length === 0" @click="runAi">
          ✨ AI 排期建议{{ undone.length ? `（${undone.length} 项待办）` : '' }}
        </button>
      </div>
    </div>

    <div v-if="store.filtered.length" class="card list-card">
      <div v-for="t in store.filtered" :key="t.id" class="row-item todo-row">
        <button class="check" :class="{ on: t.done }" @click="store.toggleDone(t.id!)">✓</button>
        <div class="todo-main" @click="openEdit(t)">
          <b :class="{ done: t.done }">{{ t.title }}</b>
          <div class="todo-meta">
            <span v-if="isOverdue(t)" class="chip chip-danger">{{ dueLabel(t) }}</span>
            <span v-else-if="isDueToday(t)" class="chip" style="background: rgba(255,159,10,.15); color: #b87500">{{ dueLabel(t) }}</span>
            <span v-else-if="t.due" class="chip">{{ t.due }}</span>
            <span v-if="t.detail" class="muted">{{ t.detail }}</span>
          </div>
        </div>
      </div>
    </div>
    <div v-else class="empty card">暂无待办，在上方输入框添加</div>

    <!-- AI 排期弹窗 -->
    <AppModal v-if="showAi" title="AI 排期建议" @close="aiRunning || (showAi = false)">
      <div v-if="aiRunning" class="empty">正在分析 {{ undone.length }} 项待办…</div>
      <div v-else-if="aiError" class="ai-error">{{ aiError }}</div>
      <div v-else class="ai-result">{{ aiResult }}</div>
      <div class="modal-actions">
        <button class="btn" :disabled="aiRunning" @click="showAi = false">关闭</button>
        <button v-if="!aiRunning && !aiError" class="btn" @click="runAi">重新分析</button>
      </div>
    </AppModal>

    <!-- 待办编辑弹窗 -->
    <AppModal v-if="showEdit" title="编辑待办" @close="showEdit = false">
      <div class="form-grid">
        <div class="form-item">
          <label>标题 *</label>
          <input v-model="form.title" class="input" type="text" @keyup.enter="save" />
        </div>
        <div class="form-item">
          <label>截止日期</label>
          <input v-model="form.due" class="input" type="date" />
        </div>
        <div class="form-item">
          <label>详细内容</label>
          <textarea v-model="form.detail" class="input" rows="4"></textarea>
        </div>
      </div>
      <div class="modal-actions">
        <button class="btn btn-danger" style="margin-right: auto" @click="remove">删除</button>
        <button class="btn" @click="showEdit = false">取消</button>
        <button class="btn btn-primary" @click="save">保存</button>
      </div>
    </AppModal>
  </div>
</template>
