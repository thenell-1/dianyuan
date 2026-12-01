<script setup lang="ts">
import { onMounted, ref } from 'vue'

const LS_KEY = 'tools-meals'
const DEFAULT_MEALS = ['一食堂', '二食堂', '三食堂', '麻辣烫', '黄焖鸡米饭', '螺蛳粉', '炒饭', '米线', '汉堡', '饺子']

const meals = ref<string[]>([...DEFAULT_MEALS])
const newMeal = ref('')
const current = ref('')
const rolling = ref(false)
let rollTimer: number | undefined

onMounted(() => {
  try {
    const raw = localStorage.getItem(LS_KEY)
    if (raw) meals.value = JSON.parse(raw)
  } catch {
    /* 使用默认 */
  }
})
function persist() {
  localStorage.setItem(LS_KEY, JSON.stringify(meals.value))
}
function addMeal() {
  const v = newMeal.value.trim()
  if (!v || meals.value.includes(v)) return
  meals.value.push(v)
  newMeal.value = ''
  persist()
}
function removeMeal(m: string) {
  meals.value = meals.value.filter((x) => x !== m)
  persist()
}
function pick() {
  if (meals.value.length === 0) return
  rolling.value = true
  let ticks = 0
  rollTimer = window.setInterval(() => {
    current.value = meals.value[Math.floor(Math.random() * meals.value.length)]
    if (++ticks >= 14) {
      window.clearInterval(rollTimer)
      rolling.value = false
    }
  }, 60)
}
</script>

<template>
  <div class="page tool-page">
    <div class="page-head">
      <div class="head-line">
        <h1>🍜 选餐</h1>
        <span class="chip chip-accent">{{ meals.length }} 个选项</span>
      </div>
    </div>

    <div class="card pick-stage">
      <div class="pick-name" :class="{ rolling }">{{ current || '?' }}</div>
      <div class="btn-row" style="justify-content: center; margin-top: 16px">
        <button class="btn btn-primary" :disabled="meals.length === 0 || rolling" @click="pick">
          {{ rolling ? '选餐中…' : '开选！' }}
        </button>
      </div>
    </div>

    <div class="card list-card" style="margin-top: 14px">
      <div class="muted" style="padding: 8px 14px 0">餐品清单（保存在本机）</div>
      <div class="called-chips">
        <span v-for="m in meals" :key="m" class="chip">
          {{ m }}
          <button class="chip-x" @click="removeMeal(m)">×</button>
        </span>
      </div>
      <div class="act-add" style="padding: 10px 14px 14px">
        <input v-model="newMeal" class="input" type="text" placeholder="添加餐品，如 麻辣拌" @keyup.enter="addMeal" />
        <button class="btn btn-sm btn-primary" @click="addMeal">添加</button>
      </div>
    </div>
  </div>
</template>
