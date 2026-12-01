import { defineStore } from 'pinia'
import type { AiConfig, AppSettings, SectionTime } from '../types'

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
  { start: '19:00', end: '19:45' },
  { start: '19:55', end: '20:40' },
]

const DEFAULTS: AppSettings = {
  theme: 'system',
  termStart: '2026-09-07',
  sections: DEFAULT_SECTIONS,
  ai: { baseUrl: '', apiKey: '', model: '' },
}

function load(): AppSettings {
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    if (raw) {
      const parsed = JSON.parse(raw) as Partial<AppSettings>
      return {
        ...DEFAULTS,
        ...parsed,
        sections: parsed.sections?.length ? parsed.sections : DEFAULT_SECTIONS,
        ai: { ...DEFAULTS.ai, ...(parsed.ai ?? {}) },
        theme: parsed.theme ?? 'system',
      }
    }
  } catch {
    /* 忽略损坏数据，回退默认值 */
  }
  return JSON.parse(JSON.stringify(DEFAULTS)) as AppSettings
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
    aiConfigured(state): boolean {
      return !!(state.ai.baseUrl && state.ai.apiKey && state.ai.model)
    },
  },
  actions: {
    set(patch: Partial<AppSettings>) {
      Object.assign(this, patch)
      this.persist()
      this.applyTheme()
    },
    updateSection(i: number, field: 'start' | 'end', value: string) {
      const sections = this.sections.map((s, idx) => (idx === i ? { ...s, [field]: value } : s))
      this.set({ sections })
    },
    setAi(patch: Partial<AiConfig>) {
      this.set({ ai: { ...this.ai, ...patch } })
    },
    persist() {
      localStorage.setItem(
        STORAGE_KEY,
        JSON.stringify({
          theme: this.theme,
          termStart: this.termStart,
          sections: this.sections,
          ai: this.ai,
        }),
      )
    },
    /** 应用主题到 <html data-theme>（深色模式） */
    applyTheme() {
      const dark =
        this.theme === 'dark' ||
        (this.theme === 'system' && window.matchMedia('(prefers-color-scheme: dark)').matches)
      document.documentElement.dataset.theme = dark ? 'dark' : 'light'
    },
    /** 监听系统主题变化（跟随系统模式） */
    watchSystemTheme() {
      window.matchMedia('(prefers-color-scheme: dark)').addEventListener('change', () => {
        if (this.theme === 'system') this.applyTheme()
      })
    },
    reset() {
      localStorage.removeItem(STORAGE_KEY)
      Object.assign(this, JSON.parse(JSON.stringify(DEFAULTS)))
      this.applyTheme()
    },
  },
})
