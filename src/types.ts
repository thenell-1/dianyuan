/** 数据模型定义（阶段 0：对齐开发方案 §5 数据模型要求） */

/** 学生（F8 名单：学号/姓名/性别/寝室/备注） */
export interface Student {
  id?: number
  studentId: string // 学号
  name: string
  gender: string // 男 / 女
  dorm: string // 宿舍号，空 = 走读
  remark: string // 备注
}

/** 活动安排记录（F8：关联到学生，按学号关联） */
export interface ActivityRecord {
  id?: number
  studentId: string // 关联学号
  title: string
  date: string // yyyy-MM-dd，可为空
  note: string
}

/** 课程块（F1 课表，对齐 CourseBlock 字段思路） */
export interface CourseBlock {
  id?: number
  day: number // 1=周一 … 7=周日
  startSection: number // 起始节次（1 起）
  endSection: number // 结束节次（含）
  name: string
  room: string
  teacher: string
  oddEven: 'all' | 'odd' | 'even' // 全周 / 单周 / 双周
  color: string
}

/** 待办项（F3：列表 + 截止日期 + 完成勾选） */
export interface TodoItem {
  id?: number
  title: string
  detail: string
  due: string // yyyy-MM-dd，可为空
  done: 0 | 1
  createdAt: number
}

/** 节次时间 */
export interface SectionTime {
  start: string // HH:mm
  end: string
}

/** 轻量设置（localStorage 存储） */
export interface AppSettings {
  termStart: string // 学期开始日期（周一），用于计算当前周次
  sections: SectionTime[] // 节次时间表
}
