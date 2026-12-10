import { all, get, run } from './db.js'
import { bad, forbidden, notFound } from './errors.js'
import { byId, changeScore } from './friendship.js'
import { id, now, round1, today } from './util.js'

export const PREMIUM = [
  {
    id: 'standard',
    name: 'Стандарт',
    price: 120,
    days: 30,
    perks: [
      'Аналитика настроения переписки',
      'Щит серии: один пропуск не сбрасывает огонь',
      'Аура профиля и значок',
      'Эксклюзивный амулет «Сова»',
    ],
  },
  {
    id: 'pro',
    name: 'Про',
    price: 300,
    days: 30,
    perks: [
      'Всё из «Стандарта»',
      'Легендарные подарки (Феникс)',
      'Глубокий разбор дружбы: сильные и слабые места',
      'Анимированная аура и ранний доступ к фичам',
    ],
  },
]

export const GIFTS = [
  { id: 'rose', name: 'Роза', emoji: '🌹', price: 15, rarity: 'common', proOnly: false },
  { id: 'heart', name: 'Сердце', emoji: '❤️', price: 25, rarity: 'common', proOnly: false },
  { id: 'bear', name: 'Мишка', emoji: '🧸', price: 35, rarity: 'common', proOnly: false },
  { id: 'star', name: 'Звезда', emoji: '⭐', price: 50, rarity: 'rare', proOnly: false },
  { id: 'crown', name: 'Корона', emoji: '👑', price: 80, rarity: 'rare', proOnly: false },
  { id: 'crystal', name: 'Кристалл', emoji: '💎', price: 150, rarity: 'epic', proOnly: false },
  { id: 'comet', name: 'Комета', emoji: '☄️', price: 200, rarity: 'epic', proOnly: false },
  { id: 'phoenix', name: 'Феникс', emoji: '🔥', price: 250, rarity: 'legendary', proOnly: true },
]

export const AMULETS = [
  {
    id: 'horseshoe',
    name: 'Подкова',
    emoji: '🧲',
    price: 30,
    description: '+3 к химии дружбы и +1 поинт. Спокойный, надёжный выбор.',
    premiumOnly: false,
  },
  {
    id: 'dice',
    name: 'Кубик судьбы',
    emoji: '🎲',
    price: 25,
    description: '50/50: либо +6 химии и +5 поинтов, либо −4 химии.',
    premiumOnly: false,
  },
  {
    id: 'owl',
    name: 'Сова',
    emoji: '🦉',
    price: 40,
    description: '+2 химии и +3 поинта. Только для подписчиков «Стандарт» и «Про».',
    premiumOnly: true,
  },
  {
    id: 'mask',
    name: 'Маска хаоса',
    emoji: '🎭',
    price: 50,
    description: 'Полный рандом: подарок другу, +8 химии или −6 химии.',
    premiumOnly: false,
  },
]

export const premiumById = (tierId) => PREMIUM.find((p) => p.id === tierId)
export const giftById = (giftId) => GIFTS.find((g) => g.id === giftId)
export const amuletById = (amuletId) => AMULETS.find((a) => a.id === amuletId)

export function balance(userId) {
  const row = get('SELECT points FROM users WHERE id = ?', userId)
  return row ? row.points : 0
}

export function ledger(userId, delta, reason, meta) {
  run(
    'INSERT INTO ledger (id, user_id, delta, reason, meta, created_at) VALUES (?, ?, ?, ?, ?, ?)',
    id('l'),
    userId,
    delta,
    reason,
    meta ? JSON.stringify(meta) : null,
    now(),
  )
}

const CAPPED = new Set(['shake', 'confirm', 'streak'])

/** Grants points, with a daily cap for gameplay rewards (60/day). */
export function award(userId, delta, reason, meta) {
  let amount = Math.max(0, Math.round(delta))
  if (CAPPED.has(reason)) {
    const start = new Date(`${today()}T00:00:00.000Z`).getTime()
    const row = get(
      `SELECT COALESCE(SUM(delta), 0) AS s FROM ledger
       WHERE user_id = ? AND created_at >= ? AND reason IN ('shake','confirm','streak')`,
      userId,
      start,
    )
    amount = Math.min(amount, Math.max(0, 60 - row.s))
  }
  if (amount <= 0) return 0
  run('UPDATE users SET points = points + ? WHERE id = ?', amount, userId)
  ledger(userId, amount, reason, meta)
  return amount
}

export function spend(userId, amount, reason, meta) {
  const cost = Math.round(amount)
  const current = balance(userId)
  if (current < cost) throw bad('Недостаточно поинтов', 'NO_POINTS')
  run('UPDATE users SET points = points - ? WHERE id = ?', cost, userId)
  ledger(userId, -cost, reason, meta)
  return current - cost
}

export function premiumTier(userId) {
  const row = get('SELECT premium_tier, premium_until FROM users WHERE id = ?', userId)
  if (!row || row.premium_until <= now()) return 'none'
  return row.premium_tier
}

export function isPremium(userId, minimum = 'standard') {
  const tier = premiumTier(userId)
  if (tier === 'none') return false
  if (minimum === 'pro') return tier === 'pro'
  return tier === 'standard' || tier === 'pro'
}

export function grantPremium(userId, tier, days) {
  const row = get('SELECT premium_until FROM users WHERE id = ?', userId)
  const base = Math.max(now(), row.premium_until || 0)
  const until = base + days * 86400000
  run('UPDATE users SET premium_tier = ?, premium_until = ? WHERE id = ?', tier, until, userId)
  return until
}

export function giftInstance(row, viewerId) {
  if (!row) return null
  const catalog = giftById(row.gift_id) || {
    id: row.gift_id,
    name: row.gift_id,
    emoji: '🎁',
    price: 0,
    rarity: 'common',
  }
  const from = get('SELECT * FROM users WHERE id = ?', row.from_id)
  const hidden = !!row.anonymous && viewerId !== row.from_id
  return {
    id: row.id,
    giftId: row.gift_id,
    name: catalog.name,
    emoji: catalog.emoji,
    rarity: catalog.rarity,
    level: row.level,
    price: catalog.price,
    from: hidden || !from
      ? null
      : { id: from.id, displayName: from.display_name, emoji: from.emoji },
    to: row.to_id,
    comment: row.comment,
    anonymous: !!row.anonymous,
    status: row.status,
    createdAt: row.created_at,
  }
}

export function giftsFor(userId, { received = true } = {}) {
  const rows = all(
    received
      ? 'SELECT * FROM gifts WHERE to_id = ? ORDER BY created_at DESC'
      : 'SELECT * FROM gifts WHERE from_id = ? ORDER BY created_at DESC',
    userId,
  )
  return rows.map((r) => giftInstance(r, userId))
}

export function createGift({ fromId, toId, friendshipId, giftId, comment = '', anonymous = false }) {
  const catalog = giftById(giftId)
  if (!catalog) throw bad('Такого подарка нет', 'NO_GIFT')
  if (catalog.proOnly && !isPremium(fromId, 'pro')) {
    throw forbidden('Этот подарок доступен только с подпиской Про', 'PREMIUM_REQUIRED')
  }
  if (fromId === toId) throw bad('Нельзя подарить подарок себе', 'SELF_GIFT')
  const friendship = byId(friendshipId)
  if (!friendship || friendship.status !== 'accepted') throw notFound('Дружба не найдена', 'NO_FRIENDSHIP')
  if (![friendship.a, friendship.b].includes(fromId) || ![friendship.a, friendship.b].includes(toId)) {
    throw forbidden('Это не ваша дружба', 'FORBIDDEN')
  }

  spend(fromId, catalog.price, 'gift', { giftId, toId })
  const giftRow = {
    id: id('g'),
    gift_id: giftId,
    from_id: fromId,
    to_id: toId,
    friendship_id: friendshipId,
    comment: String(comment || '').slice(0, 280),
    anonymous: anonymous ? 1 : 0,
    level: 1,
    status: 'active',
    created_at: now(),
  }
  run(
    `INSERT INTO gifts (id, gift_id, from_id, to_id, friendship_id, comment, anonymous, level, status, created_at)
     VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
    giftRow.id,
    giftRow.gift_id,
    giftRow.from_id,
    giftRow.to_id,
    giftRow.friendship_id,
    giftRow.comment,
    giftRow.anonymous,
    giftRow.level,
    giftRow.status,
    giftRow.created_at,
  )
  const score = changeScore(friendship, 1)
  return { gift: giftInstance(giftRow, fromId), balance: balance(fromId), score }
}

export function sellGift(giftRow, userId) {
  if (giftRow.to_id !== userId) throw forbidden('Продать можно только свой подарок', 'FORBIDDEN')
  if (giftRow.status !== 'active') throw bad('Подарок уже нельзя продать', 'GIFT_STATE')
  const catalog = giftById(giftRow.gift_id)
  const refund = Math.max(1, Math.round((catalog?.price || 10) * 0.5))
  run('UPDATE gifts SET status = ? WHERE id = ?', 'sold', giftRow.id)
  const friendship = byId(giftRow.friendship_id)
  if (friendship) changeScore(friendship, -5)
  award(userId, refund, 'gift_sold', { giftId: giftRow.gift_id })
  return { refund, balance: balance(userId), score: friendship ? round1(friendship.score) : null }
}

export function upgradeGift(giftRow, userId) {
  if (giftRow.to_id !== userId) throw forbidden('Улучшить можно только свой подарок', 'FORBIDDEN')
  if (giftRow.status !== 'active') throw bad('Подарок уже нельзя улучшить', 'GIFT_STATE')
  if (giftRow.level >= 3) throw bad('Подарок уже максимального уровня', 'MAX_LEVEL')
  const catalog = giftById(giftRow.gift_id)
  const cost = Math.max(5, Math.round((catalog?.price || 10) * 0.4 * giftRow.level))
  spend(userId, cost, 'gift_upgrade', { giftId: giftRow.gift_id, level: giftRow.level + 1 })
  const level = giftRow.level + 1
  run('UPDATE gifts SET level = ? WHERE id = ?', level, giftRow.id)
  const friendship = byId(giftRow.friendship_id)
  if (friendship) changeScore(friendship, 3)
  giftRow.level = level
  return {
    gift: giftInstance(giftRow, userId),
    balance: balance(userId),
    level,
    cost,
    score: friendship ? round1(friendship.score) : null,
  }
}

function pickFriend(friendshipId, userId) {
  const f = friendshipId
    ? byId(friendshipId)
    : get(
        `SELECT * FROM friendships WHERE (a = ? OR b = ?) AND status = 'accepted'
         ORDER BY score DESC LIMIT 1`,
        userId,
        userId,
      )
  if (!f || ![f.a, f.b].includes(userId)) throw notFound('Сначала добавьте друга', 'NO_FRIENDSHIP')
  return f
}

export function useAmulet(userId, amuletId, friendshipId) {
  const amulet = amuletById(amuletId)
  if (!amulet) throw bad('Такого амулета нет', 'NO_AMULET')
  if (amulet.premiumOnly && !isPremium(userId)) {
    throw forbidden('Амулет доступен только с подпиской', 'PREMIUM_REQUIRED')
  }
  const friendship = pickFriend(friendshipId, userId)
  spend(userId, amulet.price, 'amulet', { amuletId })

  let scoreDelta = 0
  let pointsDelta = 0
  let gift = null
  let title = ''
  let text = ''

  if (amuletId === 'horseshoe') {
    scoreDelta = 3
    pointsDelta = 1
    title = 'Подкова принесла удачу'
    text = 'Химия вашей дружбы стала крепче, а на счёт упал бонусный поинт.'
  } else if (amuletId === 'dice') {
    if (Math.random() < 0.5) {
      scoreDelta = 6
      pointsDelta = 5
      title = 'Кубик выпал на удачу'
      text = 'Редкий день: дружба вспыхнула ярче, и вы получили немного поинтов.'
    } else {
      scoreDelta = -4
      title = 'Кубик подвёл'
      text = 'Судьба сыграла против вас: химия дружбы просела. Зато вы попробовали.'
    }
  } else if (amuletId === 'owl') {
    scoreDelta = 2
    pointsDelta = 3
    title = 'Сова прошептала мудрость'
    text = 'Вы стали чуть ближе друг к другу. Сова довольна.'
  } else if (amuletId === 'mask') {
    const roll = Math.random()
    if (roll < 0.4) {
      const cheap = GIFTS.filter((g) => !g.proOnly && g.price <= 50)
      const pick = cheap[Math.floor(Math.random() * cheap.length)]
      const target = friendship.a === userId ? friendship.b : friendship.a
      const created = createGift({
        fromId: userId,
        toId: target,
        friendshipId: friendship.id,
        giftId: pick.id,
        comment: 'из маски хаоса',
      })
      gift = created.gift
      scoreDelta = 2
      title = 'Маска подарила подарок'
      text = `Из ниоткуда появился «${pick.name}» для друга.`
    } else if (roll < 0.75) {
      scoreDelta = 8
      title = 'Маска рассмеялась'
      text = 'Хаос оказался добрым: дружба резко потеплела.'
    } else {
      scoreDelta = -6
      title = 'Маска сыграла злую шутку'
      text = 'Что-то пошло не так: химия дружбы просела.'
    }
  }

  if (scoreDelta) changeScore(friendship, scoreDelta)
  if (pointsDelta) award(userId, pointsDelta, 'amulet_bonus', { amuletId })
  const result = { title, text, scoreDelta, pointsDelta, gift }
  run(
    'INSERT INTO amulet_uses (id, user_id, amulet_id, friendship_id, result, created_at) VALUES (?, ?, ?, ?, ?, ?)',
    id('au'),
    userId,
    amuletId,
    friendship.id,
    JSON.stringify(result),
    now(),
  )
  return { result, balance: balance(userId), score: round1(friendship.score) }
}

export function purchasePremium(userId, tierId, friendshipId) {
  const tier = premiumById(tierId)
  if (!tier) throw bad('Неизвестный тариф', 'NO_TIER')
  spend(userId, tier.price, 'premium', { tier: tierId })

  if (friendshipId) {
    const friendship = byId(friendshipId)
    if (!friendship || friendship.status !== 'accepted') throw notFound('Дружба не найдена', 'NO_FRIENDSHIP')
    if (![friendship.a, friendship.b].includes(userId)) throw forbidden()
    const friendId = friendship.a === userId ? friendship.b : friendship.a
    grantPremium(friendId, tierId, tier.days)
    changeScore(friendship, 4)
    return { ok: true, balance: balance(userId), tier: tierId, forUserId: friendId }
  }

  grantPremium(userId, tierId, tier.days)
  return { ok: true, balance: balance(userId), tier: tierId, forUserId: userId }
}
