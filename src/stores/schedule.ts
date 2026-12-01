import { defineStore } from 'pinia'
import { db } from '../db'
import { courseWeekActive } from '../data/weeks'
import type { CourseBlock } from '../types'

export const COURSE_COLORS = [
  '#0A84FF',
  '#34C759',
  '#FF9F0A',
  '#AF52DE',
  '#FF375F',
  '#5E5CE6',
  '#00C7BE',
  '#FF6482',
]

export const useScheduleStore = defineStore('schedule', {
  state: () => ({
    courses: [] as CourseBlock[],
    loaded: false,
  }),
  getters: {
    /** 过滤出 weekNum（从 1 起）当天有课的课程（weeks 优先，回退 oddEven） */
    coursesOfWeek(state) {
      return (weekNum: number) => state.courses.filter((c) => courseWeekActive(c, weekNum))
    },
  },
  actions: {
    async load() {
      const list = await db.courses.toArray()
      // 旧数据可能缺少 weeks 字段，兜底为空字符串（按 oddEven 判定）
      this.courses = list.map((c) => ({ ...c, weeks: c.weeks ?? '' }))
      this.loaded = true
      await this.trySeed()
    },
    /**
     * 首次访问且课表为空时，尝试从部署根目录的 seed-schedule.json 播种内置课表。
     * 数据文件仅在部署时注入（不进 git），本地开发无此文件时静默跳过。
     */
    async trySeed() {
      const SEED_FLAG = 'class-tools-seeded'
      if (this.courses.length || localStorage.getItem(SEED_FLAG)) return
      try {
        const res = await fetch('/seed-schedule.json', { cache: 'no-store' })
        if (!res.ok) return
        const data = await res.json()
        const items: CourseBlock[] = Array.isArray(data) ? data : data.schedule
        if (!Array.isArray(items) || !items.length) return
        const valid = items.filter((c) => typeof c?.name === 'string' && c.day >= 1 && c.day <= 7)
        if (!valid.length) return
        await db.courses.bulkAdd(valid.map((c) => ({ ...c, weeks: c.weeks ?? '' })))
        const list = await db.courses.toArray()
        this.courses = list.map((c) => ({ ...c, weeks: c.weeks ?? '' }))
        localStorage.setItem(SEED_FLAG, 'true')
      } catch {
        /* seed 文件不存在（本地开发）或解析失败时静默跳过 */
      }
    },
    async addCourse(data: Omit<CourseBlock, 'id'>) {
      const id = await db.courses.add({ ...data })
      this.courses.push({ ...data, id })
    },
    async updateCourse(id: number, patch: Partial<CourseBlock>) {
      await db.courses.update(id, patch)
      const c = this.courses.find((x) => x.id === id)
      if (c) Object.assign(c, patch)
    },
    async removeCourse(id: number) {
      await db.courses.delete(id)
      this.courses = this.courses.filter((c) => c.id !== id)
    },
  },
})
