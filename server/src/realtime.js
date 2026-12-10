import { WebSocketServer, WebSocket } from 'ws'
import { verifyToken } from './auth.js'
import { all, get, run } from './db.js'
import { id, now, publicUser } from './util.js'

/** userId -> Set<WebSocket> */
const sockets = new Map()
/** WebSocket -> { userId, callId } */
const meta = new WeakMap()

const friendIds = (userId) => {
  const rows = all(
    `SELECT a, b FROM friendships WHERE status = 'accepted' AND (a = ? OR b = ?)`,
    userId,
    userId,
  )
  return rows.map((r) => (r.a === userId ? r.b : r.a))
}

export const isOnline = (userId) => (sockets.get(userId)?.size || 0) > 0

export function onlineIds() {
  return [...sockets.entries()].filter(([, set]) => set.size > 0).map(([uid]) => uid)
}

export function notify(userId, payload) {
  const set = sockets.get(userId)
  if (!set) return
  const data = JSON.stringify(payload)
  for (const ws of set) {
    if (ws.readyState === WebSocket.OPEN) ws.send(data)
  }
}

function broadcastPresence(userId, online) {
  for (const friendId of friendIds(userId)) {
    notify(friendId, { op: 'presence', userId, online })
  }
}

function relayAudio(ws, buffer) {
  const info = meta.get(ws)
  if (!info?.callId) return
  const call = get('SELECT * FROM calls WHERE id = ?', info.callId)
  if (!call || !call.started_at) return
  const partnerId = call.from_id === info.userId ? call.to_id : call.from_id
  const set = sockets.get(partnerId)
  if (!set) return
  for (const target of set) {
    if (target.readyState === WebSocket.OPEN) target.send(buffer, { binary: true })
  }
}

function attachCall(ws, userId, callId) {
  const info = meta.get(ws) || {}
  meta.set(ws, { ...info, userId, callId })
}

function endCall(call, status = 'ended') {
  const endedAt = now()
  const seconds = Math.max(0, Math.round((endedAt - call.started_at) / 1000))
  run('UPDATE calls SET status = ?, ended_at = ? WHERE id = ?', status, endedAt, call.id)
  if (call.started_at) {
    const messageId = id('m')
    const text = status === 'declined' ? 'Звонок отклонён' : 'Звонок'
    run(
      `INSERT INTO messages (id, friendship_id, sender_id, type, text, meta, sentiment, created_at)
       VALUES (?, ?, ?, 'call', ?, ?, 0, ?)`,
      messageId,
      call.friendship_id,
      call.from_id,
      text,
      JSON.stringify({ durationMs: seconds * 1000, callStatus: status, callSeconds: seconds }),
      endedAt,
    )
    const message = get('SELECT * FROM messages WHERE id = ?', messageId)
    for (const userId of [call.from_id, call.to_id]) {
      notify(userId, { op: 'message', friendshipId: call.friendship_id, message })
    }
  }
  return seconds
}

export function initRealtime(server) {
  const wss = new WebSocketServer({ server, path: '/ws' })

  wss.on('connection', (ws, req) => {
    let url
    try {
      url = new URL(req.url, 'http://localhost')
    } catch {
      return ws.close(4000, 'bad request')
    }
    const userId = verifyToken(url.searchParams.get('token'))
    if (!userId) return ws.close(4001, 'unauthorized')

    if (!sockets.has(userId)) sockets.set(userId, new Set())
    sockets.get(userId).add(ws)
    meta.set(ws, { userId })

    const online = friendIds(userId).filter(isOnline)
    ws.send(JSON.stringify({ op: 'ready', online }))
    broadcastPresence(userId, true)

    ws.on('message', (data, isBinary) => {
      if (isBinary) return relayAudio(ws, data)
      let event
      try {
        event = JSON.parse(data.toString())
      } catch {
        return
      }
      handle(ws, userId, event)
    })

    ws.on('close', () => {
      const set = sockets.get(userId)
      if (set) {
        set.delete(ws)
        if (set.size === 0) sockets.delete(userId)
      }
      const info = meta.get(ws)
      if (info?.callId) {
        const call = get('SELECT * FROM calls WHERE id = ?', info.callId)
        if (call && call.started_at && call.status === 'accepted') {
          const seconds = endCall(call)
          for (const uid of [call.from_id, call.to_id]) {
            notify(uid, { op: 'call_ended', callId: call.id, seconds })
          }
        }
      }
      if (!isOnline(userId)) broadcastPresence(userId, false)
    })
  })

  return wss
}

function handle(ws, userId, event) {
  if (!event || typeof event.op !== 'string') return

  if (event.op === 'ping') {
    ws.send(JSON.stringify({ op: 'pong' }))
    return
  }

  if (event.op === 'typing') {
    const f = get('SELECT * FROM friendships WHERE id = ?', event.friendshipId)
    if (!f || ![f.a, f.b].includes(userId)) return
    const partner = f.a === userId ? f.b : f.a
    notify(partner, { op: 'typing', friendshipId: f.id, from: userId })
    return
  }

  if (event.op === 'call_invite') {
    const f = get('SELECT * FROM friendships WHERE id = ? AND status = ?', event.friendshipId, 'accepted')
    if (!f || ![f.a, f.b].includes(userId)) return
    const partnerId = f.a === userId ? f.b : f.a
    const callId = id('c')
    run(
      `INSERT INTO calls (id, friendship_id, from_id, to_id, status, started_at)
       VALUES (?, ?, ?, ?, 'ringing', 0)`,
      callId,
      f.id,
      userId,
      partnerId,
    )
    attachCall(ws, userId, callId)
    const caller = get('SELECT * FROM users WHERE id = ?', userId)
    notify(partnerId, {
      op: 'call_invite',
      callId,
      friendshipId: f.id,
      from: publicUser(caller),
    })
    ws.send(JSON.stringify({ op: 'call_ringing', callId }))
    return
  }

  if (event.op === 'call_accept') {
    const call = get('SELECT * FROM calls WHERE id = ?', event.callId)
    if (!call || call.to_id !== userId || call.status !== 'ringing') return
    run('UPDATE calls SET status = ?, started_at = ? WHERE id = ?', 'accepted', now(), call.id)
    attachCall(ws, userId, call.id)
    for (const uid of [call.from_id, call.to_id]) {
      notify(uid, { op: 'call_accepted', callId: call.id })
    }
    return
  }

  if (event.op === 'call_decline') {
    const call = get('SELECT * FROM calls WHERE id = ?', event.callId)
    if (!call || call.to_id !== userId || call.status !== 'ringing') return
    run('UPDATE calls SET status = ?, ended_at = ? WHERE id = ?', 'declined', now(), call.id)
    notify(call.from_id, { op: 'call_declined', callId: call.id })
    notify(call.to_id, { op: 'call_declined', callId: call.id })
    return
  }

  if (event.op === 'call_end') {
    const call = get('SELECT * FROM calls WHERE id = ?', event.callId)
    if (!call || ![call.from_id, call.to_id].includes(userId)) return
    if (call.status !== 'accepted' && call.status !== 'ringing') return
    const seconds = endCall(call, call.status === 'ringing' ? 'canceled' : 'ended')
    for (const uid of [call.from_id, call.to_id]) {
      notify(uid, { op: 'call_ended', callId: call.id, seconds })
    }
  }
}
