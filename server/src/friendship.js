import { all, get, run } from './db.js'
import { forbidden, notFound } from './errors.js'
import { clamp, daysBetween, pair, publicUser, round1, today, yesterday } from './util.js'

export function byId(friendshipId) {
  return get('SELECT * FROM friendships WHERE id = ?', friendshipId)
}

export function byPair(u1, u2) {
  const [a, b] = pair(u1, u2)
  return get('SELECT * FROM friendships WHERE a = ? AND b = ?', a, b)
}

/** Loads an accepted friendship and makes sure the user is a member. */
export function requireFriend(friendshipId, userId) {
  const f = byId(friendshipId)
  if (!f || f.status !== 'accepted') throw notFound('Дружба не найдена', 'NO_FRIENDSHIP')
  if (![f.a, f.b].includes(userId)) throw forbidden('Это не ваша дружба', 'FORBIDDEN')
  return f
}

export function partnerIdOf(f, userId) {
  return f.a === userId ? f.b : f.a
}

const isSideA = (f, userId) => f.a === userId

/** Human readable character of communication for one side of the friendship. */
export function vibe(pos, neg) {
  const total = pos + neg
  if (total < 2) return { key: 'unknown', label: 'не раскрыт', emoji: '🌱' }
  const r = (pos - neg) / Math.max(3, total)
  if (r >= 0.5) return { key: 'warm', label: 'нежный', emoji: '🌤' }
  if (r >= 0.15) return { key: 'friendly', label: 'дружелюбный', emoji: '🙂' }
  if (r > -0.15) return { key: 'calm', label: 'спокойный', emoji: '🌙' }
  if (r > -0.5) return { key: 'tense', label: 'напряжённый', emoji: '🌧' }
  return { key: 'toxic', label: 'токсичный', emoji: '⛈' }
}

export function view(f, meId) {
  if (!f) return null
  const friendId = isSideA(f, meId) ? f.b : f.a
  const user = get('SELECT * FROM users WHERE id = ?', friendId)
  const meA = isSideA(f, meId)
  return {
    friendshipId: f.id,
    user: publicUser(user),
    score: round1(f.score),
    streak: f.streak,
    todayStreak: f.last_streak_day === today() ? 1 : 0,
    vibeMe: vibe(meA ? f.pos_a : f.pos_b, meA ? f.neg_a : f.neg_b),
    vibeFriend: vibe(meA ? f.pos_b : f.pos_a, meA ? f.neg_b : f.neg_a),
    msgs: f.msgs,
    days: daysBetween(f.created_at),
    since: f.created_at,
    status: f.status,
  }
}

export function listFor(meId) {
  const rows = all(
    'SELECT * FROM friendships WHERE (a = ? OR b = ?) AND status = ? ORDER BY score DESC',
    meId,
    meId,
    'accepted',
  )
  return rows.map((f) => view(f, meId))
}

/**
 * Applies message sentiment to chemistry with a daily dampener
 * (max +3 / -6 of score per day from plain messages, so chat spam can't pump it).
 * @returns {{ delta: number, score: number }}
 */
export function applySentiment(f, senderId, sentiment) {
  const s = clamp(Number(sentiment) || 0, -1, 1)
  const a = isSideA(f, senderId)
  const posInc = s > 0.15 ? 1 : 0
  const negInc = s < -0.15 ? 1 : 0

  let day = f.day
  let dayPos = f.day_pos
  let dayNeg = f.day_neg
  const t = today()
  if (day !== t) {
    day = t
    dayPos = 0
    dayNeg = 0
  }

  let delta = 0
  if (s > 0.15) {
    const room = 3 - dayPos
    if (room > 0) {
      delta = Math.min(room, 0.4 + s * 1.1)
      dayPos += delta
    }
  } else if (s < -0.15) {
    const room = 6 - dayNeg
    if (room > 0) {
      delta = -Math.min(room, 0.6 + -s * 2.0)
      dayNeg += -delta
    }
  }

  const score = clamp(f.score + delta, 0, 100)
  run(
    `UPDATE friendships SET
       score = ?, pos = pos + ?, neg = neg + ?,
       pos_a = pos_a + ?, neg_a = neg_a + ?, pos_b = pos_b + ?, neg_b = neg_b + ?,
       day = ?, day_pos = ?, day_neg = ?
     WHERE id = ?`,
    score,
    posInc,
    negInc,
    a ? posInc : 0,
    a ? negInc : 0,
    a ? 0 : posInc,
    a ? 0 : negInc,
    day,
    dayPos,
    dayNeg,
    f.id,
  )

  f.score = score
  f.day = day
  f.day_pos = dayPos
  f.day_neg = dayNeg
  f.pos += posInc
  f.neg += negInc
  if (a) {
    f.pos_a += posInc
    f.neg_a += negInc
  } else {
    f.pos_b += posInc
    f.neg_b += negInc
  }
  return { delta: round1(delta), score: round1(score) }
}

/** Streak can be kept by a handshake or by 5 messages. */
export function recordStreak(f) {
  const t = today()
  if (f.last_streak_day === t) return { streak: f.streak, points: 0, bumped: false }
  const streak = f.last_streak_day === yesterday() ? f.streak + 1 : 1
  const points = clamp(streak, 1, 10)
  run('UPDATE friendships SET streak = ?, last_streak_day = ? WHERE id = ?', streak, t, f.id)
  f.streak = streak
  f.last_streak_day = t
  return { streak, points, bumped: true }
}

export function changeScore(f, delta) {
  const score = clamp(f.score + delta, 0, 100)
  run('UPDATE friendships SET score = ? WHERE id = ?', score, f.id)
  f.score = score
  return round1(score)
}

export function registerMessage(f, senderId, sentiment) {
  const applied = applySentiment(f, senderId, sentiment)
  f.msgs += 1
  f.msgs_since_streak += 1

  let streakBump = null
  if (f.msgs_since_streak >= 5) {
    f.msgs_since_streak = 0
    // Streak number grows once per day, but keeping it alive with messages
    // still deserves its reward on the first milestone of the day.
    if (f.msg_streak_day !== today()) {
      f.msg_streak_day = today()
      const bump = recordStreak(f)
      streakBump = {
        streak: f.streak,
        points: bump.bumped ? bump.points : clamp(f.streak, 1, 10),
        bumped: true,
      }
    }
  }
  run(
    'UPDATE friendships SET msgs = ?, msgs_since_streak = ?, msg_streak_day = ? WHERE id = ?',
    f.msgs,
    f.msgs_since_streak,
    f.msg_streak_day || null,
    f.id,
  )
  return { delta: applied.delta, streakBump }
}

export function createRequest(fromId, toId) {
  const [a, b] = pair(fromId, toId)
  const existing = byPair(fromId, toId)
  if (existing) {
    if (existing.status === 'accepted') throw Object.assign(new Error('Вы уже друзья'), { status: 409 })
    if (existing.status === 'pending') {
      if (existing.requested_by === toId) {
        // mutual request -> accept automatically
        run('UPDATE friendships SET status = ? WHERE id = ?', 'accepted', existing.id)
        return { friendship: byId(existing.id), autoAccepted: true }
      }
      throw Object.assign(new Error('Запрос уже отправлен'), { status: 409 })
    }
  }
  const friendshipId = `f_${Math.random().toString(36).slice(2, 12)}`
  run(
    `INSERT INTO friendships (id, a, b, status, requested_by, score, created_at)
     VALUES (?, ?, ?, 'pending', ?, 50, ?)`,
    friendshipId,
    a,
    b,
    fromId,
    Date.now(),
  )
  return { friendship: byId(friendshipId), autoAccepted: false }
}
