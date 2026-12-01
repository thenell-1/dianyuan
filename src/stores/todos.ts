import { defineStore } from 'pinia'
import { db } from '../db'
import type { TodoItem } from '../types'

export const useTodoStore = defineStore('todos', {
  state: () => ({
    todos: [] as TodoItem[],
    loaded: false,
    filter: 'all' as 'all' | 'active' | 'done',
  }),
  getters: {
    filtered(state): TodoItem[] {
      let list = state.todos
      if (state.filter === 'active') list = list.filter((t) => !t.done)
      if (state.filter === 'done') list = list.filter((t) => t.done)
      // 未完成在前，再按截止日期升序，无截止在后
      return [...list].sort((a, b) => {
        if (a.done !== b.done) return a.done - b.done
        if (!a.due && !b.due) return b.createdAt - a.createdAt
        if (!a.due) return 1
        if (!b.due) return -1
        return a.due.localeCompare(b.due)
      })
    },
    activeCount(state): number {
      return state.todos.filter((t) => !t.done).length
    },
  },
  actions: {
    async load() {
      this.todos = await db.todos.toArray()
      this.loaded = true
    },
    async addTodo(data: { title: string; detail: string; due: string }) {
      const item: TodoItem = { ...data, done: 0, createdAt: Date.now() }
      const id = await db.todos.add(item)
      this.todos.push({ ...item, id })
    },
    async toggleDone(id: number) {
      const t = this.todos.find((x) => x.id === id)
      if (!t) return
      const done: 0 | 1 = t.done ? 0 : 1
      await db.todos.update(id, { done })
      t.done = done
    },
    async updateTodo(id: number, patch: Partial<TodoItem>) {
      await db.todos.update(id, patch)
      const t = this.todos.find((x) => x.id === id)
      if (t) Object.assign(t, patch)
    },
    async removeTodo(id: number) {
      await db.todos.delete(id)
      this.todos = this.todos.filter((t) => t.id !== id)
    },
  },
})
