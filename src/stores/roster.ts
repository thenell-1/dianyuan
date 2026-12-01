import { defineStore } from 'pinia'
import { db } from '../db'
import type { ActivityRecord, Student } from '../types'
import { parseRosterText, seedActivities, seedStudents } from '../data/roster'

export type RosterSort = 'studentId' | 'dorm' | 'name'

export const useRosterStore = defineStore('roster', {
  state: () => ({
    students: [] as Student[],
    activities: [] as ActivityRecord[],
    loaded: false,
    sort: 'studentId' as RosterSort,
    keyword: '',
  }),
  getters: {
    filtered(state): Student[] {
      const kw = state.keyword.trim()
      let list = state.students
      if (kw) {
        list = list.filter(
          (s) =>
            s.name.includes(kw) ||
            s.studentId.includes(kw) ||
            s.dorm.includes(kw) ||
            s.position.includes(kw) ||
            s.remark.includes(kw),
        )
      }
      const sorted = [...list]
      if (state.sort === 'studentId') {
        sorted.sort((a, b) => a.studentId.localeCompare(b.studentId))
      } else if (state.sort === 'name') {
        sorted.sort((a, b) => a.name.localeCompare(b.name, 'zh'))
      } else {
        sorted.sort(
          (a, b) =>
            a.dorm.localeCompare(b.dorm, 'zh', { numeric: true }) ||
            a.studentId.localeCompare(b.studentId),
        )
      }
      return sorted
    },
    /** 按寝室分组（寝室排序模式下使用）；空寝室归入"走读" */
    groupedByDorm(): Array<[string, Student[]]> {
      const map = new Map<string, Student[]>()
      for (const s of this.filtered) {
        const key = s.dorm || '走读'
        if (!map.has(key)) map.set(key, [])
        map.get(key)!.push(s)
      }
      return [...map.entries()].sort((a, b) => {
        if (a[0] === '走读') return 1
        if (b[0] === '走读') return -1
        return a[0].localeCompare(b[0], 'zh', { numeric: true })
      })
    },
    activitiesOf(): (studentId: string) => ActivityRecord[] {
      return (studentId: string) =>
        this.activities
          .filter((a) => a.studentId === studentId)
          .sort((a, b) => (a.id ?? 0) - (b.id ?? 0))
    },
    stats(state) {
      const male = state.students.filter((s) => s.gender === '男').length
      const female = state.students.filter((s) => s.gender === '女').length
      const dorms = new Set(state.students.filter((s) => s.dorm).map((s) => s.dorm))
      return { total: state.students.length, male, female, dormCount: dorms.size }
    },
  },
  actions: {
    async load() {
      this.students = await db.students.toArray()
      this.activities = await db.activities.toArray()
      this.loaded = true
    },
    async seedIfEmpty() {
      if ((await db.students.count()) === 0) {
        await db.students.bulkAdd(seedStudents)
        await db.activities.bulkAdd(seedActivities)
      }
    },
    async addStudent(data: Omit<Student, 'id'>) {
      const id = await db.students.add({ ...data })
      this.students.push({ ...data, id })
    },
    async updateStudent(id: number, patch: Partial<Student>) {
      await db.students.update(id, patch)
      const s = this.students.find((x) => x.id === id)
      if (s) Object.assign(s, patch)
    },
    async removeStudent(id: number) {
      const s = this.students.find((x) => x.id === id)
      if (!s) return
      await db.students.delete(id)
      // 同步删除该学生的活动记录
      await db.activities.where('studentId').equals(s.studentId).delete()
      this.students = this.students.filter((x) => x.id !== id)
      this.activities = this.activities.filter((a) => a.studentId !== s.studentId)
    },
    async addActivity(data: Omit<ActivityRecord, 'id'>) {
      const id = await db.activities.add({ ...data })
      this.activities.push({ ...data, id })
    },
    async removeActivity(id: number) {
      await db.activities.delete(id)
      this.activities = this.activities.filter((a) => a.id !== id)
    },
    /** 导入名单：覆盖现有学生（并清理已不在名单中的学生活动记录） */
    async importFromText(text: string): Promise<number> {
      const parsed = parseRosterText(text)
      if (parsed.length === 0) return 0
      const removedIds = this.students
        .filter((s) => !parsed.some((p) => p.studentId === s.studentId))
        .map((s) => s.studentId)
      await db.students.clear()
      const ids = await db.students.bulkAdd(parsed, { allKeys: true })
      this.students = parsed.map((s, i) => ({ ...s, id: ids[i] as number }))
      for (const sid of removedIds) {
        await db.activities.where('studentId').equals(sid).delete()
        this.activities = this.activities.filter((a) => a.studentId !== sid)
      }
      return parsed.length
    },
  },
})
