// ============================================================
// 教务凭据加密 blob：AES-256-GCM
// payload = JSON { oid, sid, pwd, ts }
//   oid  = 绑定的飞书 open_id（解密后与 session 比对，防 blob 挪用）
//   sid  = 教务学号
//   pwd  = 教务密码
// blob 格式：v1.<base64url(iv)>.<base64url(tag)>.<base64url(ciphertext)>
// 密钥仅存于服务端环境变量（BLOB_KEY，32 字节 base64），浏览器只持有密文
// ============================================================
import crypto from 'node:crypto'

function loadKey() {
  const raw = process.env.BLOB_KEY
  if (!raw) throw new Error('BLOB_KEY 未配置')
  const key = Buffer.from(raw, 'base64')
  if (key.length !== 32) throw new Error('BLOB_KEY 必须是 32 字节的 base64')
  return key
}

export function encryptBlob(payload, keyBuf) {
  const key = keyBuf ?? loadKey()
  const iv = crypto.randomBytes(12)
  const cipher = crypto.createCipheriv('aes-256-gcm', key, iv)
  const pt = Buffer.from(JSON.stringify(payload), 'utf8')
  const ct = Buffer.concat([cipher.update(pt), cipher.final()])
  const tag = cipher.getAuthTag()
  return `v1.${iv.toString('base64url')}.${tag.toString('base64url')}.${ct.toString('base64url')}`
}

/** 解密 blob，失败抛异常；成功返回 payload（含 oid/sid/pwd） */
export function decryptBlob(blob, keyBuf) {
  const key = keyBuf ?? loadKey()
  const parts = String(blob || '').split('.')
  if (parts.length !== 4 || parts[0] !== 'v1') throw new Error('blob 格式无效')
  const iv = Buffer.from(parts[1], 'base64url')
  const tag = Buffer.from(parts[2], 'base64url')
  const ct = Buffer.from(parts[3], 'base64url')
  const decipher = crypto.createDecipheriv('aes-256-gcm', key, iv)
  decipher.setAuthTag(tag)
  const pt = Buffer.concat([decipher.update(ct), decipher.final()])
  return JSON.parse(pt.toString('utf8'))
}

/** 生成随机密钥（base64，32 字节）——部署时 build.sh 兜底生成用 */
export function randomKey() {
  return crypto.randomBytes(32).toString('base64')
}
