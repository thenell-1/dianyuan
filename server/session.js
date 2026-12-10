// ============================================================
// 会话签发与校验：JWT HS256 + httpOnly Cookie
// 零依赖实现（Node 20 内置 crypto）
// ============================================================
import crypto from 'node:crypto'

const b64url = (buf) => Buffer.from(buf).toString('base64url')
const COOKIE_NAME = 'ct_session'
const MAX_AGE_S = 7 * 24 * 3600 // 7 天

function hmac(data, key) {
  return crypto.createHmac('sha256', key).update(data).digest('base64url')
}

/** 签发 session token：payload = { oid, exp } */
export function signSession(openId, sessionKey) {
  const header = b64url(JSON.stringify({ alg: 'HS256', typ: 'JWT' }))
  const payload = b64url(JSON.stringify({ oid: openId, exp: Math.floor(Date.now() / 1000) + MAX_AGE_S }))
  const sig = hmac(`${header}.${payload}`, sessionKey)
  return `${header}.${payload}.${sig}`
}

/** 校验 session token，有效返回 openId，否则 null */
export function verifySession(token, sessionKey) {
  if (!token) return null
  const parts = token.split('.')
  if (parts.length !== 3) return null
  const [header, payload, sig] = parts
  const expect = hmac(`${header}.${payload}`, sessionKey)
  // 恒定时间比较，防时序攻击
  const a = Buffer.from(sig)
  const b = Buffer.from(expect)
  if (a.length !== b.length || !crypto.timingSafeEqual(a, b)) return null
  try {
    const data = JSON.parse(Buffer.from(payload, 'base64url').toString('utf8'))
    if (!data.oid || typeof data.exp !== 'number' || data.exp < Math.floor(Date.now() / 1000)) return null
    return data.oid
  } catch {
    return null
  }
}

/** 从请求头解析 Cookie */
export function parseCookies(req) {
  const out = {}
  const raw = req.headers.cookie || ''
  for (const kv of raw.split(';')) {
    const idx = kv.indexOf('=')
    if (idx > 0) out[kv.slice(0, idx).trim()] = kv.slice(idx + 1).trim()
  }
  return out
}

/** 写 Set-Cookie 响应头（登录/登出共用） */
export function sessionCookie(token, secure) {
  if (!token) {
    // 登出：立即过期
    return `${COOKIE_NAME}=; Path=/; HttpOnly; SameSite=Lax; Max-Age=0${secure ? '; Secure' : ''}`
  }
  return `${COOKIE_NAME}=${token}; Path=/; HttpOnly; SameSite=Lax; Max-Age=${MAX_AGE_S}${secure ? '; Secure' : ''}`
}

export { COOKIE_NAME }
