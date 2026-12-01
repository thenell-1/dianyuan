import { defineStore } from 'pinia'
import { db } from '../db'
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
    /** 过滤单双周：weekNum 从 1 起 */
    coursesOfWeek(state) {
      return (weekNum: number) => {
        const odd = weekNum % 2 === 1
        return state.courses.filter((c) => c.oddEven === 'all' || (c.oddEven === 'odd') === odd)
      }
    },
  },
  actions: {
    async load() {
      this.courses = await db.courses.toArray()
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
