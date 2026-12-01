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
