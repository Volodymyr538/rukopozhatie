import { Router } from 'express'
import { auth } from '../auth.js'
import { get } from '../db.js'
import { wrap } from '../errors.js'
import { partnerIdOf, requireFriend, view } from '../friendship.js'
import {
  accept,
  confirm,
  createOrJoin,
  listSessions,
  serialize,
  submitSamples,
} from '../handshake.js'
import { notify } from '../realtime.js'
import { publicUser } from '../util.js'

const router = Router()
router.use(auth)

function payload(userId, challenge) {
  const f = requireFriend(challenge.friendship_id, userId)
  const partner = publicUser(get('SELECT * FROM users WHERE id = ?', partnerIdOf(f, userId)))
  return {
    challenge: serialize(challenge, userId, f),
    partner,
    friend: view(f, userId),
  }
}

router.post(
  '/start',
  wrap(async (req, res) => {
    const challenge = createOrJoin(req.userId, String(req.body?.friendId || ''))
    const f = requireFriend(challenge.friendship_id, req.userId)
    notify(partnerIdOf(f, req.userId), {
      op: 'handshake_invite',
      challengeId: challenge.id,
      friendshipId: f.id,
    })
    res.json(payload(req.userId, challenge))
  }),
)

router.get(
  '/:id',
  wrap(async (req, res) => {
    const challenge = get('SELECT * FROM challenges WHERE id = ?', req.params.id)
    if (!challenge) return res.status(404).json({ error: 'Не найдено', code: 'NOT_FOUND' })
    res.json(payload(req.userId, challenge))
  }),
)

router.post(
  '/:id/accept',
  wrap(async (req, res) => {
    const challenge = accept(req.userId, req.params.id)
    const f = requireFriend(challenge.friendship_id, req.userId)
    notify(partnerIdOf(f, req.userId), {
      op: 'handshake_update',
      challengeId: challenge.id,
      status: challenge.status,
    })
    res.json(payload(req.userId, challenge))
  }),
)

router.post(
  '/:id/samples',
  wrap(async (req, res) => {
    const challenge = submitSamples(
      req.userId,
      req.params.id,
      req.body?.samples,
      req.body?.energy,
    )
    const f = requireFriend(challenge.friendship_id, req.userId)
    notify(partnerIdOf(f, req.userId), {
      op: 'handshake_update',
      challengeId: challenge.id,
      status: challenge.status,
    })
    res.json(payload(req.userId, challenge))
  }),
)

router.post(
  '/:id/confirm',
  wrap(async (req, res) => {
    const result = confirm(req.userId, req.params.id)
    const f = requireFriend(result.challenge.friendship_id, req.userId)
    for (const uid of [f.a, f.b]) {
      notify(uid, {
        op: result.session ? 'handshake_done' : 'handshake_update',
        challengeId: result.challenge.id,
        status: result.challenge.status,
      })
    }
    res.json({
      ...payload(req.userId, result.challenge),
      session: result.session
        ? {
            id: result.session.id,
            friendshipId: result.session.friendship_id,
            match: result.session.match,
            matchPercent: Math.round((result.session.match || 0) * 100),
            points: result.session.points,
            streak: result.session.streak,
            createdAt: result.session.created_at,
          }
        : null,
      streakBumped: !!result.streak?.bumped,
    })
  }),
)

export default router

export const sessionsRouter = Router()
sessionsRouter.use(auth)
sessionsRouter.get(
  '/',
  wrap(async (req, res) => {
    res.json({ sessions: listSessions(req.userId) })
  }),
)
