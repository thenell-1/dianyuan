<script setup lang="ts">
import { computed, onUnmounted, ref } from 'vue'

const workMin = ref(25)
const breakMin = ref(5)
const phase = ref<'work' | 'break'>('work')
const left = ref(25 * 60)
const running = ref(false)
const rounds = ref(0) // 已完成的专注轮数
let timer: number | undefined

const display = computed(() => {
  const m = Math.floor(left.value / 60)
  const s = left.value % 60
  return `${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`
})

function beep() {
  try {
    const ctx = new AudioContext()
    const osc = ctx.createOscillator()
    const gain = ctx.createGain()
    osc.connect(gain)
    gain.connect(ctx.destination)
    osc.type = 'sine'
    osc.frequency.value = 660
    gain.gain.setValueAtTime(0.3, ctx.currentTime)
    gain.gain.exponentialRampToValueAtTime(0.001, ctx.currentTime + 1.2)
    osc.start()
    osc.stop(ctx.currentTime + 1.2)
  } catch {
    /* 忽略音频错误 */
  }
}

function switchPhase() {
  if (phase.value === 'work') {
    rounds.value++
    phase.value = 'break'
    left.value = Math.max(1, Math.round(breakMin.value * 60))
    alert('🍅 专注完成！休息一下吧')
  } else {
    phase.value = 'work'
    left.value = Math.max(1, Math.round(workMin.value * 60))
    alert('休息结束，开始新一轮专注')
  }
  beep()
}

function tick() {
  left.value = Math.max(0, left.value - 1)
  if (left.value === 0) {
    pause()
    switchPhase()
  }
}
function start() {
  if (running.value || left.value === 0) return
  running.value = true
  timer = window.setInterval(tick, 1000)
}
function pause() {
  running.value = false
  window.clearInterval(timer)
}
function reset() {
  pause()
  phase.value = 'work'
  left.value = Math.max(1, Math.round(workMin.value * 60))
  rounds.value = 0
}
function setDurations() {
  reset()
}
onUnmounted(pause)
</script>

<template>
  <div class="page tool-page">
    <div class="page-head">
      <div class="head-line">
        <h1>🍅 番茄钟</h1>
        <span class="chip" :class="phase === 'work' ? 'chip-accent' : 'chip-success'">
          {{ phase === 'work' ? '专注中' : '休息中' }} · 已完成 {{ rounds }} 轮
        </span>
      </div>
      <div class="toolbar">
        <span class="muted">专注</span>
        <input v-model.number="workMin" class="input" type="number" min="1" max="120" style="width: 80px" />
        <span class="muted">分钟 · 休息</span>
        <input v-model.number="breakMin" class="input" type="number" min="1" max="60" style="width: 80px" />
        <span class="muted">分钟</span>
        <button class="btn btn-sm" @click="setDurations">应用并重置</button>
      </div>
    </div>

    <div class="card pick-stage countdown-stage" :class="phase === 'break' ? 'break-mode' : ''">
      <div class="countdown-ring">
        <svg viewBox="0 0 120 120">
          <circle cx="60" cy="60" r="54" class="ring-bg" />
          <circle cx="60" cy="60" r="54" class="ring-fg" />
        </svg>
        <span class="countdown-num">{{ display }}</span>
      </div>
      <div class="btn-row" style="justify-content: center; margin-top: 16px">
        <button v-if="!running" class="btn btn-primary" :disabled="left === 0" @click="start">
          {{ left < (phase === 'work' ? workMin : breakMin) * 60 ? '继续' : '开始' }}
        </button>
        <button v-else class="btn btn-primary" @click="pause">暂停</button>
        <button class="btn" @click="reset">重置</button>
      </div>
    </div>
  </div>
</template>
