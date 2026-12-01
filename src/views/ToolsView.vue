<script setup lang="ts">
import { RouterLink } from 'vue-router'

const tools = [
  { path: '/tools/random', icon: '🎯', name: '随机点名', desc: '从班级名单随机抽人，支持不重复' },
  { path: '/tools/meal', icon: '🍜', name: '选餐', desc: '纠结吃什么？让缘分决定' },
  { path: '/tools/countdown', icon: '⏳', name: '倒计时', desc: '预设与自定义时长倒计时' },
  { path: '/tools/zongce', icon: '🧮', name: '综测计算', desc: '德育/智育/发展素质与评优判定' },
  { path: '/tools/pomodoro', icon: '🍅', name: '番茄钟', desc: '专注与休息交替循环' },
]
</script>

<template>
  <div class="page">
    <div class="page-head">
      <h1>工具箱</h1>
    </div>
    <div class="tools-grid">
      <RouterLink v-for="t in tools" :key="t.path" :to="t.path" class="card tool-card">
        <span class="tool-ico">{{ t.icon }}</span>
        <b>{{ t.name }}</b>
        <small class="muted">{{ t.desc }}</small>
      </RouterLink>
    </div>
  </div>
</template>
