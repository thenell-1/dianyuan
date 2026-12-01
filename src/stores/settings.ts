import { defineStore } from 'pinia'
import type { AppSettings, SectionTime } from '../types'

const STORAGE_KEY = 'class-tools-settings'

const DEFAULT_SECTIONS: SectionTime[] = [
  { start: '08:00', end: '08:45' },
  { start: '08:55', end: '09:40' },
  { start: '10:10', end: '10:55' },
  { start: '11:05', end: '11:50' },
  { start: '14:30', end: '15:15' },
  { start: '15:25', end: '16:10' },
  { start: '16:30', end: '17:15' },
  { start: '17:25', end: '18:10' },
]

const DEFAULTS: AppSettings = {
  termStart: '2026-09-07',
  sections: DEFAULT_SECTIONS,
}

function load(): AppSettings {
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    if (raw) {
      const parsed = JSON.parse(raw) as Partial<AppSettings>
      return { ...DEFAULTS, ...parsed, sections: parsed.sections?.length ? parsed.sections : DEFAULT_SECTIONS }
    }
  } catch {
    /* 忽略损坏数据，回退默认值 */
  }
  return { ...DEFAULTS }
}

/** 轻量设置走 localStorage（方案 §4.1：IndexedDB 结构化 + localStorage 设置） */
export const useSettingsStore = defineStore('settings', {
  state: () => load(),
  getters: {
    /** 计算给定日期处于学期第几周（最少 1） */
    weekOf(state) {
      return (date: Date) => {
        const start = new Date(state.termStart + 'T00:00:00')
        if (isNaN(start.getTime())) return 1
        const diff = Math.floor((date.getTime() - start.getTime()) / 86400000 / 7)
        return Math.max(1, diff + 1)
      }
    },
  },
  actions: {
    set(patch: Partial<AppSettings>) {
      Object.assign(this, patch)
      localStorage.setItem(
        STORAGE_KEY,
        JSON.stringify({ termStart: this.termStart, sections: this.sections }),
      )
    },
    updateSection(i: number, field: 'start' | 'end', value: string) {
      const sections = this.sections.map((s, idx) => (idx === i ? { ...s, [field]: value } : s))
      this.set({ sections })
    },
    reset() {
      localStorage.removeItem(STORAGE_KEY)
      Object.assign(this, DEFAULTS)
    },
  },
})
