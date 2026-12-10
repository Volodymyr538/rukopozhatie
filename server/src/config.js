import fs from 'node:fs'
import path from 'node:path'
import crypto from 'node:crypto'

export const ROOT = path.resolve(import.meta.dirname, '..')
export const DATA_DIR = process.env.DATA_DIR || path.join(ROOT, 'data')
export const UPLOAD_DIR = process.env.UPLOAD_DIR || path.join(ROOT, 'uploads')
export const PORT = Number(process.env.PORT || 8080)
export const TOKEN_TTL = 30 * 24 * 60 * 60 * 1000
export const MAX_UPLOAD = 25 * 1024 * 1024

export const ORIGIN = process.env.ORIGIN || '*'

fs.mkdirSync(DATA_DIR, { recursive: true })
fs.mkdirSync(UPLOAD_DIR, { recursive: true })

function loadSecret() {
  if (process.env.SECRET) return process.env.SECRET
  const file = path.join(DATA_DIR, 'secret')
  if (fs.existsSync(file)) return fs.readFileSync(file, 'utf8').trim()
  const secret = crypto.randomBytes(32).toString('hex')
  fs.writeFileSync(file, secret, { mode: 0o600 })
  return secret
}

export const SECRET = loadSecret()
