<script setup lang="ts">
import { computed, onMounted, reactive, watch } from 'vue'
import {
  DEF,
  calc,
  calcE42,
  checkGradeProgress,
  f2,
  fn,
  resetData,
  sumE42Year,
} from '../../tools/zongce/core'

/* 逻辑全部来自 tools/zongce/core.ts（demo 原样移植），本组件仅做简化 UI。 */
const LS_KEY = 'zc-simple-v1' // 与 demo 相同的存储键

const st = reactive<any>(JSON.parse(JSON.stringify(DEF)))

onMounted(() => {
  try {
    const raw = localStorage.getItem(LS_KEY)
    if (raw) {
      const saved = JSON.parse(raw)
      Object.assign(st, JSON.parse(JSON.stringify(DEF)), saved)
    }
  } catch {
    /* 使用默认 */
  }
})

let saveT: number | null = null
watch(
  st,
  () => {
    if (saveT) window.clearTimeout(saveT)
    saveT = window.setTimeout(() => {
      localStorage.setItem(LS_KEY, JSON.stringify(st))
    }, 300)
  },
  { deep: true },
)

const r = computed(() => calc(st))
const e42r = computed(() => calcE42(st))
const yearSum = computed(() => sumE42Year(st))
const progress = computed(() => checkGradeProgress(e42r.value.total, st.e42Grade))

function addCourse() {
  st.courses.push({ name: '', score: '', credit: '' })
}
function removeCourse(i: number | string) {
  st.courses.splice(Number(i), 1)
}
function resetAll() {
  if (!confirm('重置：清空全部学生数据（权重/等级线等配置保留），确认？')) return
  Object.assign(st, resetData(st))
}

const GRADE_OPTS = [
  { v: '', t: '未选择' },
  { v: '一年级', t: '一年级' },
  { v: '二年级', t: '二年级' },
  { v: '三年级', t: '三年级' },
]
const PUNISH_OPTS = [
  { v: 'none', t: '无处分' },
  { v: 'warn', t: '警告' },
  { v: 'serious', t: '严重警告' },
  { v: 'demerit', t: '记过及以上' },
]
const gradeClass = computed(() => {
  const g = r.value.grade
  if (g === '优秀') return 'chip-success'
  if (g === '良好') return 'chip-accent'
  if (g === '合格') return ''
  return 'chip-danger'
})

const NUM_FIELDS = [
  { label: '德育权重 %', p: 'w.moral' },
  { label: '智育权重 %', p: 'w.aca' },
  { label: '发展权重 %', p: 'w.dev' },
  { label: '优秀线', p: 'line.exc' },
  { label: '良好线', p: 'line.good' },
  { label: '合格线', p: 'line.pass' },
  { label: '德育达标线', p: 'line.moral' },
  { label: '挂科线', p: 'line.fail' },
]
function numField(p: string) {
  return computed({
    get: () => p.split('.').reduce<any>((o: any, k) => o?.[k], st),
    set: (v: any) => {
      const ks = p.split('.')
      const last = ks.pop()!
      const o = ks.reduce<any>((c: any, k) => c?.[k], st)
      if (o) o[last] = v
    },
  })
}
const fieldModels = Object.fromEntries(NUM_FIELDS.map((f) => [f.p, numField(f.p)]))
</script>

<template>
  <div class="page page-wide">
    <div class="page-head">
      <div class="head-line">
        <h1>🧮 综测计算</h1>
        <span class="muted">规则与口径来自综测计算器 demo，逻辑原样保留</span>
      </div>
      <div class="toolbar">
        <button class="btn btn-sm" @click="resetAll">重置数据（保留配置）</button>
      </div>
    </div>

    <div class="zongce-layout">
      <!-- 左列：录入 -->
      <div class="zc-col">
        <!-- 结果卡 -->
        <div class="card zc-result">
          <div class="zc-total">
            <span class="muted">综测总分</span>
            <b>{{ f2(r.total) }}</b>
          </div>
          <div class="zc-grade-row">
            <span class="chip" :class="gradeClass" style="font-size: 14px; padding: 4px 14px">等级：{{ r.grade }}</span>
            <span v-if="r.gradeNote" class="chip chip-danger">{{ r.gradeNote }}</span>
            <span v-if="!r.moralOK" class="chip chip-danger">德育未达标（&lt;{{ fn(st.line.moral) }}）</span>
          </div>
          <div class="zc-breakdown">
            <div>德育 <b>{{ f2(r.moral) }}</b><small class="muted"> ×{{ st.w.moral }}%</small></div>
            <div>智育 <b>{{ f2(r.aca) }}</b><small class="muted"> ×{{ st.w.aca }}%（{{ st.acaMode === 'weight' ? '加权' : '算术' }}）</small></div>
            <div>发展 <b>{{ f2(r.dev) }}</b><small class="muted"> ×{{ st.w.dev }}%{{ st.devCapOn ? '（封顶' + fn(st.devCap) + '）' : '' }}</small></div>
          </div>
        </div>

        <!-- 基本信息 -->
        <div class="card zc-card">
          <h3>基本信息</h3>
          <div class="form-grid cols3">
            <div class="form-item"><label>姓名</label><input v-model="st.name" class="input" /></div>
            <div class="form-item"><label>班级</label><input v-model="st.klass" class="input" /></div>
            <div class="form-item"><label>学年</label><input v-model="st.year" class="input" /></div>
            <div class="form-item">
              <label>年级（6月进度核查用）</label>
              <select v-model="st.e42Grade" class="input">
                <option v-for="g in GRADE_OPTS" :key="g.v" :value="g.v">{{ g.t }}</option>
              </select>
            </div>
            <div class="form-item"><label>专业排名（选填）</label><input v-model="st.rankNo" class="input" /></div>
            <div class="form-item"><label>排名总数（选填）</label><input v-model="st.rankTotal" class="input" /></div>
          </div>
          <div class="zc-checks">
            <label class="import-replace"><input v-model="st.veteran" type="checkbox" /> 退伍复学（第十四条：4+2 直接达标）</label>
            <label class="import-replace"><input v-model="st.duty" type="checkbox" /> 担任学生干部满一学期（优干必要条件）</label>
          </div>
        </div>

        <!-- 德育 -->
        <div class="card zc-card">
          <h3>德育基础分 <span class="muted">当前 {{ r.moral }} / 100</span></h3>
          <div class="form-grid cols3">
            <div class="form-item"><label>思想品德 b1</label><input v-model.number="st.moral.b1" class="input" type="number" /></div>
            <div class="form-item"><label>行为规范 b2</label><input v-model.number="st.moral.b2" class="input" type="number" /></div>
            <div class="form-item"><label>学习态度 b3</label><input v-model.number="st.moral.b3" class="input" type="number" /></div>
            <div class="form-item"><label>加分 add</label><input v-model.number="st.moral.add" class="input" type="number" /></div>
            <div class="form-item"><label>减分 sub</label><input v-model.number="st.moral.sub" class="input" type="number" /></div>
            <div class="form-item">
              <label>处分（第五条）</label>
              <select v-model="st.punish" class="input">
                <option v-for="p in PUNISH_OPTS" :key="p.v" :value="p.v">{{ p.t }}</option>
              </select>
            </div>
          </div>
          <div class="zc-checks">
            <label class="import-replace"><input v-model="st.punishStrict" type="checkbox" /> 处分按原文口径（警告/严重警告封顶「合格」；关闭则按「降一级」执行）</label>
            <label class="import-replace"><input v-model="st.veto" type="checkbox" /> 一票否决情形（细则二）</label>
          </div>
        </div>

        <!-- 智育课程 -->
        <div class="card zc-card">
          <div class="zc-card-head">
            <h3>智育课程 <span class="muted">有效 {{ r.rows.length }} 门 · 算术平均 {{ f2(r.arith) }} · 加权 {{ f2(r.weight) }} · 最低 {{ fn(r.minV) }} · 挂科 {{ r.fail }}</span></h3>
            <div class="seg">
              <button :class="{ on: st.acaMode === 'arith' }" @click="st.acaMode = 'arith'">算术平均</button>
              <button :class="{ on: st.acaMode === 'weight' }" @click="st.acaMode = 'weight'">学分加权</button>
            </div>
          </div>
          <div v-for="(c, i) in st.courses" :key="i" class="course-row">
            <input v-model="c.name" class="input" placeholder="课程名" />
            <input v-model="c.score" class="input" type="number" placeholder="成绩" />
            <input v-model="c.credit" class="input" type="number" placeholder="学分" />
            <button class="btn btn-sm btn-danger" @click="removeCourse(i)">删除</button>
          </div>
          <button class="btn btn-sm" @click="addCourse">＋ 添加课程</button>
        </div>

        <!-- 发展素质 -->
        <div class="card zc-card">
          <h3>发展素质 <span class="muted">原始 {{ f2(r.devRaw) }} → 计入 {{ f2(r.dev) }}</span></h3>
          <p class="muted" style="margin-bottom: 8px">
            本学年二课学分合计：<b>{{ fn(yearSum) }}</b>
            <button class="btn btn-sm btn-ghost" @click="st.dev.a = yearSum">填入 A 项</button>
            （A 项 × {{ fn(st.devMult) }} 倍系数后按下方占比计入）
          </p>
          <div class="form-grid cols3">
            <div class="form-item"><label>A · 二课学分（×{{ fn(st.devMult) }}）</label><input v-model.number="st.dev.a" class="input" type="number" /></div>
            <div class="form-item"><label>B · 其他加分</label><input v-model.number="st.dev.b" class="input" type="number" /></div>
            <div class="form-item"><label>C · 其他加分</label><input v-model.number="st.dev.c" class="input" type="number" /></div>
            <div class="form-item"><label>A 占比 %</label><input v-model.number="st.w.a" class="input" type="number" /></div>
            <div class="form-item"><label>B 占比 %</label><input v-model.number="st.w.b" class="input" type="number" /></div>
            <div class="form-item"><label>C 占比 %</label><input v-model.number="st.w.c" class="input" type="number" /></div>
            <div class="form-item"><label>学分倍数</label><input v-model.number="st.devMult" class="input" type="number" /></div>
            <div class="form-item"><label>封顶值</label><input v-model.number="st.devCap" class="input" type="number" /></div>
            <div class="form-item" style="justify-content: end">
              <label class="import-replace"><input v-model="st.devCapOn" type="checkbox" /> 启用封顶</label>
            </div>
          </div>
        </div>

        <!-- 权重与等级线 -->
        <div class="card zc-card">
          <h3>权重与等级线（配置项，重置时保留）</h3>
          <div class="form-grid cols4">
            <div v-for="f in NUM_FIELDS" :key="f.p" class="form-item">
              <label>{{ f.label }}</label>
              <input v-model.number="fieldModels[f.p].value" class="input" type="number" />
            </div>
          </div>
        </div>

        <!-- 4+2 二课学分核对 -->
        <div class="card zc-card">
          <h3>二课 4+2 学分核对（毕业口径，三年累计）</h3>
          <p v-if="e42r.veteran" class="chip chip-success">退伍复学：已直接赋予 4+2 学分</p>
          <div class="e42-grid">
            <div v-for="x in e42r.first4" :key="x.k" class="form-item">
              <label>{{ x.k }}（前4类 ≥{{ fn(st.e42Req?.单类 ?? 1) }}）</label>
              <input v-model.number="st.e42[x.k]" class="input" type="number" />
              <span class="chip" :class="x.ok ? 'chip-success' : 'chip-danger'">{{ x.ok ? '达标' : '未达标' }}</span>
            </div>
            <div v-for="x in e42r.last3" :key="x.k" class="form-item">
              <label>{{ x.k }}</label>
              <input v-model.number="st.e42[x.k]" class="input" type="number" />
            </div>
          </div>
          <p class="muted" style="margin-top: 8px">
            总学分：<b>{{ fn(e42r.total) }}</b> / 要求 {{ fn(st.e42Req?.总学分 ?? 6) }} ·
            后三类合计：<b>{{ fn(e42r.last3Sum) }}</b> / 要求 {{ fn(st.e42Req?.后三类合计 ?? 2) }}
          </p>
          <div v-if="e42r.miss.length" class="zc-miss">
            <span v-for="m in e42r.miss" :key="m" class="chip chip-danger">{{ m }}</span>
          </div>
          <span v-else class="chip chip-success">4+2 学分全部达标 ✓</span>
          <p v-if="progress" class="muted" style="margin-top: 8px">{{ progress.text }}</p>
        </div>
      </div>
    </div>
  </div>
</template>
