// ============================================================
// 广西电力职业技术学院 CAS 统一认证登录（服务端模块化）
// 加密流程已逆向验证（2026-12-01）：
//   encryptPassword(plain, salt) =
//     AES-128-CBC(randomString(64) + password, key=salt, iv=randomString(16), Pkcs7)
// 成功标志：Cookie 出现 CASTGC
// ============================================================
import crypto from 'node:crypto'
import { createJar, fetchFollow } from './httpx.js'

const AES_CHARS = 'ABCDEFGHJKMNPQRSTWXYZabcdefhijkmnprstwxyz2345678'
const CAS_BASE = 'https://ids.gxdlxy.com'
const PORTAL_BASE = 'https://my.gxdlxy.com'
const SERVICE = `${PORTAL_BASE}/login?portalService=https%3A%2F%2Fmy.gxdlxy.com%2Findex.html%23%2F`
const LOGIN_URL = `${CAS_BASE}/authserver/login?service=${SERVICE}`

const randStr = (n) => [...crypto.randomBytes(n)].map((b) => AES_CHARS[b % AES_CHARS.length]).join('')

/** 复刻教务前端 encrypt.js 的密码加密 */
export function encryptPassword(plain, salt) {
  if (!salt) return plain
  const prefix = randStr(64)
  const iv = Buffer.from(randStr(16), 'utf-8')
  const key = Buffer.from(salt, 'utf-8')
  const pt = Buffer.from(prefix + plain, 'utf-8')
  const padLen = 16 - (pt.length % 16)
  const padded = Buffer.concat([pt, Buffer.alloc(padLen, padLen)])
  const cipher = crypto.createCipheriv('aes-128-cbc', key, iv)
  cipher.setAutoPadding(false)
  return Buffer.concat([cipher.update(padded), cipher.final()]).toString('base64')
}

function extract(html, id) {
  const m1 = html.match(new RegExp(`name="${id}"[^>]*value="([^"]*)"`))
  if (m1) return m1[1]
  const m2 = html.match(new RegExp(`id="${id}"[^>]*value="([^"]*)"`))
  return m2 ? m2[1] : ''
}

const extractSalt = (html) => (html.match(/id="pwdEncryptSalt"[^>]*value="([^"]*)"/) || [])[1] || ''

function extractExecution(html) {
  const block = html.match(/cllt[^>]*value="userNameLogin"[\s\S]*?<\/form>/)
  if (block) {
    const m = block[0].match(/name="execution"[^>]*value="([^"]*)"/)
    if (m) return m[1]
  }
  const m = html.match(/id="execution"[^>]*value="([^"]*)"/)
  return m ? m[1] : ''
}

/**
 * CAS 账密登录。
 * 成功 → { ok: true, jar }（jar 含 CASTGC 与会话 Cookie，可直接访问教务）
 * 失败 → { ok: false, error, needCaptcha }
 */
export async function casLogin({ username, password, captcha = '' }) {
  const jar = createJar()

  // Step 1: 登录页（取 salt / execution）
  const page = await fetchFollow(LOGIN_URL, { jar })
  const salt = extractSalt(page.body)
  const execution = extractExecution(page.body)
  if (!execution) return { ok: false, error: '登录页解析失败（execution 缺失）', needCaptcha: false }

  // Step 2: 提交登录
  const postData = new URLSearchParams({
    username,
    password: encryptPassword(password, salt),
    captcha,
    execution,
    _eventId: 'submit',
    cllt: 'userNameLogin',
    dllt: 'generalLogin',
    lt: '',
    uuid: '',
    rememberMe: 'true',
    rmShown: '1',
  }).toString()

  const res = await fetchFollow(`${CAS_BASE}/authserver/login`, {
    method: 'POST',
    body: postData,
    jar,
    headers: {
      'Content-Type': 'application/x-www-form-urlencoded;charset=UTF-8',
      Referer: LOGIN_URL,
      Origin: CAS_BASE,
    },
  })

  if (jar.cookies.CASTGC) return { ok: true, jar }

  const body = res.body || ''
  let error = '登录失败（用户名或密码错误？）'
  let needCaptcha = false
  if (/验证码|captcha/i.test(body)) {
    error = '需要验证码或验证码错误'
    needCaptcha = true
  } else if (/密码.*错误|Invalid credentials|认证失败/.test(body)) {
    error = '学号或密码错误'
  } else if (/improveInfo/.test(body)) {
    error = 'CAS 要求完善信息（首次登录），请先在教务/门户完成'
  }
  return { ok: false, error, needCaptcha }
}
