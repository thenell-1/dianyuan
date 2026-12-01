/**
 * F4 课表数据导入：粘贴文本识别（方案 §3）
 * 支持每行格式（分隔符：空格 / Tab / 逗号均可）：
 *   周一 第1-2节 高等数学 A101 张老师 单周
 *   星期三 3-4 大学英语 教研楼201 1-18
 *   周五 5 体育 (李强 双周)
 * 字段：星期 节次 课程名 [教室] [教师] [周次/单双周]；
 * 周次写纯数字区间（如 3-9,11-12,16-18）会自动识别；"单周/双周"可在任意位置。
 */
import type { CourseBlock } from '../types'

const DAY_CHARS = ['一', '二', '三', '四', '五', '六', '日']

export interface ParsedCourse extends Omit<CourseBlock, 'id' | 'color'> {
  error?: string
}

export function parseScheduleText(text: string): ParsedCourse[] {
  const out: ParsedCourse[] = []
  for (const rawLine of text.split(/\r?\n/)) {
    let rest = rawLine.trim()
    if (!rest) continue

    // 星期
    let day = 0
    const dayMatch = rest.match(/(?:周|星期)\s*([一二三四五六日天])/)
    if (dayMatch) {
      const idx = DAY_CHARS.indexOf(dayMatch[1] === '天' ? '日' : dayMatch[1])
      if (idx >= 0) day = idx + 1
      rest = rest.replace(dayMatch[0], ' ')
    }

    // 节次：第1-2节 / 1-2 / 第3节 / 3
    let startSection = 0
    let endSection = 0
    const rangeMatch = rest.match(/第?\s*(\d+)\s*[-~～至到]\s*(\d+)\s*节?/)
    if (rangeMatch) {
      startSection = Number(rangeMatch[1])
      endSection = Number(rangeMatch[2])
      rest = rest.replace(rangeMatch[0], ' ')
    } else {
      const singleMatch = rest.match(/第?\s*(\d+)\s*节?/)
      if (singleMatch) {
        startSection = endSection = Number(singleMatch[1])
        rest = rest.replace(singleMatch[0], ' ')
      }
    }

    // 单双周
    let oddEven: CourseBlock['oddEven'] = 'all'
    if (/[（(]?\s*单周\s*[）)]?/.test(rest)) {
      oddEven = 'odd'
      rest = rest.replace(/[（(]?\s*单周\s*[）)]?/, ' ')
    } else if (/[（(]?\s*双周\s*[）)]?/.test(rest)) {
      oddEven = 'even'
      rest = rest.replace(/[（(]?\s*双周\s*[）)]?/, ' ')
    }

    // 剩余 token：课程名 [教室] [教师] [周次]
    const tokens = rest.split(/[\t,，、;；]+|\s+/).filter(Boolean)
    // 周次 token：纯数字与分隔符组成（如 3-9,11-12,16-18），自动抽出
    let weeks = ''
    const restTokens: string[] = []
    for (const t of tokens) {
      if (!weeks && /^[\d,\-~～、]+$/.test(t) && /\d/.test(t)) weeks = t
      else restTokens.push(t)
    }
    const [name = '', room = '', teacher = ''] = restTokens

    const error =
      !day
        ? '未识别星期'
        : !startSection
          ? '未识别节次'
          : !name
            ? '未识别课程名'
            : startSection > endSection
              ? '起止节次倒置'
              : undefined

    out.push({ day, startSection, endSection, name, room, teacher, oddEven, weeks, error })
  }
  return out
}
