import { Router } from 'express'
import { auth } from '../auth.js'
import { all, get, run } from '../db.js'
import { bad, conflict, notFound, wrap } from '../errors.js'
import { giftInstance } from '../economy.js'
import { saveFile, upload } from '../files.js'
import {
  byId,
  createRequest,
  listFor,
  partnerIdOf,
  requireFriend,
  view,
} from '../friendship.js'
import { messageView, sendFile, sendText } from '../messaging.js'
import { isOnline, notify } from '../realtime.js'
import { now, publicUser } from '../util.js'

const router = Router()
router.use(auth)

const userOf = (userId) => publicUser(get('SELECT * FROM users WHERE id = ?', userId))

router.get(
  '/',
  wrap(async (req, res) => {
    const friends = listFor(req.userId).map((f) => ({ ...f, online: isOnline(f.user.id) }))
    const pending = all(
      `SELECT * FROM friendships WHERE status = 'pending' AND (a = ? OR b = ?) ORDER BY created_at DESC`,
      req.userId,
      req.userId,
    )
    const incoming = pending
      .filter((f) => f.requested_by !== req.userId)
      .map((f) => ({ friendshipId: f.id, from: userOf(f.requested_by), at: f.created_at }))
    const outgoing = pending
      .filter((f) => f.requested_by === req.userId)
      .map((f) => ({
        friendshipId: f.id,
        to: userOf(f.a === req.userId ? f.b : f.a),
        at: f.created_at,
      }))
    res.json({ friends, requests: { incoming, outgoing } })
  }),
)

router.post(
  '/request',
  wrap(async (req, res) => {
    const username = String(req.body?.username || '').trim().toLowerCase().replace(/^@/, '')
    if (!username) throw bad('Укажите логин друга', 'USERNAME')
    const target = get('SELECT * FROM users WHERE username = ?', username)
    if (!target) throw notFound('Пользователь не найден', 'NO_USER')
    if (target.id === req.userId) throw bad('Нельзя добавить себя', 'SELF')

    const result = createRequest(req.userId, target.id)
    if (result.autoAccepted) {
      notify(target.id, { op: 'friend_accepted', friendshipId: result.friendship.id })
      return res.json({
        friend: view(result.friendship, req.userId),
        autoAccepted: true,
      })
    }
    notify(target.id, {
      op: 'friend_request',
      friendshipId: result.friendship.id,
      from: userOf(req.userId),
    })
    res.json({
      request: {
        friendshipId: result.friendship.id,
        to: target ? userOf(target.id) : null,
        at: result.friendship.created_at,
      },
    })
  }),
)

router.post(
  '/accept',
  wrap(async (req, res) => {
    const friendshipId = String(req.body?.friendshipId || '')
    const f = byId(friendshipId)
    if (!f) throw notFound('Запрос не найден', 'NO_FRIENDSHIP')
    if (f.requested_by === req.userId) throw conflict('Это ваш собственный запрос', 'SELF')
    if (![f.a, f.b].includes(req.userId)) throw conflict('Это не ваш запрос', 'FORBIDDEN')
    if (f.status === 'accepted') return res.json({ friend: view(f, req.userId) })
    if (f.status !== 'pending') throw conflict('Запрос уже неактуален', 'STATE')

    run('UPDATE friendships SET status = ? WHERE id = ?', 'accepted', f.id)
    const fresh = byId(f.id)
    for (const uid of [fresh.a, fresh.b]) {
      notify(uid, { op: 'friend_accepted', friendshipId: fresh.id })
    }
    res.json({ friend: view(fresh, req.userId) })
  }),
)

router.post(
  '/decline',
  wrap(async (req, res) => {
    const friendshipId = String(req.body?.friendshipId || '')
    const f = byId(friendshipId)
    if (!f) throw notFound('Запрос не найден', 'NO_FRIENDSHIP')
    if (![f.a, f.b].includes(req.userId)) throw conflict('Это не ваш запрос', 'FORBIDDEN')
    run('UPDATE friendships SET status = ? WHERE id = ?', 'declined', f.id)
    res.json({ ok: true })
  }),
)

router.delete(
  '/:id',
  wrap(async (req, res) => {
    const f = requireFriend(req.params.id, req.userId)
    run('DELETE FROM friendships WHERE id = ?', f.id)
    for (const uid of [f.a, f.b]) {
      notify(uid, { op: 'friend_removed', friendshipId: f.id })
    }
    res.json({ ok: true })
  }),
)

router.get(
  '/:id',
  wrap(async (req, res) => {
    const f = requireFriend(req.params.id, req.userId)
    const friendId = partnerIdOf(f, req.userId)
    const gifts = all(
      `SELECT * FROM gifts WHERE friendship_id = ? ORDER BY created_at DESC`,
      f.id,
    ).map((g) => giftInstance(g, req.userId))
    const stats = {
      pos: f.pos,
      neg: f.neg,
      sent: f.a === req.userId ? f.pos_a + f.neg_a : f.pos_b + f.neg_b,
      received: f.a === req.userId ? f.pos_b + f.neg_b : f.pos_a + f.neg_a,
      msgs: f.msgs,
    }
    res.json({ friend: { ...view(f, req.userId), online: isOnline(friendId) }, gifts, stats })
  }),
)

router.get(
  '/:id/messages',
  wrap(async (req, res) => {
    const f = requireFriend(req.params.id, req.userId)
    const before = Number(req.query.before) || now() + 1
    const limit = Math.min(100, Math.max(1, Number(req.query.limit) || 50))
    const rows = all(
      `SELECT * FROM messages WHERE friendship_id = ? AND created_at < ?
       ORDER BY created_at DESC LIMIT ?`,
      f.id,
      before,
      limit,
    )
    rows.reverse()
    res.json({ messages: rows.map(messageView), friend: view(f, req.userId) })
  }),
)

router.post(
  '/:id/messages',
  wrap(async (req, res) => {
    const result = sendText(req.userId, req.params.id, req.body?.text)
    res.json(result)
  }),
)

router.post(
  '/:id/upload',
  upload.single('file'),
  wrap(async (req, res) => {
    const f = requireFriend(req.params.id, req.userId)
    const kind = String(req.body?.kind || 'file')
    if (!['image', 'video', 'voice', 'file'].includes(kind)) throw bad('Неизвестный тип', 'KIND')
    const meta = saveFile(req.userId, req.file, kind)
    const result = sendFile(req.userId, f.id, {
      kind,
      file: meta,
      text: req.body?.text,
      durationMs: req.body?.durationMs,
    })
    res.json(result)
  }),
)

export default router
