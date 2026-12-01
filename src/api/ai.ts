import type { AiConfig } from '../types'

/**
 * F9 AI 能力接入（方案 §4.4）：OpenAI 兼容接口，
 * Base URL / API Key / 模型名均可配置（DeepSeek、通义千问、Kimi、智谱、OpenAI 等）。
 * 隐私边界：仅在用户主动触发时发送待办文本至所选服务商。
 */
export interface ChatMessage {
  role: 'system' | 'user' | 'assistant'
  content: string
}

export async function chatCompletion(cfg: AiConfig, messages: ChatMessage[]): Promise<string> {
  const url = cfg.baseUrl.replace(/\/+$/, '') + '/chat/completions'
  const res = await fetch(url, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      Authorization: `Bearer ${cfg.apiKey}`,
    },
    body: JSON.stringify({ model: cfg.model, messages, temperature: 0.3 }),
  })
  if (!res.ok) {
    const text = await res.text().catch(() => '')
    throw new Error(`接口返回 ${res.status}：${text.slice(0, 200)}`)
  }
  const data = (await res.json()) as {
    choices?: Array<{ message?: { content?: string } }>
  }
  return data.choices?.[0]?.message?.content?.trim() ?? ''
}
