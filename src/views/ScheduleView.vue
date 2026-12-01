<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { COURSE_COLORS, useScheduleStore } from '../stores/schedule'
import { useSettingsStore } from '../stores/settings'
import { parseScheduleText, type ParsedCourse } from '../data/scheduleImport'
import { courseWeekActive, formatWeeks } from '../data/weeks'
import type { CourseBlock } from '../types'
import AppModal from '../components/AppModal.vue'

const store = useScheduleStore()
const settings = useSettingsStore()

onMounted(() => store.load())

const DAYS = ['周一', '周二', '周三', '周四', '周五', '周六', '周日']
const now = new Date()
const todayDow = now.getDay() === 0 ? 7 : now.getDay()
const week = ref(settings.weekOf(now))
const weekParity = computed(() => (week.value % 2 === 1 ? '单周' : '双周'))
/** 网格显示全部课程，按当前周高亮命中、灰显未命中 */
function isActive(c: CourseBlock) {
  return courseWeekActive(c, week.value)
}

function prevWeek() {
  week.value = Math.max(1, week.value - 1)
}
function nextWeek() {
  week.value++
}

/* 课程 编辑/新增 */
const showEdit = ref(false)
const editing = ref<CourseBlock | null>(null)
const form = reactive<CourseBlock>({
  day: 1,
  startSection: 1,
  endSection: 2,
  name: '',
  room: '',
  teacher: '',
  oddEven: 'all',
  weeks: '',
  color: COURSE_COLORS[0],
})
function openAdd() {
  editing.value = null
  Object.assign(form, {
    day: todayDow,
    startSection: 1,
    endSection: 2,
    name: '',
    room: '',
    teacher: '',
    oddEven: 'all',
    weeks: '',
    color: COURSE_COLORS[(store.courses.length % COURSE_COLORS.length)],
  })
  showEdit.value = true
}
function openEdit(c: CourseBlock) {
  editing.value = c
  Object.assign(form, c)
  showEdit.value = true
}
async function save() {
  if (!form.name.trim() || form.endSection < form.startSection) return
  if (editing.value) await store.updateCourse(editing.value.id!, { ...form })
  else await store.addCourse({ ...form })
  showEdit.value = false
}
async function remove() {
  if (!editing.value || !confirm('确认删除该课程？')) return
  await store.removeCourse(editing.value.id!)
  showEdit.value = false
}

/* 网格定位：行 1 为表头，第 i 节占第 i+1 行；列 1 为节次栏，day 占第 day+1 列 */
function cardStyle(c: CourseBlock) {
  return {
    gridRow: `${c.startSection + 1} / ${c.endSection + 2}`,
    gridColumn: `${c.day + 1}`,
    background: c.color,
  }
}
const oddEvenLabel: Record<string, string> = { all: '全周', odd: '单周', even: '双周' }

/* F4 课表粘贴导入 */
const showImport = ref(false)
const importText = ref('')
const importReplace = ref(false)
const parsed = computed<ParsedCourse[]>(() =>
  showImport.value ? parseScheduleText(importText.value) : [],
)
const parsedValid = computed(() => parsed.value.filter((p) => !p.error))
const DAY_NAMES = ['周一', '周二', '周三', '周四', '周五', '周六', '周日']
async function doImport() {
  if (parsedValid.value.length === 0) return
  if (importReplace.value && store.courses.length && !confirm('将清空现有全部课程后导入，确认？')) return
  if (importReplace.value) for (const c of [...store.courses]) await store.removeCourse(c.id!)
  const offset = store.courses.length
  for (let i = 0; i < parsedValid.value.length; i++) {
    const p = parsedValid.value[i]
    await store.addCourse({ ...p, color: COURSE_COLORS[(offset + i) % COURSE_COLORS.length] })
  }
  showImport.value = false
  importText.value = ''
}
</script>

<template>
  <div class="page page-wide">
    <div class="page-head">
      <div class="head-line">
        <h1>班级课表</h1>
        <span class="chip chip-accent">第 {{ week }} 周 · {{ weekParity }}</span>
      </div>
      <div class="toolbar">
        <button class="btn btn-sm" @click="prevWeek">‹ 上一周</button>
        <button class="btn btn-sm btn-ghost" @click="week = settings.weekOf(new Date())">本周</button>
        <button class="btn btn-sm" @click="nextWeek">下一周 ›</button>
        <span style="flex: 1"></span>
        <button class="btn btn-sm" @click="showImport = true">导入课表</button>
        <button class="btn btn-sm btn-primary" @click="openAdd">＋ 添加课程</button>
      </div>
    </div>

    <div class="card schedule-wrap">
      <div
        class="schedule-grid"
        :style="{ gridTemplateColumns: `52px repeat(7, minmax(92px, 1fr))`, gridTemplateRows: `36px repeat(${settings.sections.length}, minmax(56px, auto))` }"
      >
        <!-- 表头 -->
        <div class="s-head s-corner"></div>
        <div
          v-for="(d, i) in DAYS"
          :key="d"
          class="s-head"
          :class="{ today: i + 1 === todayDow }"
          :style="{ gridColumn: `${i + 2}` }"
        >
          {{ d }}
        </div>

        <!-- 节次时间栏 -->
        <div
          v-for="(sec, i) in settings.sections"
          :key="i"
          class="s-time"
          :style="{ gridRow: `${i + 2}` }"
        >
          <b>{{ i + 1 }}</b>
          <small>{{ sec.start }}</small>
        </div>

        <!-- 课程卡片（显示全部，当前周未命中的灰显） -->
        <div
          v-for="c in store.courses"
          :key="c.id"
          class="course-card"
          :class="{ dimmed: !isActive(c) }"
          :style="cardStyle(c)"
          @click="openEdit(c)"
        >
          <b>{{ c.name }}</b>
          <small v-if="c.room">{{ c.room }}</small>
          <small v-if="c.teacher">{{ c.teacher }}</small>
          <span class="oe-badge">{{ formatWeeks(c.weeks) || oddEvenLabel[c.oddEven] }}</span>
        </div>
      </div>
    </div>
    <p class="muted" style="margin-top: 10px">
      提示：点击课程卡片可编辑；半透明卡片为当前周无课（按周次文本判定）。切换"第 n 周"查看不同周的课程。
    </p>

    <!-- 课程编辑弹窗 -->
    <AppModal v-if="showEdit" :title="editing ? '编辑课程' : '添加课程'" @close="showEdit = false">
      <div class="form-grid cols2">
        <div class="form-item" style="grid-column: 1 / -1">
          <label>课程名称 *</label>
          <input v-model="form.name" class="input" type="text" />
        </div>
        <div class="form-item">
          <label>星期</label>
          <select v-model.number="form.day" class="input">
            <option v-for="(d, i) in DAYS" :key="d" :value="i + 1">{{ d }}</option>
          </select>
        </div>
        <div class="form-item">
          <label>单双周</label>
          <select v-model="form.oddEven" class="input">
            <option value="all">全周</option>
            <option value="odd">单周</option>
            <option value="even">双周</option>
          </select>
        </div>
        <div class="form-item" style="grid-column: 1 / -1">
          <label>周次（优先于单双周，留空则按单双周）</label>
          <input v-model="form.weeks" class="input" type="text" placeholder="如 3-9,11-12,16-18 或 单周 / 双周" />
        </div>
        <div class="form-item">
          <label>开始节次</label>
          <select v-model.number="form.startSection" class="input">
            <option v-for="n in settings.sections.length" :key="n" :value="n">第 {{ n }} 节</option>
          </select>
        </div>
        <div class="form-item">
          <label>结束节次</label>
          <select v-model.number="form.endSection" class="input">
            <option v-for="n in settings.sections.length" :key="n" :value="n">第 {{ n }} 节</option>
          </select>
        </div>
        <div class="form-item">
          <label>教室</label>
          <input v-model="form.room" class="input" type="text" />
        </div>
        <div class="form-item">
          <label>教师</label>
          <input v-model="form.teacher" class="input" type="text" />
        </div>
        <div class="form-item" style="grid-column: 1 / -1">
          <label>颜色</label>
          <div class="color-row">
            <button
              v-for="c in COURSE_COLORS"
              :key="c"
              class="color-dot"
              :class="{ on: form.color === c }"
              :style="{ background: c }"
              @click="form.color = c"
            ></button>
          </div>
        </div>
      </div>
      <div class="modal-actions">
        <button v-if="editing" class="btn btn-danger" style="margin-right: auto" @click="remove">删除</button>
        <button class="btn" @click="showEdit = false">取消</button>
        <button class="btn btn-primary" @click="save">保存</button>
      </div>
    </AppModal>

    <!-- F4 课表导入弹窗 -->
    <AppModal v-if="showImport" title="导入课表" @close="showImport = false">
      <p class="muted" style="margin-bottom: 10px">
        每行一门课，字段顺序：<b>星期 节次 课程名 [教室] [教师] [周次/单双周]</b>。
        示例：<code>周一 第1-2节 高等数学 A101 张老师 3-9,11-12</code>
      </p>
      <textarea
        v-model="importText"
        class="input"
        rows="8"
        placeholder="周一 1-2 高等数学 A101 张老师 3-9,11-12&#10;周三 3-4 大学英语 教研楼201&#10;周五 5 体育 李强 双周"
        style="width: 100%"
      ></textarea>
      <label class="import-replace">
        <input v-model="importReplace" type="checkbox" />
        清空现有课表后导入（默认追加）
      </label>
      <div v-if="importText.trim()" class="import-preview">
        <div class="muted">解析预览：{{ parsedValid.length }} 门有效 / {{ parsed.length }} 行</div>
        <div v-for="(p, i) in parsed" :key="i" class="preview-row" :class="{ bad: p.error }">
          <template v-if="p.error">
            <span class="chip chip-danger">{{ p.error }}</span>
            <span class="muted">{{ importText.trim().split(/\r?\n/)[i] }}</span>
          </template>
          <template v-else>
            <span class="chip chip-accent">{{ DAY_NAMES[p.day - 1] }}</span>
            <span class="chip">第 {{ p.startSection }}-{{ p.endSection }} 节</span>
            <b>{{ p.name }}</b>
            <span v-if="p.room" class="muted">{{ p.room }}</span>
            <span v-if="p.teacher" class="muted">{{ p.teacher }}</span>
            <span class="chip">{{ formatWeeks(p.weeks) || oddEvenLabel[p.oddEven] }}</span>
          </template>
        </div>
      </div>
      <div class="modal-actions">
        <button class="btn" @click="showImport = false">取消</button>
        <button class="btn btn-primary" :disabled="parsedValid.length === 0" @click="doImport">
          导入 {{ parsedValid.length }} 门课程
        </button>
      </div>
    </AppModal>
  </div>
</template>
