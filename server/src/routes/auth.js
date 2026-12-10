import { Router } from 'express'
import { auth, hashPassword, signToken, verifyPassword } from '../auth.js'
import { get, run } from '../db.js'
import { award, giftsFor, premiumTier } from '../economy.js'
import { bad, conflict, wrap } from '../errors.js'
import { id, now, publicUser } from '../util.js'

const router = Router()

const EMOJI = ['🫱', '🦊', '🐺', '🌙', '🔥', '🌊', '🍀', '⚡', '🎧', '🪐', '🧿', '🦋', '🐉', '🌵', '🕯', '🪄']

const pickEmoji = () => EMOJI[Math.floor(Math.random() * EMOJI.length)]

router.post(
  '/auth/register',
  wrap(async (req, res) => {
    const username = String(req.body?.username || '').trim().toLowerCase()
    const password = String(req.body?.password || '')
    const displayName = String(req.body?.displayName || '').trim().slice(0, 40) || username

    if (!/^[a-z0-9_]{3,20}$/.test(username)) {
      throw bad('Логин: 3–20 символов, латиница, цифры и _', 'USERNAME')
    }
    if (password.length < 6) throw bad('Пароль минимум 6 символов', 'PASSWORD')
    if (get('SELECT id FROM users WHERE username = ?', username)) {
      throw conflict('Такой логин уже занят', 'USERNAME_TAKEN')
    }

    const userId = id('u')
    const emoji = EMOJI.includes(req.body?.emoji) ? req.body.emoji : pickEmoji()
    run(
      `INSERT INTO users (id, username, pass, display_name, emoji, bio, points, created_at)
       VALUES (?, ?, ?, ?, ?, '', 0, ?)`,
      userId,
      username,
      hashPassword(password),
      displayName,
      emoji,
      now(),
    )
    award(userId, 20, 'welcome')
    const user = get('SELECT * FROM users WHERE id = ?', userId)
    res.json({ token: signToken(userId), user: publicUser(user) })
  }),
)

router.post(
  '/auth/login',
  wrap(async (req, res) => {
    const username = String(req.body?.username || '').trim().toLowerCase()
    const password = String(req.body?.password || '')
    const user = get('SELECT * FROM users WHERE username = ?', username)
    if (!user || !verifyPassword(password, user.pass)) {
      throw bad('Неверный логин или пароль', 'CREDENTIALS')
    }
    res.json({ token: signToken(user.id), user: publicUser(user) })
  }),
)

router.get(
  '/me',
  auth,
  wrap(async (req, res) => {
    res.json({
      user: publicUser(req.user),
      premium: { tier: premiumTier(req.userId), until: req.user.premium_until },
      gifts: giftsFor(req.userId, { received: true }),
    })
  }),
)

router.patch(
  '/me',
  auth,
  wrap(async (req, res) => {
    const displayName = req.body?.displayName
    const emoji = req.body?.emoji
    const bio = req.body?.bio

    if (displayName !== undefined) {
      const clean = String(displayName).trim().slice(0, 40)
      if (!clean) throw bad('Имя не может быть пустым', 'NAME')
      run('UPDATE users SET display_name = ? WHERE id = ?', clean, req.userId)
    }
    if (emoji !== undefined) {
      if (!EMOJI.includes(emoji)) throw bad('Неизвестная эмодзи', 'EMOJI')
      run('UPDATE users SET emoji = ? WHERE id = ?', emoji, req.userId)
    }
    if (bio !== undefined) {
      run('UPDATE users SET bio = ? WHERE id = ?', String(bio).slice(0, 160), req.userId)
    }
    const user = get('SELECT * FROM users WHERE id = ?', req.userId)
    res.json({ user: publicUser(user) })
  }),
)

export default router
