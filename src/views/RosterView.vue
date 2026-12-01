<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRosterStore, type RosterSort } from '../stores/roster'
import type { Student } from '../types'
import AppModal from '../components/AppModal.vue'

const store = useRosterStore()

onMounted(async () => {
  await store.seedIfEmpty()
  await store.load()
})

const AVATAR_COLORS = ['#0A84FF', '#34C759', '#FF9F0A', '#AF52DE', '#FF375F', '#5E5CE6', '#00C7BE', '#FF6482']
const avatarColor = (s: Student) =>
  AVATAR_COLORS[(s.name.charCodeAt(0) + s.studentId.length) % AVATAR_COLORS.length]

/* 展开 / 收起学生详情 */
const expanded = ref<number | null>(null)
function toggleExpand(s: Student) {
  expanded.value = expanded.value === s.id ? null : (s.id ?? null)
  Object.assign(actForm, { title: '', date: '', note: '' })
}

/* 学生 编辑/新增 */
const showEdit = ref(false)
const editing = ref<Student | null>(null)
const form = reactive({ studentId: '', name: '', gender: '男', dorm: '', position: '', remark: '' })
function openEdit(s: Student) {
  editing.value = s
  Object.assign(form, { studentId: s.studentId, name: s.name, gender: s.gender, dorm: s.dorm, position: s.position, remark: s.remark })
  showEdit.value = true
}
function openAdd() {
  editing.value = null
  Object.assign(form, { studentId: '', name: '', gender: '男', dorm: '', position: '', remark: '' })
  showEdit.value = true
}
async function saveStudent() {
  if (!form.studentId.trim() || !form.name.trim()) return
  if (editing.value) await store.updateStudent(editing.value.id!, { ...form })
  else await store.addStudent({ ...form })
  showEdit.value = false
}
async function deleteStudent(s: Student) {
  if (!confirm(`确认删除「${s.name}」？其活动记录将一并删除。`)) return
  await store.removeStudent(s.id!)
  expanded.value = null
}

/* 活动记录 */
const actForm = reactive({ title: '', date: '', note: '' })
async function addActivity(s: Student) {
  if (!actForm.title.trim()) return
  await store.addActivity({ studentId: s.studentId, title: actForm.title, date: actForm.date, note: actForm.note })
  Object.assign(actForm, { title: '', date: '', note: '' })
}
async function removeActivity(id: number) {
  await store.removeActivity(id)
}

/* 名单导入 */
const showImport = ref(false)
const importText = ref('')
const importMsg = ref('')
async function doImport() {
  const n = await store.importFromText(importText.value)
  if (n > 0) {
    showImport.value = false
    importText.value = ''
    importMsg.value = ''
  } else {
    importMsg.value = '未解析到有效数据，请检查格式（每行：学号 姓名 性别 宿舍 职务 备注）'
  }
}

const sorts: Array<{ value: RosterSort; label: string }> = [
  { value: 'studentId', label: '按学号' },
  { value: 'dorm', label: '按寝室' },
  { value: 'name', label: '按姓名' },
]
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div class="head-line">
        <h1>班级名单</h1>
        <span class="chip chip-accent">
          {{ store.stats.total }} 人 · 男 {{ store.stats.male }} · 女 {{ store.stats.female }} · {{ store.stats.dormCount }} 个寝室
        </span>
      </div>
      <div class="toolbar">
        <input v-model="store.keyword" class="input" type="text" placeholder="搜索姓名 / 学号 / 寝室 / 职务 / 备注" />
        <div class="seg">
          <button
            v-for="s in sorts"
            :key="s.value"
            :class="{ on: store.sort === s.value }"
            @click="store.sort = s.value"
          >
            {{ s.label }}
          </button>
        </div>
        <button class="btn btn-sm" @click="showImport = true">导入名单</button>
        <button class="btn btn-sm btn-primary" @click="openAdd">＋ 添加</button>
      </div>
    </div>

    <template v-if="store.students.length">
      <!-- 学号 / 姓名排序：平铺 -->
      <div v-if="store.sort !== 'dorm'" class="card list-card">
        <template v-for="s in store.filtered" :key="s.id">
          <div class="row-item" @click="toggleExpand(s)">
            <span class="avatar" :style="{ background: avatarColor(s) }">{{ s.name.slice(0, 1) }}</span>
            <strong>{{ s.name }}</strong>
            <span class="muted">{{ s.studentId }}</span>
            <span v-if="s.dorm" class="chip">{{ s.dorm }}</span>
            <span v-else class="chip chip-accent">走读</span>
            <span v-if="s.position" class="chip chip-position">{{ s.position }}</span>
            <span v-if="s.remark" class="chip">{{ s.remark }}</span>
            <span v-if="store.activitiesOf(s.studentId).length" class="chip chip-success">
              活动 {{ store.activitiesOf(s.studentId).length }}
            </span>
            <span class="expand-ind">{{ expanded === s.id ? '▾' : '▸' }}</span>
          </div>
          <!-- 展开详情：活动记录管理 -->
          <div v-if="expanded === s.id" class="student-detail">
            <div class="detail-actions">
              <button class="btn btn-sm" @click="openEdit(s)">编辑</button>
              <button class="btn btn-sm btn-danger" @click="deleteStudent(s)">删除</button>
            </div>
            <div class="detail-meta">
              <span v-if="s.position" class="chip chip-position">职务：{{ s.position }}</span>
              <span v-if="s.remark" class="chip">备注：{{ s.remark }}</span>
              <span v-if="s.dorm" class="chip">寝室：{{ s.dorm }}</span>
            </div>
            <div class="muted" style="margin: 6px 0 8px">活动安排记录</div>
            <div v-if="store.activitiesOf(s.studentId).length" class="act-list">
              <div v-for="a in store.activitiesOf(s.studentId)" :key="a.id" class="act-row">
                <span class="chip chip-accent">{{ a.date || '未定日期' }}</span>
                <b>{{ a.title }}</b>
                <span v-if="a.note" class="muted">{{ a.note }}</span>
                <button class="btn btn-sm btn-danger" @click="removeActivity(a.id!)">删除</button>
              </div>
            </div>
            <div v-else class="muted" style="margin-bottom: 8px">暂无活动记录</div>
            <div class="act-add">
              <input v-model="actForm.title" class="input" type="text" placeholder="活动名称" />
              <input v-model="actForm.date" class="input" type="date" />
              <input v-model="actForm.note" class="input" type="text" placeholder="备注" />
              <button class="btn btn-sm btn-primary" @click="addActivity(s)">添加记录</button>
            </div>
          </div>
        </template>
      </div>

      <!-- 寝室排序：分组展示 -->
      <template v-else>
        <section v-for="[dorm, group] in store.groupedByDorm" :key="dorm" class="dorm-group">
          <div class="dorm-title">
            <span class="chip chip-accent">{{ dorm }}</span>
            <span class="muted">{{ group.length }} 人</span>
          </div>
          <div class="card list-card">
            <template v-for="s in group" :key="s.id">
              <div class="row-item" @click="toggleExpand(s)">
                <span class="avatar" :style="{ background: avatarColor(s) }">{{ s.name.slice(0, 1) }}</span>
                <strong>{{ s.name }}</strong>
                <span class="muted">{{ s.studentId }}</span>
                <span v-if="s.position" class="chip chip-position">{{ s.position }}</span>
                <span v-if="s.remark" class="chip">{{ s.remark }}</span>
                <span v-if="store.activitiesOf(s.studentId).length" class="chip chip-success">
                  活动 {{ store.activitiesOf(s.studentId).length }}
                </span>
                <span class="expand-ind">{{ expanded === s.id ? '▾' : '▸' }}</span>
              </div>
              <div v-if="expanded === s.id" class="student-detail">
                <div class="detail-actions">
                  <button class="btn btn-sm" @click="openEdit(s)">编辑</button>
                  <button class="btn btn-sm btn-danger" @click="deleteStudent(s)">删除</button>
                </div>
                <div class="muted" style="margin: 6px 0 8px">活动安排记录</div>
                <div v-if="store.activitiesOf(s.studentId).length" class="act-list">
                  <div v-for="a in store.activitiesOf(s.studentId)" :key="a.id" class="act-row">
                    <span class="chip chip-accent">{{ a.date || '未定日期' }}</span>
                    <b>{{ a.title }}</b>
                    <span v-if="a.note" class="muted">{{ a.note }}</span>
                    <button class="btn btn-sm btn-danger" @click="removeActivity(a.id!)">删除</button>
                  </div>
                </div>
                <div v-else class="muted" style="margin-bottom: 8px">暂无活动记录</div>
                <div class="act-add">
                  <input v-model="actForm.title" class="input" type="text" placeholder="活动名称" />
                  <input v-model="actForm.date" class="input" type="date" />
                  <input v-model="actForm.note" class="input" type="text" placeholder="备注" />
                  <button class="btn btn-sm btn-primary" @click="addActivity(s)">添加记录</button>
                </div>
              </div>
            </template>
          </div>
        </section>
      </template>
    </template>
    <div v-else class="empty card">暂无名单数据，点击右上角"导入名单"或"添加"</div>

    <!-- 学生编辑弹窗 -->
    <AppModal v-if="showEdit" :title="editing ? '编辑学生' : '添加学生'" @close="showEdit = false">
      <div class="form-grid cols2">
        <div class="form-item">
          <label>学号 *</label>
          <input v-model="form.studentId" class="input" type="text" placeholder="如 03250102" />
        </div>
        <div class="form-item">
          <label>姓名 *</label>
          <input v-model="form.name" class="input" type="text" />
        </div>
        <div class="form-item">
          <label>性别</label>
          <select v-model="form.gender" class="input">
            <option>男</option>
            <option>女</option>
          </select>
        </div>
        <div class="form-item">
          <label>宿舍号（空 = 走读）</label>
          <input v-model="form.dorm" class="input" type="text" placeholder="如 3504" />
        </div>
        <div class="form-item">
          <label>班级职务</label>
          <input v-model="form.position" class="input" type="text" placeholder="如 班长 / 学习委员" />
        </div>
        <div class="form-item" style="grid-column: 1 / -1">
          <label>备注</label>
          <input v-model="form.remark" class="input" type="text" />
        </div>
      </div>
      <div class="modal-actions">
        <button class="btn" @click="showEdit = false">取消</button>
        <button class="btn btn-primary" @click="saveStudent">保存</button>
      </div>
    </AppModal>

    <!-- 导入弹窗 -->
    <AppModal v-if="showImport" title="导入名单" @close="showImport = false">
      <p class="muted" style="margin-bottom: 10px">
        每行一名学生，格式：<b>学号 姓名 性别 宿舍 职务 备注</b>（性别起的字段均可省略，Tab、逗号或空格分隔）。
        若第 5 列为常见职务名（如班长/学习委员）将自动归入职务，否则归入备注。导入将覆盖现有名单。
      </p>
      <textarea
        v-model="importText"
        class="input"
        rows="8"
        placeholder="03250102 吴思贤 女 3504"
        style="width: 100%"
      ></textarea>
      <p v-if="importMsg" class="chip chip-danger" style="margin-top: 8px">{{ importMsg }}</p>
      <div class="modal-actions">
        <button class="btn" @click="showImport = false">取消</button>
        <button class="btn btn-primary" @click="doImport">导入</button>
      </div>
    </AppModal>
  </div>
</template>
