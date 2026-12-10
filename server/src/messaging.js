import { get, run } from './db.js'
import { award } from './economy.js'
import { bad } from './errors.js'
import { fileView } from './files.js'
import { byId, partnerIdOf, registerMessage, requireFriend, view } from './friendship.js'
import { notify } from './realtime.js'
import { analyze } from './sentiment.js'
import { id, now } from './util.js'

export function messageView(row) {
  const file = row.file_id ? get('SELECT * FROM files WHERE id = ?', row.file_id) : null
  let meta = null
  if (row.meta) {
    try {
      meta = JSON.parse(row.meta)
    } catch {
      meta = null
    }
  }
  return {
    id: row.id,
    friendshipId: row.friendship_id,
    senderId: row.sender_id,
    type: row.type,
    text: row.text,
    file: fileView(file),
    meta,
    sentiment: row.sentiment,
    createdAt: row.created_at,
  }
}

export function insertMessage({ friendshipId, senderId, type, text = '', fileId = null, meta = null, sentiment = 0 }) {
  const messageId = id('m')
  run(
    `INSERT INTO messages (id, friendship_id, sender_id, type, text, file_id, meta, sentiment, created_at)
     VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)`,
    messageId,
    friendshipId,
    senderId,
    type,
    String(text || '').slice(0, 4000),
    fileId,
    meta ? JSON.stringify(meta) : null,
    sentiment,
    now(),
  )
  return get('SELECT * FROM messages WHERE id = ?', messageId)
}

export function push(friendshipId, message) {
  const f = byId(friendshipId)
  for (const uid of [f.a, f.b]) {
    notify(uid, { op: 'message', friendshipId, message: messageView(message) })
  }
}

export function sendText(userId, friendshipId, text) {
  const f = requireFriend(friendshipId, userId)
  const trimmed = String(text || '').trim()
  if (!trimmed) throw bad('Сообщение пустое', 'EMPTY')
  return deliver(f, userId, {
    type: 'text',
    text: trimmed,
    sentiment: analyze(trimmed).score,
  })
}

export function sendFile(userId, friendshipId, { kind, file, text = '', durationMs = 0 }) {
  const f = requireFriend(friendshipId, userId)
  const dims = durationMs ? { durationMs: Number(durationMs), kind } : { kind }
  return deliver(f, userId, {
    type: kind,
    text: String(text || '').trim(),
    fileId: file.id,
    meta: dims,
    sentiment: 0.2,
  })
}

/**
 * Shared pipeline: persists message, updates chemistry, maybe bumps the streak.
 */
function deliver(f, userId, payload) {
  const message = insertMessage({
    friendshipId: f.id,
    senderId: userId,
    type: payload.type,
    text: payload.text,
    fileId: payload.fileId,
    meta: payload.meta,
    sentiment: payload.sentiment,
  })

  const { delta, streakBump } = registerMessage(f, userId, payload.sentiment || 0)
  let points = 0

  if (streakBump?.bumped) {
    points = award(userId, streakBump.points, 'streak', {
      friendshipId: f.id,
      source: 'messages',
    })
    award(partnerIdOf(f, userId), streakBump.points, 'streak', {
      friendshipId: f.id,
      source: 'messages',
    })
    const system = insertMessage({
      friendshipId: f.id,
      senderId: userId,
      type: 'system',
      text: `🔥 Серия дружбы ${streakBump.streak} — вы держитесь вместе`,
      meta: { streak: streakBump.streak, points },
    })
    push(f.id, system)
  }

  push(f.id, message)

  const fresh = byId(f.id)
  return {
    message: messageView(message),
    friend: view(fresh, userId),
    points,
    streakBumped: !!streakBump?.bumped,
    streak: fresh.streak,
    delta,
  }
}
