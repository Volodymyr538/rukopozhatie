import crypto from 'node:crypto'

export const now = () => Date.now()

export const id = (prefix) => `${prefix}_${crypto.randomUUID().replace(/-/g, '').slice(0, 20)}`

export const clamp = (v, min, max) => Math.max(min, Math.min(max, v))

export const round1 = (v) => Math.round(v * 10) / 10

export const today = (t = Date.now()) => new Date(t).toISOString().slice(0, 10)

export const yesterday = (t = Date.now()) => new Date(t - 86400000).toISOString().slice(0, 10)

export const daysBetween = (from, to = Date.now()) =>
  Math.max(1, Math.floor((to - from) / 86400000) + 1)

/** Sort a pair of user ids so friendships are stored once. */
export const pair = (a, b) => (a < b ? [a, b] : [b, a])

export function publicUser(row) {
  if (!row) return null
  return {
    id: row.id,
    username: row.username,
    displayName: row.display_name,
    emoji: row.emoji,
    bio: row.bio || '',
    points: row.points,
    premiumTier: row.premium_tier && row.premium_until > Date.now() ? row.premium_tier : 'none',
    premiumUntil: row.premium_until || 0,
  }
}
