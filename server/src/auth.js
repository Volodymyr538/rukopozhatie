import crypto from 'node:crypto'
import { SECRET, TOKEN_TTL } from './config.js'
import { get } from './db.js'
import { publicUser } from './util.js'

const b64 = (buf) => Buffer.from(buf).toString('base64url')

export function hashPassword(password) {
  const salt = crypto.randomBytes(16).toString('hex')
  const hash = crypto.scryptSync(password, salt, 32).toString('hex')
  return `${salt}:${hash}`
}

export function verifyPassword(password, stored) {
  const [salt, hash] = String(stored).split(':')
  if (!salt || !hash) return false
  const candidate = crypto.scryptSync(password, salt, 32)
  const expected = Buffer.from(hash, 'hex')
  return candidate.length === expected.length && crypto.timingSafeEqual(candidate, expected)
}

export function signToken(userId) {
  const payload = b64(JSON.stringify({ u: userId, exp: Date.now() + TOKEN_TTL }))
  const sig = crypto.createHmac('sha256', SECRET).update(payload).digest('base64url')
  return `${payload}.${sig}`
}

export function verifyToken(token) {
  if (!token || typeof token !== 'string') return null
  const [payload, sig] = token.split('.')
  if (!payload || !sig) return null
  const expected = crypto.createHmac('sha256', SECRET).update(payload).digest('base64url')
  const a = Buffer.from(sig)
  const b = Buffer.from(expected)
  if (a.length !== b.length || !crypto.timingSafeEqual(a, b)) return null
  try {
    const data = JSON.parse(Buffer.from(payload, 'base64url').toString('utf8'))
    if (!data.u || !data.exp || data.exp < Date.now()) return null
    return data.u
  } catch {
    return null
  }
}

export function auth(req, res, next) {
  const header = req.headers.authorization || ''
  const token = header.startsWith('Bearer ') ? header.slice(7) : req.query.token
  const userId = verifyToken(token)
  if (!userId) return res.status(401).json({ error: 'Нужна авторизация', code: 'AUTH' })
  const user = get('SELECT * FROM users WHERE id = ?', userId)
  if (!user) return res.status(401).json({ error: 'Аккаунт не найден', code: 'AUTH' })
  req.userId = userId
  req.user = user
  req.publicUser = publicUser(user)
  next()
}
