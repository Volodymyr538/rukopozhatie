import { all, get, run } from './db.js'
import { bad, conflict, forbidden, notFound } from './errors.js'
import { award } from './economy.js'
import { byId, changeScore, recordStreak } from './friendship.js'
import { compareShakes, MIN_MATCH } from './matching.js'
import { clamp, id, now, round1 } from './util.js'

export const CHALLENGE_TTL = 2 * 60 * 1000
export const GO_DELAY = 1500
const COOLDOWN = 15 * 1000

const shakePointsFor = (energyA, energyB) => {
  const avg = (energyA + energyB) / 2
  let points = 1
  if (avg > 0.05) points++
  if (avg > 0.2) points++
  return clamp(points, 1, 3)
}

export function createOrJoin(userId, friendshipId) {
  const f = byId(friendshipId)
  if (!f || f.status !== 'accepted') throw notFound('Дружба не найдена', 'NO_FRIENDSHIP')
  if (![f.a, f.b].includes(userId)) throw forbidden('Это не ваша дружба', 'FORBIDDEN')

  const active = get(
    `SELECT * FROM challenges
     WHERE friendship_id = ? AND expires_at > ? AND status IN ('waiting','ready','go','scored')
     ORDER BY created_at DESC LIMIT 1`,
    friendshipId,
    now(),
  )
  // A failed attempt (rhythms did not match) must not block an immediate retry.
  const failed = !!active && active.status === 'scored' && (active.match || 0) < MIN_MATCH
  if (active && !failed) return active
  if (failed) {
    run('UPDATE challenges SET status = ?, expires_at = ? WHERE id = ?', 'expired', now(), active.id)
  }

  const last = get(
    'SELECT * FROM challenges WHERE friendship_id = ? ORDER BY created_at DESC LIMIT 1',
    friendshipId,
  )
  if (!failed && last && now() - last.created_at < COOLDOWN) {
    throw conflict('Слишком часто. Подождите пару секунд перед новым рукопожатием.', 'COOLDOWN')
  }

  const challengeId = id('h')
  run(
    `INSERT INTO challenges (id, friendship_id, initiator, status, created_at, expires_at, go_at)
     VALUES (?, ?, ?, 'waiting', ?, ?, 0)`,
    challengeId,
    friendshipId,
    userId,
    now(),
    now() + CHALLENGE_TTL,
  )
  return get('SELECT * FROM challenges WHERE id = ?', challengeId)
}

export function accept(userId, challengeId) {
  const c = get('SELECT * FROM challenges WHERE id = ?', challengeId)
  if (!c) throw notFound('Сессия рукопожатия не найдена', 'NO_CHALLENGE')
  const f = byId(c.friendship_id)
  if (![f.a, f.b].includes(userId)) throw forbidden()
  if (c.status === 'confirmed') throw conflict('Сессия уже завершена', 'DONE')
  if (c.expires_at < now()) throw conflict('Время истекло, начните заново', 'EXPIRED')
  if (c.status === 'waiting') {
    run('UPDATE challenges SET status = ?, go_at = ? WHERE id = ?', 'ready', now() + GO_DELAY, c.id)
    return get('SELECT * FROM challenges WHERE id = ?', c.id)
  }
  return c
}

export function submitSamples(userId, challengeId, samples, energy) {
  const c = get('SELECT * FROM challenges WHERE id = ?', challengeId)
  if (!c) throw notFound('Сессия рукопожатия не найдена', 'NO_CHALLENGE')
  const f = byId(c.friendship_id)
  if (![f.a, f.b].includes(userId)) throw forbidden()
  if (c.expires_at < now()) throw conflict('Время истекло', 'EXPIRED')
  if (!Array.isArray(samples) || samples.length < 12) throw bad('Слишком мало данных о движении', 'SAMPLES')

  const side = f.a === userId ? 'a' : 'b'
  const clean = samples
    .slice(0, 800)
    .map((v) => Number(v))
    .filter(Number.isFinite)
    .map((v) => clamp(v, -40, 40))

  const key = side === 'a' ? 'samples_a' : 'samples_b'
  const energyKey = side === 'a' ? 'energy_a' : 'energy_b'
  run(
    `UPDATE challenges SET ${key} = ?, ${energyKey} = ? WHERE id = ?`,
    JSON.stringify(clean),
    Number(energy) || 0,
    c.id,
  )

  let updated = get('SELECT * FROM challenges WHERE id = ?', c.id)

  if (updated.samples_a && updated.samples_b && updated.match == null) {
    const result = compareShakes(JSON.parse(updated.samples_a), JSON.parse(updated.samples_b))
    const shakePoints = result.ok ? shakePointsFor(result.energyA, result.energyB) : 0
    const confirmPoints = result.ok ? clamp(1 + Math.round(result.score * 4), 1, 5) : 0
    run(
      'UPDATE challenges SET match = ?, shake_points = ?, confirm_points = ?, status = ? WHERE id = ?',
      result.score,
      shakePoints,
      confirmPoints,
      'scored',
      updated.id,
    )
    if (shakePoints > 0) {
      award(f.a, shakePoints, 'shake', { challengeId: updated.id })
      award(f.b, shakePoints, 'shake', { challengeId: updated.id })
      run('UPDATE challenges SET awarded_a = 1, awarded_b = 1 WHERE id = ?', updated.id)
    }
    updated = get('SELECT * FROM challenges WHERE id = ?', c.id)
  }

  return updated
}

export function confirm(userId, challengeId) {
  const c = get('SELECT * FROM challenges WHERE id = ?', challengeId)
  if (!c) throw notFound('Сессия рукопожатия не найдена', 'NO_CHALLENGE')
  const f = byId(c.friendship_id)
  if (![f.a, f.b].includes(userId)) throw forbidden()
  if (c.status === 'confirmed') {
    return {
      challenge: c,
      session: c.session_id ? get('SELECT * FROM sessions WHERE id = ?', c.session_id) : null,
    }
  }
  if (c.status !== 'scored') throw conflict('Сначала оба должны потрясти телефон', 'NOT_SCORED')

  if ((c.match || 0) < MIN_MATCH) {
    throw conflict('Движения не совпали. Попробуйте рукопожатие ещё раз.', 'NO_MATCH')
  }

  const side = f.a === userId ? 'a' : 'b'
  const confirmKey = side === 'a' ? 'confirm_a' : 'confirm_b'
  const confirmPoints = c.confirm_points || 0

  if (!c[confirmKey]) {
    run(`UPDATE challenges SET ${confirmKey} = 1 WHERE id = ?`, c.id)
    if (confirmPoints > 0) award(userId, confirmPoints, 'confirm', { challengeId: c.id })
  }

  const updated = get('SELECT * FROM challenges WHERE id = ?', c.id)

  if (updated.confirm_a && updated.confirm_b && !updated.session_id) {
    const streak = recordStreak(f)
    changeScore(f, 2)
    const points = (updated.shake_points || 0) + (updated.confirm_points || 0) + (streak.points || 0)
    const sessionId = id('s')
    run(
      `INSERT INTO sessions (id, friendship_id, challenge_id, match, points, streak, created_at)
       VALUES (?, ?, ?, ?, ?, ?, ?)`,
      sessionId,
      f.id,
      updated.id,
      updated.match || 0,
      points,
      streak.streak,
      now(),
    )
    run('UPDATE challenges SET status = ?, session_id = ? WHERE id = ?', 'confirmed', sessionId, updated.id)
    if (streak.points > 0) {
      award(f.a, streak.points, 'streak', { friendshipId: f.id, source: 'handshake' })
      award(f.b, streak.points, 'streak', { friendshipId: f.id, source: 'handshake' })
    }
    return {
      challenge: get('SELECT * FROM challenges WHERE id = ?', c.id),
      session: get('SELECT * FROM sessions WHERE id = ?', sessionId),
      streak,
    }
  }

  return { challenge: updated, session: null }
}

export function serialize(c, userId, f) {
  let status = c.status
  const t = now()
  if (status !== 'confirmed' && c.expires_at < t) status = 'expired'
  else if (status === 'ready' && c.go_at > 0 && t >= c.go_at) status = 'go'

  const side = f.a === userId ? 'a' : 'b'
  const mine = side === 'a' ? c.samples_a : c.samples_b
  const theirs = side === 'a' ? c.samples_b : c.samples_a
  const showMatch = c.match != null && (status === 'scored' || status === 'confirmed')

  return {
    id: c.id,
    friendshipId: c.friendship_id,
    status,
    goAt: c.go_at || 0,
    expiresAt: c.expires_at,
    iAmInitiator: c.initiator === userId,
    mySamples: !!mine,
    partnerSamples: !!theirs,
    match: showMatch ? round1((c.match || 0) * 100) / 100 : null,
    matchPercent: showMatch ? Math.round((c.match || 0) * 100) : null,
    shakePoints: c.shake_points || 0,
    confirmPoints: showMatch ? c.confirm_points || 0 : 0,
    myConfirm: !!(side === 'a' ? c.confirm_a : c.confirm_b),
    partnerConfirm: !!(side === 'a' ? c.confirm_b : c.confirm_a),
    sessionId: c.session_id,
  }
}

export function sessionView(session, meId) {
  const f = byId(session.friendship_id)
  if (!f) return null
  const friendId = f.a === meId ? f.b : f.a
  const friend = get('SELECT * FROM users WHERE id = ?', friendId)
  return {
    id: session.id,
    friendshipId: session.friendship_id,
    match: round1((session.match || 0) * 100) / 100,
    matchPercent: Math.round((session.match || 0) * 100),
    points: session.points,
    streak: session.streak,
    createdAt: session.created_at,
    friend: friend
      ? {
          id: friend.id,
          username: friend.username,
          displayName: friend.display_name,
          emoji: friend.emoji,
        }
      : null,
  }
}

export function listSessions(meId) {
  const rows = all(
    `SELECT s.* FROM sessions s
     JOIN friendships f ON f.id = s.friendship_id
     WHERE f.a = ? OR f.b = ?
     ORDER BY s.created_at DESC LIMIT 100`,
    meId,
    meId,
  )
  return rows.map((s) => sessionView(s, meId)).filter((s) => s.friend)
}
