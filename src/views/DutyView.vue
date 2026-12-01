<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useDutyStore } from '../stores/duty'
import { useRosterStore } from '../stores/roster'
import { useSettingsStore } from '../stores/settings'
import type { DutyGroup, Student } from '../types'
import AppModal from '../components/AppModal.vue'

const duty = useDutyStore()
const roster = useRosterStore()
const settings = useSettingsStore()

onMounted(async () => {
  await roster.seedIfEmpty()
  await Promise.all([roster.load(), duty.load()])
})

const week = computed(() => settings.weekOf(new Date()))
const activeIdx = computed(() => duty.indexOfWeek(week.value))
const activeGroup = computed(() =>
  activeIdx.value >= 0 ? duty.groups[activeIdx.value] : null,
)

const nameOf = (studentId: string): string =>
  roster.students.find((s) => s.studentId === studentId)?.name ?? studentId
const studentOf = (studentId: string): Student | undefined =>
  roster.students.find((s) => s.studentId === studentId)

const AVATAR_COLORS = ['#0A84FF', '#34C759', '#FF9F0A', '#AF52DE', '#FF375F', '#5E5CE6', '#00C7BE', '#FF6482']
const avatarColor = (studentId: string) => {
  const s = studentOf(studentId)
  return AVATAR_COLORS[((s?.name.charCodeAt(0) ?? 0) + studentId.length) % AVATAR_COLORS.length]
}

/* 分组编辑 */
const showEdit = ref(false)
const editing = ref<DutyGroup | null>(null)
const editName = ref('')
const editMembers = ref<Set<string>>(new Set())
function openAdd() {
  editing.value = null
  editName.value = ''
  editMembers.value = new Set()
  showEdit.value = true
}
function openEdit(g: DutyGroup) {
  editing.value = g
  editName.value = g.name
  editMembers.value = new Set(g.memberIds)
  showEdit.value = true
}
function toggleMember(studentId: string) {
  const next = new Set(editMembers.value)
  if (next.has(studentId)) next.delete(studentId)
  else next.add(studentId)
  editMembers.value = next
}
async function saveGroup() {
  if (!editName.value.trim()) return
  const memberIds = roster.students
    .filter((s) => editMembers.value.has(s.studentId))
    .map((s) => s.studentId)
  if (editing.value) await duty.updateGroup(editing.value.id!, { name: editName.value.trim(), memberIds })
  else await duty.addGroup(editName.value.trim(), memberIds)
  showEdit.value = false
}
async function removeGroup(g: DutyGroup) {
  if (!confirm(`确认删除分组「${g.name}」？`)) return
  await duty.removeGroup(g.id!)
}
async function generate() {
  if (
    duty.groups.length &&
    !confirm('按寝室生成将覆盖现有分组，确认继续？')
  )
    return
  const n = await duty.generateByDorm(roster.students)
  if (n === 0) alert('名单中没有宿舍信息，无法按寝室生成')
}
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div class="head-line">
        <h1>值日表</h1>
        <span v-if="duty.groups.length" class="chip chip-accent">
          第 {{ week }} 周 · {{ activeGroup?.name }} 值日
        </span>
      </div>
      <div class="toolbar">
        <button class="btn btn-sm" @click="generate">按寝室生成</button>
        <button class="btn btn-sm btn-primary" @click="openAdd">＋ 添加分组</button>
      </div>
    </div>

    <!-- 本周值日 -->
    <section v-if="activeGroup" class="card duty-active">
      <div class="duty-active-head">
        <span class="chip chip-success">本周值日组</span>
        <b>{{ activeGroup.name }}</b>
        <span class="muted">共 {{ activeGroup.memberIds.length }} 人</span>
      </div>
      <div class="duty-members">
        <div v-for="mid in activeGroup.memberIds" :key="mid" class="duty-member">
          <span class="avatar" :style="{ background: avatarColor(mid) }">{{ nameOf(mid).slice(0, 1) }}</span>
          <div>
            <b>{{ nameOf(mid) }}</b>
            <small class="muted">{{ studentOf(mid)?.dorm || '走读' }}</small>
          </div>
        </div>
      </div>
    </section>
    <div v-else class="empty card">暂无值日分组，可"按寝室生成"或手动"添加分组"</div>

    <!-- 轮换规则 -->
    <p v-if="duty.groups.length" class="muted rotation-hint">
      轮换规则：第 N 周由第 (N-1) 除以 {{ duty.groups.length }} 取余 + 1 组值日，锚点为学期开始日期（{{ settings.termStart }}）。
    </p>

    <!-- 全部分组 -->
    <section v-if="duty.groups.length" class="card list-card">
      <div v-for="(g, i) in duty.groups" :key="g.id" class="row-item duty-row">
        <span class="duty-index" :class="{ on: i === activeIdx }">{{ i + 1 }}</span>
        <div class="duty-group-main">
          <b>{{ g.name }}</b>
          <div class="duty-chips">
            <span v-for="mid in g.memberIds" :key="mid" class="chip">{{ nameOf(mid) }}</span>
            <span v-if="!g.memberIds.length" class="muted">未选成员</span>
          </div>
        </div>
        <span v-if="i === activeIdx" class="chip chip-success">本周</span>
        <div class="duty-actions">
          <button class="btn btn-sm" @click="openEdit(g)">编辑</button>
          <button class="btn btn-sm btn-danger" @click="removeGroup(g)">删除</button>
        </div>
      </div>
    </section>

    <!-- 分组编辑弹窗 -->
    <AppModal v-if="showEdit" :title="editing ? '编辑分组' : '添加分组'" @close="showEdit = false">
      <div class="form-item" style="margin-bottom: 12px">
        <label>分组名称 *</label>
        <input v-model="editName" class="input" type="text" placeholder="如 3504 寝 / 第一组" @keyup.enter="saveGroup" />
      </div>
      <div class="form-item">
        <label>成员（{{ editMembers.size }} 人）— 来自班级名单</label>
        <div class="member-grid">
          <label
            v-for="s in roster.students"
            :key="s.studentId"
            class="member-check"
            :class="{ on: editMembers.has(s.studentId) }"
          >
            <input
              type="checkbox"
              :checked="editMembers.has(s.studentId)"
              @change="toggleMember(s.studentId)"
            />
            {{ s.name }}
            <small>{{ s.dorm || '走读' }}</small>
          </label>
        </div>
      </div>
      <div class="modal-actions">
        <button class="btn" @click="showEdit = false">取消</button>
        <button class="btn btn-primary" @click="saveGroup">保存</button>
      </div>
    </AppModal>
  </div>
</template>
