// ============================================================
// 班级工具服务端入口（零 npm 依赖，Node 20）
//   - 静态托管前端构建产物（runtime: <output>/public）
//   - /api/*：飞书 OAuth 登录 + 教务凭据验证(blob) + 课表/成绩代抓
// 无状态设计：凭据以 AES-256-GCM 加密 blob 存于用户浏览器，服务端零存储
// ============================================================
import http from 'node:http'
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import { signSession, verifySession, parseCookies, sessionCookie, COOKIE_NAME } from './session.js'
import { encryptBlob, decryptBlob, randomKey } from './blob.js'
import { casLogin } from './cas.js'
import { fetchSchedule, fetchGrades, toCourseBlocks } from './jwxt.js'
import { authorizeUrl, exchangeCode, getUserInfo, feishuConfigured } from './feishu.js'

const __dirname = path.dirname(fileURLToPath(import.meta.url))
const PORT = Number(process.env.PORT || 8000)
const HOST = '0.0.0.0'
const STATIC_DIR = path.join(__dirname, '..', 'public')
const DEV_FAKE_OPENID = process.env.DEV_FAKE_OPENID || ''

// ---- 密钥配置：env > .env.json（构建期生成，不进 git）> 启动期随机生成 ----
function loadSecrets() {
  if (process.env.SESSION_KEY && process.env.BLOB_KEY) return
  const file = path.join(__dirname, '..', '.env.json')
  let conf = {}
  try {
    conf = JSON.parse(fs.readFileSync(file, 'utf8'))
  } catch {
    /* 首次启动无文件 */
  }
  if (!process.env.SESSION_KEY) process.env.SESSION_KEY = conf.SESSION_KEY || randomKey()
  if (!process.env.BLOB_KEY) process.env.BLOB_KEY = conf.BLOB_KEY || randomKey()
  if (!conf.SESSION_KEY || !conf.BLOB_KEY || process.env.SESSION_KEY !== conf.SESSION_KEY) {
    fs.mkdirSync(path.dirname(file), { recursive: true })
    fs.writeFileSync(file, JSON.stringify({ SESSION_KEY: process.env.SESSION_KEY, BLOB_KEY: process.env.BLOB_KEY }, null, 2))
    console.log(`[keys] 已生成密钥文件 ${file}（重启复用；生产环境建议经环境变量注入）`)
  }
}
loadSecrets()

const COLORS = ['#0A84FF', '#34C759', '#FF9F0A', '#AF52DE', '#FF375F', '#5E5CE6', '#00C7BE', '#FF6482']
const IS_DEV = Boolean(DEV_FAKE_OPENID)

// ---- 简单限频（内存滑窗）：防站点被滥用为教务登录爆破代理 ----
const rateBuckets = new Map()
function rateLimit(key, limit, windowMs) {
  const now = Date.now()
  const arr = (rateBuckets.get(key) || []).filter((t) => now - t < windowMs)
  if (arr.length >= limit) return false
  arr.push(now)
  rateBuckets.set(key, arr)
  return true
}

// ---- 工具 ----
function json(res, status, obj) {
  const body = JSON.stringify(obj)
  res.writeHead(status, {
    'Content-Type': 'application/json; charset=utf-8',
    'Cache-Control': 'no-store',
  })
  res.end(body)
}

async function readJsonBody(req) {
  return new Promise((resolve, reject) => {
    let data = ''
    req.on('data', (c) => {
      data += c
      if (data.length > 1e6) reject(new Error('body too large'))
    })
    req.on('end', () => {
      try {
        resolve(data ? JSON.parse(data) : {})
      } catch {
        resolve({})
      }
    })
    req.on('error', reject)
  })
}

function sessionOf(req) {
  const cookies = parseCookies(req)
  return verifySession(cookies[COOKIE_NAME], process.env.SESSION_KEY)
}

function originOf(req) {
  const proto = req.headers['x-forwarded-proto'] || 'http'
  const host = req.headers['x-forwarded-host'] || req.headers.host || `localhost:${PORT}`
  return `${proto}://${host}`
}

// ---- MIME（静态托管）----
const MIME = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'text/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.png': 'image/png',
  '.jpg': 'image/jpeg',
  '.ico': 'image/x-icon',
  '.woff': 'font/woff',
  '.woff2': 'font/woff2',
  '.map': 'application/json',
  '.webmanifest': 'application/manifest+json',
}

function serveStatic(req, res, pathname) {
  const safePath = path.normalize(pathname).replace(/^(\.\.[/\\])+/, '')
  let filePath = path.join(STATIC_DIR, safePath)
  if (!filePath.startsWith(STATIC_DIR)) return json(res, 403, { error: 'forbidden' })
  if (!fs.existsSync(filePath) || fs.statSync(filePath).isDirectory()) {
    // SPA history 路由回退 index.html
    filePath = path.join(STATIC_DIR, 'index.html')
    if (!fs.existsSync(filePath)) return json(res, 404, { error: 'not found' })
  }
  const ext = path.extname(filePath).toLowerCase()
  const cache = /\.(js|css|woff2|png|jpg|svg|ico)$/i.test(ext) ? 'public, max-age=86400' : 'no-cache'
  res.writeHead(200, { 'Content-Type': MIME[ext] || 'application/octet-stream', 'Cache-Control': cache })
  if (req.method === 'HEAD') return res.end()
  fs.createReadStream(filePath).pipe(res)
}

// ---- API 路由 ----
async function handleApi(req, res, pathname, url) {
  // 公开接口：前端能力探测
  if (pathname === '/api/config' && req.method === 'GET') {
    return json(res, 200, { feishu: feishuConfigured(), dev: IS_DEV })
  }

  // 登录态
  const oid = sessionOf(req)

  // ---- 飞书 OAuth ----
  if (pathname === '/api/auth/feishu/login' && req.method === 'GET') {
    if (!feishuConfigured()) return json(res, 503, { error: '飞书登录未配置' })
    const state = randomKey().slice(0, 24)
    const redirectUri = process.env.FEISHU_REDIRECT_URI || `${originOf(req)}/api/auth/feishu/callback`
    res.setHeader('Set-Cookie', `ct_oauth_state=${state}; Path=/; HttpOnly; SameSite=Lax; Max-Age=600`)
    res.writeHead(302, { Location: authorizeUrl(state, redirectUri) })
    return res.end()
  }

  if (pathname === '/api/auth/feishu/callback' && req.method === 'GET') {
    const code = url.searchParams.get('code')
    const state = url.searchParams.get('state')
    const cookies = parseCookies(req)
    if (!code || !state || state !== cookies['ct_oauth_state']) {
      return json(res, 400, { error: 'OAuth 参数无效（state 校验失败）' })
    }
    try {
      const redirectUri = process.env.FEISHU_REDIRECT_URI || `${originOf(req)}/api/auth/feishu/callback`
      const token = await exchangeCode(code, redirectUri)
      const { openId, name } = await getUserInfo(token)
      const secure = req.headers['x-forwarded-proto'] === 'https'
      const cookie = sessionCookie(signSession(openId, process.env.SESSION_KEY), secure)
      res.setHeader('Set-Cookie', cookie)
      res.writeHead(302, { Location: '/grades' })
      return res.end()
    } catch (e) {
      return json(res, 502, { error: e.message })
    }
  }

  // 本地开发模拟登录（生产不设 DEV_FAKE_OPENID 即关闭）
  if (pathname === '/api/auth/dev-login' && req.method === 'GET') {
    if (!IS_DEV) return json(res, 403, { error: 'dev login disabled' })
    const cookie = sessionCookie(signSession(DEV_FAKE_OPENID, process.env.SESSION_KEY), false)
    res.setHeader('Set-Cookie', cookie)
    return json(res, 200, { ok: true, openId: DEV_FAKE_OPENID })
  }

  if (pathname === '/api/auth/me' && req.method === 'GET') {
    if (!oid) return json(res, 200, { loggedIn: false, feishu: feishuConfigured(), dev: IS_DEV })
    return json(res, 200, { loggedIn: true, openId: oid, feishu: feishuConfigured(), dev: IS_DEV })
  }

  if (pathname === '/api/auth/logout' && req.method === 'POST') {
    const secure = req.headers['x-forwarded-proto'] === 'https'
    res.setHeader('Set-Cookie', sessionCookie('', secure))
    return json(res, 200, { ok: true })
  }

  // ---- 教务凭据验证（CAS 登录测试 + 生成加密 blob）----
  if (pathname === '/api/verify' && req.method === 'POST') {
    if (!oid) return json(res, 401, { error: '请先登录' })
    if (!rateLimit(`verify:${oid}`, 10, 3600_000)) return json(res, 429, { error: '验证次数已达上限（10次/小时），请稍后再试' })
    const { studentId, password } = await readJsonBody(req)
    if (!studentId || !password) return json(res, 400, { error: '缺少学号或密码' })
    try {
      const r = await casLogin({ username: String(studentId), password: String(password) })
      if (!r.ok) return json(res, 401, { error: r.error, needCaptcha: r.needCaptcha })
      // blob 绑定当前飞书身份，解密时会与 session 比对
      const blob = encryptBlob({ oid, sid: String(studentId), pwd: String(password), ts: Date.now() })
      // 只回传 blob，凭据不落盘、不进日志
      return json(res, 200, { ok: true, blob })
    } catch (e) {
      return json(res, 502, { error: `CAS 登录异常: ${e.message}` })
    }
  }

  // ---- 教务数据代抓（课表 + 成绩）----
  if (pathname === '/api/fetch' && req.method === 'POST') {
    if (!oid) return json(res, 401, { error: '请先登录' })
    if (!rateLimit(`fetch:${oid}`, 30, 3600_000)) return json(res, 429, { error: '抓取次数已达上限（30次/小时），请稍后再试' })
    const { blob, types } = await readJsonBody(req) // types: ['schedule','grades'] 默认全部
    if (!blob) return json(res, 400, { error: '缺少凭据 blob' })
    let creds
    try {
      creds = decryptBlob(blob)
    } catch {
      return json(res, 400, { error: '凭据无效，请重新绑定教务账号' })
    }
    if (creds.oid !== oid) return json(res, 403, { error: '凭据与当前登录身份不一致' })

    const cas = await casLogin({ username: creds.sid, password: creds.pwd })
    if (!cas.ok) return json(res, 401, { error: `教务登录失败: ${cas.error}`, needCaptcha: cas.needCaptcha })

    const want = new Set(types && Array.isArray(types) ? types : ['schedule', 'grades'])
    try {
      const out = {}
      if (want.has('schedule')) {
        const list = await fetchSchedule(cas.jar)
        out.schedule = toCourseBlocks(list, COLORS)
      }
      if (want.has('grades')) {
        out.grades = await fetchGrades(cas.jar)
      }
      out.fetchedAt = new Date().toISOString()
      return json(res, 200, out)
    } catch (e) {
      return json(res, 502, { error: `教务数据抓取失败: ${e.message}` })
    }
  }

  return json(res, 404, { error: 'not found' })
}

// ---- 服务器 ----
const server = http.createServer(async (req, res) => {
  const url = new URL(req.url, `http://${req.headers.host}`)
  const pathname = decodeURIComponent(url.pathname)
  try {
    if (pathname.startsWith('/api/')) {
      await handleApi(req, res, pathname, url)
    } else {
      if (req.method !== 'GET' && req.method !== 'HEAD') return json(res, 405, { error: 'method not allowed' })
      serveStatic(req, res, pathname)
    }
  } catch (e) {
    console.error(`[error] ${pathname}: ${e.message}`)
    if (!res.headersSent) json(res, 500, { error: '服务器内部错误' })
  }
})

if (!fs.existsSync(path.join(STATIC_DIR, 'index.html'))) {
  console.log('[static] 未找到前端构建产物（public/index.html），仅提供 API（本地开发请用 vite dev + 代理）')
}

server.listen(PORT, HOST, () => {
  console.log(`class-tools server listening on http://${HOST}:${PORT}`)
  console.log(`  feishu: ${feishuConfigured() ? 'configured' : 'not configured'} | dev-login: ${IS_DEV ? 'enabled' : 'disabled'}`)
})
