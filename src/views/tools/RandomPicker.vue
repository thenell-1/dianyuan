<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRosterStore } from '../../stores/roster'
import type { Student } from '../../types'

const roster = useRosterStore()

onMounted(async () => {
  await roster.seedIfEmpty()
  await roster.load()
})

const excludeCalled = ref(true)
const called = ref<string[]>([]) // 已点学号（会话内）
const current = ref<Student | null>(null)
const rolling = ref(false)
let rollTimer: number | undefined

const pool = computed(() => {
  const kw = roster.students
  if (!excludeCalled.value) return kw
  return kw.filter((s) => !called.value.includes(s.studentId))
})

function roll() {
  if (pool.value.length === 0) return
  rolling.value = true
  let ticks = 0
  rollTimer = window.setInterval(() => {
    current.value = pool.value[Math.floor(Math.random() * pool.value.length)]
    if (++ticks >= 12) {
      window.clearInterval(rollTimer)
      rolling.value = false
      if (current.value) called.value.push(current.value.studentId)
    }
  }, 60)
}
function reset() {
  called.value = []
  current.value = null
}
</script>

<template>
  <div class="page tool-page">
    <div class="page-head">
      <div class="head-line">
        <h1>🎯 随机点名</h1>
        <span class="chip chip-accent">池中 {{ pool.length }} / {{ roster.students.length }} 人</span>
      </div>
      <div class="toolbar">
        <label class="import-replace">
          <input v-model="excludeCalled" type="checkbox" />
          排除已点到的同学
        </label>
      </div>
    </div>

    <div class="card pick-stage">
      <template v-if="current">
        <div class="pick-name" :class="{ rolling }">{{ current.name }}</div>
        <div class="muted">{{ current.studentId }} · {{ current.dorm || '走读' }}</div>
      </template>
      <div v-else class="empty">点击下方按钮开始点名</div>
      <div class="btn-row" style="justify-content: center; margin-top: 16px">
        <button class="btn btn-primary" :disabled="pool.length === 0 || rolling" @click="roll">
          {{ rolling ? '抽取中…' : current ? '再抽一个' : '开始点名' }}
        </button>
        <button class="btn" @click="reset">重置已点</button>
      </div>
      <p v-if="pool.length === 0 && roster.students.length" class="muted" style="margin-top: 10px">
        全部 {{ called.length }} 人都已点到，点击"重置已点"再来一轮
      </p>
    </div>

    <div v-if="called.length" class="card list-card" style="margin-top: 14px">
      <div class="muted" style="padding: 8px 14px 0">已点（{{ called.length }}）</div>
      <div class="called-chips">
        <span v-for="sid in called" :key="sid" class="chip chip-accent">
          {{ roster.students.find((s) => s.studentId === sid)?.name ?? sid }}
        </span>
      </div>
    </div>
  </div>
</template>
