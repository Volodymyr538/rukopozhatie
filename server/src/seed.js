/**
 * Demo data: creates two friends with chemistry, a saved session,
 * chat history and some points. Safe to run multiple times.
 *
 *   npm run seed
 */
import { get, run } from './db.js'
import { hashPassword } from './auth.js'
import { award } from './economy.js'
import { byPair, createRequest } from './friendship.js'
import { insertMessage } from './messaging.js'
import { id, now, today } from './util.js'

const USERS = [
  { username: 'mira', displayName: 'Мира', emoji: '🦊', bio: 'ищу того, кто выдержит мой ритм' },
  { username: 'lia', displayName: 'Ли', emoji: '🌙', bio: 'трясу телефон лучше всех' },
]

const created = []

for (const spec of USERS) {
  let user = get('SELECT * FROM users WHERE username = ?', spec.username)
  if (!user) {
    const userId = id('u')
    run(
      `INSERT INTO users (id, username, pass, display_name, emoji, bio, points, created_at)
       VALUES (?, ?, ?, ?, ?, ?, 0, ?)`,
      userId,
      spec.username,
      hashPassword('secret1'),
      spec.displayName,
      spec.emoji,
      spec.bio,
      now(),
    )
    user = get('SELECT * FROM users WHERE id = ?', userId)
    award(userId, 150, 'welcome')
    console.log(`created user @${spec.username} / secret1`)
  } else {
    console.log(`user @${spec.username} already exists`)
  }
  created.push(user)
}

const [mira, lia] = created

let friendship = byPair(mira.id, lia.id)
if (!friendship) {
  friendship = createRequest(mira.id, lia.id).friendship
} else if (friendship.status !== 'accepted') {
  run('UPDATE friendships SET status = ? WHERE id = ?', 'accepted', friendship.id)
}
const friendshipId = friendship.id

run(
  'UPDATE friendships SET score = ?, streak = ?, last_streak_day = ? WHERE id = ?',
  63,
  3,
  today(),
  friendshipId,
)

const existing = get(
  'SELECT COUNT(*) AS n FROM messages WHERE friendship_id = ?',
  friendshipId,
)
if (existing.n === 0) {
  const lines = [
    [mira.id, 'привет! ты реально тряс телефон как псих 😄'],
    [lia.id, 'это была стратегия, я тебя уважаю'],
    [mira.id, 'го гулять в субботу?'],
    [lia.id, 'давай, только сначала ещё одно рукопожатие'],
    [mira.id, 'ты лучший друг'],
  ]
  for (const [sender, text] of lines) {
    insertMessage({ friendshipId, senderId: sender, type: 'text', text, sentiment: 0.5 })
  }
  run('UPDATE friendships SET msgs = ? WHERE id = ?', lines.length, friendshipId)
  console.log('seeded chat history')
}

const session = get(
  'SELECT id FROM sessions WHERE friendship_id = ? LIMIT 1',
  friendshipId,
)
if (!session) {
  run(
    `INSERT INTO sessions (id, friendship_id, challenge_id, match, points, streak, created_at)
     VALUES (?, ?, ?, ?, ?, ?, ?)`,
    id('s'),
    friendshipId,
    id('h'),
    0.82,
    19,
    3,
    now() - 3600_000,
  )
  console.log('seeded handshake session')
}

console.log(`friendship ${friendshipId} is ready`)
console.log('login: mira / secret1  or  lia / secret1')
