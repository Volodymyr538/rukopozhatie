import { Router } from 'express'
import { auth } from '../auth.js'
import { all, get } from '../db.js'
import {
  AMULETS,
  GIFTS,
  PREMIUM,
  balance,
  createGift,
  giftById,
  giftInstance,
  giftsFor,
  premiumTier,
  purchasePremium,
  sellGift,
  upgradeGift,
  useAmulet,
} from '../economy.js'
import { bad, forbidden, notFound, wrap } from '../errors.js'
import { insertMessage, push } from '../messaging.js'
import { notify } from '../realtime.js'

const router = Router()
router.use(auth)

router.get(
  '/shop',
  wrap(async (req, res) => {
    const tier = premiumTier(req.userId)
    res.json({
      balance: balance(req.userId),
      myPremium: tier,
      premium: PREMIUM,
      gifts: GIFTS.map((g) => ({
        ...g,
        locked: g.proOnly && tier !== 'pro',
        lockText: g.proOnly && tier !== 'pro' ? 'Нужна подписка Про' : null,
      })),
      amulets: AMULETS.map((a) => ({
        ...a,
        locked: a.premiumOnly && tier === 'none',
        lockText: a.premiumOnly && tier === 'none' ? 'Нужна подписка' : null,
      })),
      received: giftsFor(req.userId, { received: true }),
    })
  }),
)

router.post(
  '/shop/premium',
  wrap(async (req, res) => {
    const tier = String(req.body?.tier || '')
    const friendshipId = req.body?.forFriendId ? String(req.body.forFriendId) : null
    const result = purchasePremium(req.userId, tier, friendshipId)
    if (friendshipId) {
      const f = get('SELECT * FROM friendships WHERE id = ?', friendshipId)
      if (f) {
        const message = insertMessage({
          friendshipId: f.id,
          senderId: req.userId,
          type: 'system',
          text: `✨ Подписка «${tier === 'pro' ? 'Про' : 'Стандарт'}» подарена другу`,
          meta: { premiumTier: tier },
        })
        push(f.id, message)
        notify(result.forUserId, { op: 'premium', tier })
      }
    }
    res.json(result)
  }),
)

router.post(
  '/shop/gift',
  wrap(async (req, res) => {
    const giftId = String(req.body?.giftId || '')
    const friendshipId = String(req.body?.friendshipId || '')
    const friendship = get('SELECT * FROM friendships WHERE id = ? AND status = ?', friendshipId, 'accepted')
    if (!friendship) throw notFound('Дружба не найдена', 'NO_FRIENDSHIP')
    if (![friendship.a, friendship.b].includes(req.userId)) throw forbidden()

    const toId = friendship.a === req.userId ? friendship.b : friendship.a
    const result = createGift({
      fromId: req.userId,
      toId,
      friendshipId,
      giftId,
      comment: req.body?.comment,
      anonymous: !!req.body?.anonymous,
    })
    const catalog = giftById(giftId)
    const message = insertMessage({
      friendshipId,
      senderId: req.userId,
      type: 'system',
      text: `🎁 ${catalog?.emoji || ''} ${catalog?.name || 'Подарок'}${
        req.body?.comment ? ` — «${String(req.body.comment).slice(0, 120)}»` : ''
      }`,
      meta: { giftId, giftInstanceId: result.gift.id, anonymous: !!req.body?.anonymous },
    })
    push(friendshipId, message)
    notify(toId, { op: 'gift', gift: result.gift })
    res.json({ ok: true, ...result })
  }),
)

router.post(
  '/shop/amulet',
  wrap(async (req, res) => {
    const amuletId = String(req.body?.amuletId || '')
    const friendshipId = req.body?.friendshipId ? String(req.body.friendshipId) : null
    const result = useAmulet(req.userId, amuletId, friendshipId)
    res.json({ ok: true, ...result })
  }),
)

router.post(
  '/gifts/:id/sell',
  wrap(async (req, res) => {
    const row = get('SELECT * FROM gifts WHERE id = ?', req.params.id)
    if (!row) throw notFound('Подарок не найден', 'NO_GIFT')
    const result = sellGift(row, req.userId)
    res.json({ ok: true, ...result })
  }),
)

router.post(
  '/gifts/:id/upgrade',
  wrap(async (req, res) => {
    const row = get('SELECT * FROM gifts WHERE id = ?', req.params.id)
    if (!row) throw notFound('Подарок не найден', 'NO_GIFT')
    if (row.status !== 'active') throw bad('Подарок уже нельзя улучшить', 'GIFT_STATE')
    const result = upgradeGift(row, req.userId)
    res.json({ ok: true, ...result })
  }),
)

router.get(
  '/points',
  wrap(async (req, res) => {
    const history = all(
      'SELECT delta, reason, meta, created_at FROM ledger WHERE user_id = ? ORDER BY created_at DESC LIMIT 60',
      req.userId,
    ).map((r) => ({
      delta: r.delta,
      reason: r.reason,
      meta: r.meta ? JSON.parse(r.meta) : null,
      at: r.created_at,
    }))
    res.json({ balance: balance(req.userId), history })
  }),
)

export default router
