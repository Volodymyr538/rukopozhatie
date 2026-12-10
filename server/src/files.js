import fs from 'node:fs'
import path from 'node:path'
import crypto from 'node:crypto'
import multer from 'multer'
import { MAX_UPLOAD, UPLOAD_DIR } from './config.js'
import { get, run } from './db.js'
import { bad } from './errors.js'
import { id, now } from './util.js'

const ALLOWED = new Set(['image', 'video', 'voice', 'file'])

const storage = multer.diskStorage({
  destination: (req, file, cb) => cb(null, UPLOAD_DIR),
  filename: (req, file, cb) => {
    const ext = path.extname(file.originalname || '').slice(0, 10).replace(/[^a-zA-Z0-9.]/g, '')
    cb(null, `${crypto.randomUUID()}${ext}`)
  },
})

export const upload = multer({ storage, limits: { fileSize: MAX_UPLOAD } })

export function saveFile(ownerId, file, kind) {
  if (!file) throw bad('Файл не получен', 'NO_FILE')
  if (!ALLOWED.has(kind)) throw bad('Неизвестный тип вложения', 'KIND')
  const fileId = id('fl')
  const mime = file.mimetype || 'application/octet-stream'
  run(
    'INSERT INTO files (id, owner_id, name, mime, size, path, created_at) VALUES (?, ?, ?, ?, ?, ?, ?)',
    fileId,
    ownerId,
    String(file.originalname || 'file').slice(0, 200),
    mime,
    file.size,
    file.filename,
    now(),
  )
  return { id: fileId, name: file.originalname, mime, size: file.size }
}

export function fileView(row) {
  if (!row) return null
  return {
    id: row.id,
    name: row.name,
    mime: row.mime,
    size: row.size,
    url: `/files/${row.id}`,
  }
}

export function findFile(fileId) {
  return get('SELECT * FROM files WHERE id = ?', fileId)
}

export function filePath(row) {
  return path.join(UPLOAD_DIR, row.path)
}

export function removeFile(row) {
  try {
    fs.unlinkSync(filePath(row))
  } catch {
    /* ignore */
  }
}
