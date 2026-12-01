import { createRouter, createWebHistory } from 'vue-router'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', redirect: '/roster' },
    { path: '/roster', name: 'roster', component: () => import('../views/RosterView.vue'), meta: { title: '班级名单' } },
    { path: '/schedule', name: 'schedule', component: () => import('../views/ScheduleView.vue'), meta: { title: '班级课表' } },
    { path: '/duty', name: 'duty', component: () => import('../views/DutyView.vue'), meta: { title: '值日表' } },
    { path: '/todo', name: 'todo', component: () => import('../views/TodoView.vue'), meta: { title: '待办通知' } },
    { path: '/settings', name: 'settings', component: () => import('../views/SettingsView.vue'), meta: { title: '设置' } },
  ],
})

router.afterEach((to) => {
  document.title = to.meta.title ? `${to.meta.title} · 班级工具` : '班级工具'
})

export default router
