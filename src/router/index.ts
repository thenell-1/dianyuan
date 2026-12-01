import { createRouter, createWebHistory } from 'vue-router'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', redirect: '/roster' },
    { path: '/roster', name: 'roster', component: () => import('../views/RosterView.vue'), meta: { title: '班级名单' } },
    { path: '/schedule', name: 'schedule', component: () => import('../views/ScheduleView.vue'), meta: { title: '班级课表' } },
    { path: '/duty', name: 'duty', component: () => import('../views/DutyView.vue'), meta: { title: '值日表' } },
    { path: '/todo', name: 'todo', component: () => import('../views/TodoView.vue'), meta: { title: '待办通知' } },
    { path: '/tools', name: 'tools', component: () => import('../views/ToolsView.vue'), meta: { title: '工具箱' } },
    { path: '/tools/random', name: 'tools-random', component: () => import('../views/tools/RandomPicker.vue'), meta: { title: '随机点名' } },
    { path: '/tools/meal', name: 'tools-meal', component: () => import('../views/tools/MealPicker.vue'), meta: { title: '选餐' } },
    { path: '/tools/countdown', name: 'tools-countdown', component: () => import('../views/tools/CountdownTool.vue'), meta: { title: '倒计时' } },
    { path: '/tools/zongce', name: 'tools-zongce', component: () => import('../views/tools/ZongceTool.vue'), meta: { title: '综测计算' } },
    { path: '/tools/pomodoro', name: 'tools-pomodoro', component: () => import('../views/tools/PomodoroTool.vue'), meta: { title: '番茄钟' } },
    { path: '/settings', name: 'settings', component: () => import('../views/SettingsView.vue'), meta: { title: '设置' } },
  ],
})

router.afterEach((to) => {
  document.title = to.meta.title ? `${to.meta.title} · 班级工具` : '班级工具'
})

export default router
