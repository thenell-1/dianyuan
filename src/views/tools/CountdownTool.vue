<script setup lang="ts">
import { computed, onUnmounted, ref } from 'vue'

const presets = [1, 3, 5, 10, 20, 30, 45]
const total = ref(5 * 60) // 秒
const left = ref(5 * 60)
const running = ref(false)
const customMin = ref(15)
let timer: number | undefined

const display = computed(() => {
  const m = Math.floor(left.value / 60)
  const s = left.value % 60
  return `${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`
})
const progress = computed(() => (total.value ? left.value / total.value : 0))

function beep() {
  try {
    const ctx = new AudioContext()
    const osc = ctx.createOscillator()
    const gain = ctx.createGain()
    osc.connect(gain)
    gain.connect(ctx.destination)
    osc.type = 'sine'
    osc.frequency.value = 880
    gain.gain.setValueAtTime(0.3, ctx.currentTime)
    gain.gain.exponentialRampToValueAtTime(0.001, ctx.currentTime + 1.2)
    osc.start()
    osc.stop(ctx.currentTime + 1.2)
  } catch {
    /* 忽略音频错误 */
  }
}

function setSec(sec: number) {
  stop()
  total.value = sec
  left.value = sec
}
function setCustom() {
  const m = Math.max(1, Math.min(600, Math.round(Number(customMin.value) || 1)))
  setSec(m * 60)
}
function tick() {
  left.value = Math.max(0, left.value - 1)
  if (left.value === 0) {
    stop()
    beep()
    alert('⏰ 时间到！')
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
function stop() {
  pause()
}
function reset() {
  stop()
  left.value = total.value
}
onUnmounted(pause)
</script>

<template>
  <div class="page tool-page">
    <div class="page-head">
      <h1>⏳ 倒计时</h1>
      <div class="toolbar">
        <div class="seg">
          <button
            v-for="p in presets"
            :key="p"
            :class="{ on: total === p * 60 && !running }"
            @click="setSec(p * 60)"
          >
            {{ p }} 分钟
          </button>
        </div>
        <span class="muted">自定义：</span>
        <input v-model.number="customMin" class="input" type="number" min="1" max="600" style="width: 90px" />
        <button class="btn btn-sm" @click="setCustom">设定</button>
      </div>
    </div>

    <div class="card pick-stage countdown-stage">
      <div class="countdown-ring">
        <svg viewBox="0 0 120 120">
          <circle cx="60" cy="60" r="54" class="ring-bg" />
          <circle cx="60" cy="60" r="54" class="ring-fg" :style="{ strokeDashoffset: 339.3 * (1 - progress) }" />
        </svg>
        <span class="countdown-num" :class="{ warn: left <= 10 && left > 0 }">{{ display }}</span>
      </div>
      <div class="btn-row" style="justify-content: center; margin-top: 16px">
        <button v-if="!running" class="btn btn-primary" :disabled="left === 0" @click="start">
          {{ left < total ? '继续' : '开始' }}
        </button>
        <button v-else class="btn btn-primary" @click="pause">暂停</button>
        <button class="btn" @click="reset">重置</button>
      </div>
    </div>
  </div>
</template>
