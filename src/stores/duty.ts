import { defineStore } from 'pinia'
import { db } from '../db'
import type { DutyGroup, Student } from '../types'

/** F2 值日表：分组按周轮换（轮换锚点 = settings.termStart，第 N 周由第 (N-1)%组数+1 组值日） */
export const useDutyStore = defineStore('duty', {
  state: () => ({
    groups: [] as DutyGroup[],
    loaded: false,
  }),
  actions: {
    async load() {
      this.groups = await db.dutyGroups.toArray()
      this.groups.sort((a, b) => (a.id ?? 0) - (b.id ?? 0))
      this.loaded = true
    },
    /** 本周值日组下标（week 从 1 起） */
    indexOfWeek(week: number): number {
      if (this.groups.length === 0) return -1
      return (week - 1) % this.groups.length
    },
    async addGroup(name: string, memberIds: string[]) {
      const id = await db.dutyGroups.add({ name, memberIds })
      this.groups.push({ name, memberIds, id })
    },
    async updateGroup(id: number, patch: Partial<DutyGroup>) {
      await db.dutyGroups.update(id, patch)
      const g = this.groups.find((x) => x.id === id)
      if (g) Object.assign(g, patch)
    },
    async removeGroup(id: number) {
      await db.dutyGroups.delete(id)
      this.groups = this.groups.filter((g) => g.id !== id)
    },
    /** 按寝室自动生成值日分组（覆盖现有分组） */
    async generateByDorm(students: Student[]): Promise<number> {
      const map = new Map<string, string[]>()
      for (const s of students.filter((x) => x.dorm)) {
        if (!map.has(s.dorm)) map.set(s.dorm, [])
        map.get(s.dorm)!.push(s.studentId)
      }
      const dorms = [...map.keys()].sort((a, b) => a.localeCompare(b, 'zh', { numeric: true }))
      await db.dutyGroups.clear()
      this.groups = []
      for (const dorm of dorms) {
        await this.addGroup(`${dorm} 寝`, map.get(dorm)!)
      }
      return dorms.length
    },
  },
})
