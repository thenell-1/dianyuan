// ============================================================
// 共享 HTTP 客户端：带 Cookie jar 的重定向 fetch（零依赖）
// 教务系统证书链不规范 → rejectUnauthorized: false
// Cookie 不区分域（与已验证的 cas-login.js 行为一致）
// ============================================================
import https from 'node:https'
import http from 'node:http'

const HEADERS = {
  'User-Agent':
    'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36',
  Accept: 'text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8',
  'Accept-Language': 'zh-CN,zh;q=0.9',
}

export function createJar(initial = {}) {
  return { cookies: { ...initial } }
}

export function jarHeader(jar) {
  return Object.entries(jar.cookies)
    .map(([k, v]) => `${k}=${v}`)
    .join('; ')
}

function updateCookies(jar, setCookieList) {
  for (const raw of setCookieList || []) {
    for (const piece of raw.split(',')) {
      const kv = piece.trim().split(';')[0]
      const eq = kv.indexOf('=')
      if (eq > 0) jar.cookies[kv.substring(0, eq)] = kv.substring(eq + 1)
    }
  }
}

/**
 * 发起请求并跟随重定向（301/302/303/307/308），全程把 Set-Cookie 写回 jar。
 * 返回 { status, body, headers, url }
 */
export function fetchFollow(url, opts = {}) {
  const { method = 'GET', body = null, headers = {}, jar, maxRedirects = 10, timeoutMs = 30000 } = opts
  return new Promise((resolve, reject) => {
    const u = new URL(url)
    const lib = u.protocol === 'https:' ? https : http
    const req = lib.request(
      {
        method,
        hostname: u.hostname,
        port: u.port || (u.protocol === 'https:' ? 443 : 80),
        path: u.pathname + u.search,
        family: 4, // 校园网域名 AAAA 记录不可达时 IPv6 优先会挂起，强制 IPv4
        headers: { ...HEADERS, ...(jar ? { Cookie: jarHeader(jar) } : {}), ...headers },
        rejectUnauthorized: false,
      },
      (res) => {
        updateCookies(jar, res.headers['set-cookie'])
        const chunks = []
        res.on('data', (c) => chunks.push(c))
        res.on('end', () => {
          const buf = Buffer.concat(chunks)
          const loc = res.headers.location
          if (res.statusCode >= 300 && res.statusCode < 400 && loc && maxRedirects > 0) {
            const next = new URL(loc, url).href
            const nextMethod = res.statusCode === 303 || ([301, 302].includes(res.statusCode) && method === 'POST') ? 'GET' : method
            fetchFollow(next, { ...opts, method: nextMethod, body: nextMethod === 'GET' ? null : body, maxRedirects: maxRedirects - 1 })
              .then(resolve)
              .catch(reject)
            return
          }
          resolve({ status: res.statusCode, body: buf.toString('utf8'), bodyBuffer: buf, headers: res.headers, url })
        })
      },
    )
    req.setTimeout(timeoutMs, () => req.destroy(new Error('请求超时')))
    req.on('error', reject)
    req.end(body)
  })
}

/** 用 Node 20 内置 fetch 调用普通 JSON API（飞书开放平台等，无 cookie 需求） */
export async function fetchJson(url, { method = 'GET', headers = {}, body } = {}) {
  const res = await fetch(url, {
    method,
    headers: { 'Content-Type': 'application/json', ...headers },
    body: body == null ? undefined : JSON.stringify(body),
  })
  const json = await res.json().catch(() => ({}))
  return { status: res.status, json }
}
