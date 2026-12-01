<script setup lang="ts">
import { computed, ref } from 'vue'
import { db } from '../db'
import { useSettingsStore } from '../stores/settings'
import { useRosterStore } from '../stores/roster'
import { useScheduleStore } from '../stores/schedule'
import { useTodoStore } from '../stores/todos'
import { seedActivities, seedStudents } from '../data/roster'
import type { AppSettings } from '../types'

const settings = useSettingsStore()
const roster = useRosterStore()
const schedule = useScheduleStore()
const todos = useTodoStore()

const termStart = computed({
  get: () => settings.termStart,
  set: (v: string) => settings.set({ termStart: v }),
})

const msg = ref('')
function notify(text: string) {
  msg.value = text
  setTimeout(() => (msg.value = ''), 3000)
}

const THEMES = [
  { value: 'system' as const, label: '跟随系统' },
  { value: 'light' as const, label: '浅色' },
  { value: 'dark' as const, label: '深色' },
]

/* 数据导出 / 导入（F6：MVP 期过渡手段，方案 §3） */
async function exportJson() {
  const data = {
    version: 1,
    exportedAt: new Date().toISOString(),
    settings: { termStart: settings.termStart, sections: settings.sections } as AppSettings,
    students: await db.students.toArray(),
    activities: await db.activities.toArray(),
    courses: await db.courses.toArray(),
    todos: await db.todos.toArray(),
  }
  const blob = new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = `class-tools-backup-${new Date().toISOString().slice(0, 10)}.json`
  a.click()
  URL.revokeObjectURL(url)
  notify('备份已导出')
}

const fileInput = ref<HTMLInputElement | null>(null)
function pickImport() {
  fileInput.value?.click()
}
async function importJson(e: Event) {
  const file = (e.target as HTMLInputElement).files?.[0]
  if (!file) return
  try {
    const data = JSON.parse(await file.text())
    if (!Array.isArray(data.students) || !Array.isArray(data.courses) || !Array.isArray(data.todos)) {
      throw new Error('格式不正确')
    }
    if (!confirm('导入将覆盖当前全部数据，确认继续？')) return
    await db.transaction('rw', db.students, db.activities, db.courses, db.todos, async () => {
      await Promise.all([db.students.clear(), db.activities.clear(), db.courses.clear(), db.todos.clear()])
      if (Array.isArray(data.activities)) await db.activities.bulkAdd(data.activities)
      await db.students.bulkAdd(data.students)
      await db.courses.bulkAdd(data.courses)
      await db.todos.bulkAdd(data.todos)
    })
    if (data.settings?.termStart) settings.set(data.settings)
    await Promise.all([roster.load(), schedule.load(), todos.load()])
    notify('数据导入成功')
  } catch (err) {
    notify(`导入失败：${err instanceof Error ? err.message : '文件解析错误'}`)
  } finally {
    ;(e.target as HTMLInputElement).value = ''
  }
}

/* 恢复示例名单 */
async function restoreSeed() {
  if (!confirm('将清空现有名单与活动记录，并恢复示例名单，确认？')) return
  await db.students.clear()
  await db.activities.clear()
  await db.students.bulkAdd(seedStudents)
  await db.activities.bulkAdd(seedActivities)
  await roster.load()
  notify('示例名单已恢复')
}

/* 清空全部数据 */
async function clearAll() {
  if (!confirm('将清空名单、课表、待办等全部数据（设置保留），确认？')) return
  await Promise.all([db.students.clear(), db.activities.clear(), db.courses.clear(), db.todos.clear()])
  await Promise.all([roster.load(), schedule.load(), todos.load()])
  notify('数据已清空')
}
</script>

<template>
  <div class="page">
    <div class="page-head">
      <h1>设置</h1>
    </div>

    <section class="card set-card">
      <h3>外观</h3>
      <div class="form-item">
        <label>主题</label>
        <div class="seg">
          <button
            v-for="t in THEMES"
            :key="t.value"
            :class="{ on: settings.theme === t.value }"
            @click="settings.set({ theme: t.value })"
          >
            {{ t.label }}
          </button>
        </div>
      </div>
    </section>

    <section class="card set-card">
      <h3>课表</h3>
      <div class="form-item">
        <label>学期开始日期（周一）— 用于计算当前周次与单双周</label>
        <input v-model="termStart" class="input" type="date" style="max-width: 220px" />
      </div>
      <div class="form-item">
        <label>节次时间表</label>
        <div class="section-rows">
          <div v-for="(s, i) in settings.sections" :key="i" class="section-row">
            <b>第 {{ i + 1 }} 节</b>
            <input
              class="input"
              type="time"
              :value="s.start"
              @change="settings.updateSection(i, 'start', ($event.target as HTMLInputElement).value)"
            />
            <span class="muted">至</span>
            <input
              class="input"
              type="time"
              :value="s.end"
              @change="settings.updateSection(i, 'end', ($event.target as HTMLInputElement).value)"
            />
          </div>
        </div>
      </div>
    </section>

    <section class="card set-card">
      <h3>AI 服务（待办排期）</h3>
      <p class="muted" style="margin-bottom: 10px">
        按 OpenAI 兼容接口配置，支持 DeepSeek、通义千问、Kimi、智谱、OpenAI 等主流服务商。
        Key 仅保存在本设备浏览器，不会上传。
        <b>使用 AI 排期时，待办文本将在你主动触发后发送至以下服务商</b>，请知悉。
      </p>
      <div class="form-grid">
        <div class="form-item">
          <label>接口地址 Base URL（含 /v1）</label>
          <input
            class="input"
            type="text"
            placeholder="如 https://api.deepseek.com/v1"
            :value="settings.ai.baseUrl"
            @change="settings.setAi({ baseUrl: ($event.target as HTMLInputElement).value.trim() })"
          />
        </div>
        <div class="form-item">
          <label>API Key</label>
          <input
            class="input"
            type="password"
            placeholder="sk-…"
            :value="settings.ai.apiKey"
            @change="settings.setAi({ apiKey: ($event.target as HTMLInputElement).value.trim() })"
          />
        </div>
        <div class="form-item">
          <label>模型名</label>
          <input
            class="input"
            type="text"
            placeholder="如 deepseek-chat / qwen-plus / moonshot-v1-8k / glm-4"
            :value="settings.ai.model"
            @change="settings.setAi({ model: ($event.target as HTMLInputElement).value.trim() })"
          />
        </div>
      </div>
      <p class="muted" style="margin-top: 8px">
        当前状态：<span :class="settings.aiConfigured ? 'chip chip-success' : 'chip'">
          {{ settings.aiConfigured ? '已配置' : '未配置' }}
        </span>
      </p>
    </section>

    <section class="card set-card">
      <h3>数据备份 / 迁移</h3>
      <p class="muted" style="margin-bottom: 10px">
        数据仅保存在本设备浏览器（IndexedDB）。跨设备可先导出 JSON，再到目标设备导入（局域网自动同步将在多端阶段实现）。
      </p>
      <div class="btn-row">
        <button class="btn" @click="exportJson">导出备份 JSON</button>
        <button class="btn" @click="pickImport">导入备份 JSON</button>
        <input ref="fileInput" type="file" accept="application/json" style="display: none" @change="importJson" />
      </div>
    </section>

    <section class="card set-card">
      <h3>危险操作</h3>
      <div class="btn-row">
        <button class="btn btn-danger" @click="restoreSeed">恢复示例名单</button>
        <button class="btn btn-danger" @click="clearAll">清空全部数据</button>
      </div>
    </section>

    <p class="muted" style="text-align: center; margin-top: 20px">
      班级工具 v0.1.0（MVP）· 纯本地运行，无后端
    </p>

    <Teleport to="body">
      <Transition name="fade">
        <div v-if="msg" class="toast">{{ msg }}</div>
      </Transition>
    </Teleport>
  </div>
</template>

<style scoped>
.set-card {
  padding: 18px;
  margin-bottom: 14px;
}
.set-card h3 {
  font-size: 16px;
  margin-bottom: 12px;
}
.btn-row {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}
.section-rows {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.section-row {
  display: flex;
  align-items: center;
  gap: 10px;
}
.section-row b {
  width: 64px;
  font-size: 13px;
}
.section-row .input {
  max-width: 130px;
}
.toast {
  position: fixed;
  bottom: 80px;
  left: 50%;
  transform: translateX(-50%);
  z-index: 200;
  background: rgba(29, 29, 31, 0.9);
  color: #fff;
  padding: 10px 20px;
  border-radius: 999px;
  font-size: 14px;
}
.fade-enter-active,
.fade-leave-active {
  transition: opacity 0.25s;
}
.fade-enter-from,
.fade-leave-to {
  opacity: 0;
}
</style>
