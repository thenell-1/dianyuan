<script setup lang="ts">
import { onMounted } from 'vue'
import { RouterLink, RouterView } from 'vue-router'
import { useSettingsStore } from './stores/settings'

const settings = useSettingsStore()
onMounted(() => {
  settings.applyTheme()
  settings.watchSystemTheme()
})

const tabs = [
  { path: '/roster', label: '名单', icon: '👥' },
  { path: '/schedule', label: '课表', icon: '📅' },
  { path: '/duty', label: '值日', icon: '🧹' },
  { path: '/todo', label: '待办', icon: '✅' },
  { path: '/tools', label: '工具', icon: '🧰' },
  { path: '/settings', label: '设置', icon: '⚙️' },
]
</script>

<template>
  <header class="app-header glass">
    <div class="app-brand">
      <span class="logo-dot">班</span>
      班级工具
    </div>
    <nav class="app-nav">
      <RouterLink v-for="t in tabs" :key="t.path" :to="t.path">
        {{ t.label }}
      </RouterLink>
    </nav>
  </header>

  <main class="page-host">
    <RouterView />
  </main>

  <nav class="tabbar glass">
    <RouterLink v-for="t in tabs" :key="t.path" :to="t.path">
      <span class="ico">{{ t.icon }}</span>
      {{ t.label }}
    </RouterLink>
  </nav>
</template>
