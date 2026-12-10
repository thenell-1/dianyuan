// ============================================================
// 强智教务抓取：课表（xskb_list.do）+ 成绩（cjcx_list.do）
// 前置：casLogin() 返回的 jar（含 CASTGC）
// 访问教务时自动经 CAS 重定向换取 JSESSIONID（fetchFollow 全程带 jar）
//
// 课表结构（已验证）：<table class="kbtable">
//   第 0 行 = 表头（星期），cellIndex 1..7 = 周一..周日
//   第 1..5 行 = 第一..第五大节（第一大节=1-2节 … 第五大节=9-10节）
//   每个 td 内 0..n 个 <div class="kbcontent">，一个 div 内可含多组「周次+教室」
// ============================================================
import { createJar, fetchFollow } from './httpx.js'

const JW_BASE = 'https://jw.gxdlxy.com'

// 大节 → 节次范围（period 缺失时兜底）
const BIG_PERIOD = { 1: [1, 2], 2: [3, 4], 3: [5, 6], 4: [7, 8], 5: [9, 10] }

/** 解析 kbcontent div：返回 [{name, teacher, weeks, location, period}] */
function parseKbContent(divHtml) {
  const raw = divHtml
    .replace(/<font\s+title=(['"])([^'"]+)\1[^>]*>([\s\S]*?)<\/font>/gi, (_, q, title, val) => `\n${title}:::${val.replace(/<[^>]+>/g, '').trim()}\n`)
    .replace(/<br\s*\/?>/gi, '\n')
    .replace(/-{5,}/g, '\n')
    .replace(/<[^>]+>/g, '')
    .replace(/&nbsp;/g, ' ')
    .trim()
  const lines = raw.split('\n').map((s) => s.trim()).filter(Boolean)
  if (lines.length < 2) return []

  const courseName = lines[0]
  const teacherLine = lines.find((l) => l.startsWith('老师:::'))
  const teacher = teacherLine ? teacherLine.slice('老师:::'.length) : ''
  const out = []

  for (let i = 0; i < lines.length; i++) {
    if (lines[i].startsWith('周次(节次):::')) {
      const weeks = lines[i].slice('周次(节次):::'.length)
      let location = ''
      let period = ''
      const locLine = lines[i + 1]
      if (locLine && locLine.startsWith('教室:::')) {
        const locFull = locLine.slice('教室:::'.length)
        const m = locFull.match(/^(.*)\[(\d+-\d+|\d+)\]节$/)
        if (m) {
          location = m[1]
          period = `${m[2]}节`
        } else {
          location = locFull
        }
      }
      out.push({ name: courseName, teacher, weeks, location, period })
    }
  }
  return out
}

/** 课表 HTML → [{name, teacher, weeks, location, period, weekDay, bigPeriod}] */
export function parseSchedule(html) {
  if (!html || !html.includes('kbcontent')) throw new Error('登录状态无效或页面不是课表')
  const tableMatch = html.match(/<table[^>]*(?:id|class)="[^"]*kbtable[^"]*"[\s\S]*?<\/table>/i)
  if (!tableMatch) throw new Error('未找到课表表格（kbtable）')

  const rows = [...tableMatch[0].matchAll(/<tr[\s\S]*?<\/tr>/gi)].map((m) => m[0])
  const seen = new Set()
  const courses = []

  rows.forEach((rowHtml, rowIdx) => {
    if (rowIdx === 0) return // 表头行
    const bigPeriod = rowIdx // 1..5
    const cells = [...rowHtml.matchAll(/<td[\s\S]*?<\/td>/gi)].map((m) => m[0])
    cells.forEach((cellHtml, cellIdx) => {
      const weekDay = cellIdx + 1 // 第 0 列大节名是 <th>，td 从周一开始
      const divs = [...cellHtml.matchAll(/<div[^>]*class="kbcontent"[^>]*>([\s\S]*?)<\/div>/gi)]
      for (const div of divs) {
        for (const c of parseKbContent(div[1])) {
          const key = `${c.name}|${c.teacher}|${c.weeks}|${c.location}|${weekDay}|${bigPeriod}`
          if (seen.has(key)) continue
          seen.add(key)
          courses.push({ ...c, weekDay, bigPeriod })
        }
      }
    })
  })
  return courses
}

/** period("01-02节") → [1,2]；缺失时按大节兜底 */
function periodRange(period, bigPeriod) {
  const m = (period || '').match(/(\d+)\s*[-~～至到]\s*(\d+)/)
  if (m) return [+m[1], +m[2]]
  const single = (period || '').match(/(\d+)/)
  if (single) return [+single[1], +single[1]]
  return BIG_PERIOD[bigPeriod] || [1, 2]
}

/** 课表解析结果 → 应用 CourseBlock 形状（去掉 id，由 IndexedDB 写入时生成） */
export function toCourseBlocks(list, COLORS) {
  const names = [...new Set(list.map((c) => c.name))]
  const colorOf = (name) => COLORS[names.indexOf(name) % COLORS.length]
  return list.map((c) => {
    const [startSection, endSection] = periodRange(c.period, c.bigPeriod)
    return {
      day: c.weekDay,
      startSection,
      endSection,
      name: c.name,
      room: c.location || '',
      teacher: c.teacher || '',
      oddEven: 'all',
      weeks: (c.weeks || '').replace(/周+$/, '').trim(),
      color: colorOf(c.name),
    }
  })
}

/** 成绩 HTML → GradeItem[]（表头按列名映射，兼容列序变化） */
export function parseGrades(html) {
  if (!html || html.length < 500) throw new Error('登录状态无效（成绩页内容为空）')
  const tableMatch = html.match(/<table[^>]*id="dataList"[\s\S]*?<\/table>/i)
  if (!tableMatch) {
    // 常见情况：会话失效被重定向到登录页
    if (/authserver|login/i.test(html)) throw new Error('教务会话失效（被重定向到登录页）')
    throw new Error('未找到成绩表格（dataList）')
  }

  const HEADER_MAP = {
    序号: 'idx',
    开课学期: 'term',
    课程编号: 'code',
    课程名称: 'name',
    成绩: 'grade',
    学分: 'credit',
    总学时: 'hours',
    绩点: 'gpa',
    考核方式: 'examType',
    课程属性: 'attr',
    课程性质: 'nature',
  }

  const rows = [...tableMatch[0].matchAll(/<tr[\s\S]*?<\/tr>/gi)].map((m) => m[0])
  let header = []
  const grades = []

  for (const rowHtml of rows) {
    const cells = [...rowHtml.matchAll(/<t[dh][^>]*>([\s\S]*?)<\/t[dh]>/gi)].map((m) =>
      m[1].replace(/<[^>]+>/g, '').replace(/&nbsp;/g, '').trim(),
    )
    if (!cells.length) continue
    if (!header.length) {
      // 首个含「课程名称」表头的行视为表头
      const mapped = cells.map((c) => HEADER_MAP[c] || '')
      if (mapped.includes('name')) {
        header = mapped
        continue
      }
    }
    if (!header.length) continue
    const item = {}
    cells.forEach((v, i) => {
      const k = header[i]
      if (k && k !== 'idx') item[k] = v
    })
    if (item.name && item.term) grades.push(item)
  }
  return grades
}

/** 抓取课表（jar 需含 CAS 登录态） */
export async function fetchSchedule(jar) {
  const r = await fetchFollow(`${JW_BASE}/jsxsd/xskb/xskb_list.do`, { jar })
  return parseSchedule(r.body)
}

/**
 * 抓取成绩。强智成绩页是查询结果页（cjcx_list），直接 GET 常见参数组合，
 * 哪个返回含 dataList 表格就用哪个。
 */
export async function fetchGrades(jar) {
  const attempts = [
    `${JW_BASE}/jsxsd/kscj/cjcx_list.do`,
    `${JW_BASE}/jsxsd/kscj/cjcx_list`,
    `${JW_BASE}/jsxsd/kscj/cjcx_list.do?xn_xnmc=&xq_xqmc=&kckcdm=&kcmc=&cjlb=&kcxz=&xsfs=all`,
  ]
  let lastErr = null
  for (const url of attempts) {
    const r = await fetchFollow(url, { jar })
    try {
      return parseGrades(r.body)
    } catch (e) {
      lastErr = e
    }
  }
  throw lastErr || new Error('成绩抓取失败')
}
