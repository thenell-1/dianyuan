// ============================================================
// 飞书 OAuth 登录（网页应用授权码流程）
// v2 token 接口 + v1 user_info（跨端通用：web 与未来 app 用同一套）
// ============================================================
import { fetchJson } from './httpx.js'

const AUTHORIZE = 'https://accounts.feishu.cn/open-apis/authen/v1/authorize'
const TOKEN = 'https://open.feishu.cn/open-apis/authen/v2/oauth/token'
const USER_INFO = 'https://open.feishu.cn/open-apis/authen/v1/user_info'

export function feishuConfig() {
  return {
    appId: process.env.FEISHU_APP_ID || '',
    appSecret: process.env.FEISHU_APP_SECRET || '',
    redirectUri: process.env.FEISHU_REDIRECT_URI || '',
  }
}

export function feishuConfigured() {
  const c = feishuConfig()
  return Boolean(c.appId && c.appSecret)
}

export function authorizeUrl(state, redirectUri) {
  const c = feishuConfig()
  const q = new URLSearchParams({
    app_id: c.appId,
    redirect_uri: redirectUri,
    response_type: 'code',
    state,
  })
  return `${AUTHORIZE}?${q}`
}

/** 授权码换 user_access_token（v2 接口） */
export async function exchangeCode(code, redirectUri) {
  const c = feishuConfig()
  const { status, json } = await fetchJson(TOKEN, {
    method: 'POST',
    body: {
      grant_type: 'authorization_code',
      client_id: c.appId,
      client_secret: c.appSecret,
      code,
      redirect_uri: redirectUri,
    },
  })
  const token = json?.access_token || json?.data?.access_token
  if (status !== 200 || !token) {
    throw new Error(`飞书 token 交换失败: ${json?.msg || json?.error_description || status}`)
  }
  return token
}

/** 获取当前用户身份（open_id + 姓名） */
export async function getUserInfo(userAccessToken) {
  const { status, json } = await fetchJson(USER_INFO, {
    headers: { Authorization: `Bearer ${userAccessToken}` },
  })
  const data = json?.data
  if (status !== 200 || !data?.open_id) {
    throw new Error(`飞书用户信息获取失败: ${json?.msg || status}`)
  }
  return { openId: data.open_id, name: data.name || '' }
}
