/**
 * 存储层接口（方案 §4.1）：IndexedDB 存结构化数据，以独立模块隔离，
 * 为后续跨端（Tauri 本地存储 / 局域网同步）替换留口。
 */
import Dexie, { type EntityTable } from 'dexie'
import type { ActivityRecord, CourseBlock, Student, TodoItem } from '../types'

export const db = new Dexie('class-tools') as Dexie & {
  students: EntityTable<Student, 'id'>
  activities: EntityTable<ActivityRecord, 'id'>
  courses: EntityTable<CourseBlock, 'id'>
  todos: EntityTable<TodoItem, 'id'>
}

db.version(1).stores({
  students: '++id, &studentId, name, dorm, gender',
  activities: '++id, studentId',
  courses: '++id, day',
  todos: '++id, due, done',
})
