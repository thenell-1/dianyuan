/**
 * 周次解析：将强智课表的周次文本转换为可判定的周次规则。
 * 支持格式：
 *   "3-9,11-12,16-18"  → 周次集合 {3..9, 11,12, 16,17,18}
 *   "2"                → 单周集合 {2}
 *   "单周" / "双周"     → 奇偶规则
 *   ""（空）           → 全周（交由 oddEven 判定或视为全周）
 */

export interface WeekSpec {
  all: boolean
  odd: boolean
  even: boolean
  set: Set<number>
}

const ALL: WeekSpec = { all: true, odd: false, even: false, set: new Set() }

export function parseWeeks(text: string): WeekSpec {
  const t = (text || '').trim().replace(/周+$/, '')
  if (!t) return ALL
  if (/单周|^单$/.test(t)) return { ...ALL, all: false, odd: true }
  if (/双周|^双$/.test(t)) return { ...ALL, all: false, even: true }

  const set = new Set<number>()
  for (const part of t.split(/[,，、\s]+/)) {
    const p = part.trim()
    if (!p) continue
    const range = p.match(/^(\d+)\s*[-~～至到]\s*(\d+)$/)
    if (range) {
      const a = Number(range[1])
      const b = Number(range[2])
      const [lo, hi] = a <= b ? [a, b] : [b, a]
      for (let i = lo; i <= hi; i++) set.add(i)
    } else if (/^\d+$/.test(p)) {
      set.add(Number(p))
    }
  }
  if (set.size === 0) return ALL
  return { all: false, odd: false, even: false, set }
}

/** 判定 weekNum（从 1 起）是否命中该周次规则 */
export function weekActive(spec: WeekSpec, weekNum: number): boolean {
  if (spec.all) return true
  if (spec.odd) return weekNum % 2 === 1
  if (spec.even) return weekNum % 2 === 0
  return spec.set.has(weekNum)
}

/** 课程块的有效周次：weeks 非空时优先按周次文本，否则回退 oddEven（兼容旧数据） */
export function courseWeekActive(
  c: { weeks?: string; oddEven: 'all' | 'odd' | 'even' },
  weekNum: number,
): boolean {
  if (c.weeks && c.weeks.trim()) return weekActive(parseWeeks(c.weeks), weekNum)
  const odd = weekNum % 2 === 1
  return c.oddEven === 'all' || (c.oddEven === 'odd') === odd
}

/** 周次文本的展示形式：末尾补"周"，如 "3-9,11-12,16-18" → "3-9,11-12,16-18周" */
export function formatWeeks(text: string): string {
  const t = (text || '').trim()
  if (!t) return ''
  return /周$/.test(t) ? t : `${t}周`
}
