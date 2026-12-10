import test from 'node:test'
import assert from 'node:assert/strict'
import { spawn } from 'node:child_process'
import fs from 'node:fs'
import os from 'node:os'
import path from 'node:path'
import WebSocket from 'ws'
import { syntheticShake } from '../src/matching.js'

const root = path.resolve(import.meta.dirname, '..')
const dataDir = fs.mkdtempSync(path.join(os.tmpdir(), 'handshake-'))
const port = 19300 + Math.floor(Math.random() * 400)
const base = `http://127.0.0.1:${port}`
const wsBase = `ws://127.0.0.1:${port}`

let proc
let mira
let li
let friendshipId

const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms))

async function api(pathname, { method = 'GET', body, token, form } = {}) {
  const headers = {}
  if (token) headers.Authorization = `Bearer ${token}`
  let payload
  if (form) {
    payload = form
  } else if (body !== undefined) {
    headers['Content-Type'] = 'application/json'
    payload = JSON.stringify(body)
  }
  const res = await fetch(base + pathname, { method, headers, body: payload })
  const text = await res.text()
  let json
  try {
    json = JSON.parse(text)
  } catch {
    json = { raw: text }
  }
  return { status: res.status, json }
}

test.before(async () => {
  proc = spawn(process.execPath, ['src/index.js'], {
    cwd: root,
    env: {
      ...process.env,
      PORT: String(port),
      DATA_DIR: dataDir,
      UPLOAD_DIR: path.join(dataDir, 'uploads'),
      SECRET: 'test-secret',
      ALLOW_DEV: '1',
    },
    stdio: ['ignore', 'pipe', 'pipe'],
  })
  proc.stderr.on('data', (chunk) => process.stderr.write(`[server] ${chunk}`))

  for (let i = 0; i < 100; i++) {
    try {
      const res = await fetch(`${base}/api/health`)
      if (res.ok) return
    } catch {
      /* not ready yet */
    }
    await sleep(150)
  }
  throw new Error('server did not start')
})

test.after(() => {
  try {
    proc?.kill()
  } catch {
    /* ignore */
  }
  fs.rmSync(dataDir, { recursive: true, force: true })
})

test('register two users', async () => {
  const a = await api('/api/auth/register', {
    method: 'POST',
    body: { username: 'mira', password: 'secret1', displayName: 'Мира' },
  })
  assert.equal(a.status, 200, JSON.stringify(a.json))
  assert.ok(a.json.token)
  assert.equal(a.json.user.displayName, 'Мира')
  assert.equal(a.json.user.points, 20)

  const b = await api('/api/auth/register', {
    method: 'POST',
    body: { username: 'lia', password: 'secret1', displayName: 'Ли' },
  })
  assert.equal(b.status, 200, JSON.stringify(b.json))

  mira = a.json
  li = b.json

  const dup = await api('/api/auth/register', {
    method: 'POST',
    body: { username: 'mira', password: 'secret1' },
  })
  assert.equal(dup.status, 409)
})

test('login works and rejects a wrong password', async () => {
  const ok = await api('/api/auth/login', {
    method: 'POST',
    body: { username: 'mira', password: 'secret1' },
  })
  assert.equal(ok.status, 200)

  const bad = await api('/api/auth/login', {
    method: 'POST',
    body: { username: 'mira', password: 'wrong' },
  })
  assert.equal(bad.status, 400)
})

test('friend request and accept', async () => {
  const request = await api('/api/friends/request', {
    method: 'POST',
    token: mira.token,
    body: { username: 'lia' },
  })
  assert.equal(request.status, 200, JSON.stringify(request.json))
  friendshipId = request.json.request.friendshipId

  const incoming = await api('/api/friends', { token: li.token })
  assert.equal(incoming.json.requests.incoming.length, 1)

  const accept = await api('/api/friends/accept', {
    method: 'POST',
    token: li.token,
    body: { friendshipId },
  })
  assert.equal(accept.status, 200, JSON.stringify(accept.json))
  assert.equal(accept.json.friend.user.username, 'mira')
  assert.equal(accept.json.friend.score, 50)
})

test('handshake: start, accept, go, samples, confirm', async () => {
  const start = await api('/api/handshake/start', {
    method: 'POST',
    token: mira.token,
    body: { friendId: friendshipId },
  })
  assert.equal(start.status, 200, JSON.stringify(start.json))
  const challengeId = start.json.challenge.id
  assert.equal(start.json.challenge.status, 'waiting')

  const joined = await api(`/api/handshake/${challengeId}/accept`, {
    method: 'POST',
    token: li.token,
  })
  assert.equal(joined.status, 200)
  assert.equal(joined.json.challenge.status, 'ready')
  assert.ok(joined.json.challenge.goAt > Date.now())

  await sleep(Math.max(0, joined.json.challenge.goAt - Date.now()) + 250)

  const go = await api(`/api/handshake/${challengeId}`, { token: mira.token })
  assert.equal(go.json.challenge.status, 'go')

  const shakeA = syntheticShake({ seed: 4 })
  const shakeB = syntheticShake({ seed: 9 })

  const s1 = await api(`/api/handshake/${challengeId}/samples`, {
    method: 'POST',
    token: mira.token,
    body: { samples: shakeA, energy: 0.15 },
  })
  assert.equal(s1.status, 200, JSON.stringify(s1.json))
  assert.equal(s1.json.challenge.mySamples, true)
  assert.equal(s1.json.challenge.partnerSamples, false)

  const s2 = await api(`/api/handshake/${challengeId}/samples`, {
    method: 'POST',
    token: li.token,
    body: { samples: shakeB, energy: 0.15 },
  })
  assert.equal(s2.status, 200, JSON.stringify(s2.json))
  assert.equal(s2.json.challenge.status, 'scored')
  assert.ok(s2.json.challenge.matchPercent >= 30, `match ${s2.json.challenge.matchPercent}`)

  const c1 = await api(`/api/handshake/${challengeId}/confirm`, {
    method: 'POST',
    token: mira.token,
  })
  assert.equal(c1.status, 200, JSON.stringify(c1.json))
  assert.equal(c1.json.session, null)
  assert.equal(c1.json.challenge.myConfirm, true)

  const c2 = await api(`/api/handshake/${challengeId}/confirm`, {
    method: 'POST',
    token: li.token,
  })
  assert.equal(c2.status, 200, JSON.stringify(c2.json))
  assert.ok(c2.json.session, 'session should be created')
  assert.equal(c2.json.session.streak, 1)
  assert.ok(c2.json.session.points >= 2)

  const sessions = await api('/api/sessions', { token: mira.token })
  assert.equal(sessions.json.sessions.length, 1)
  assert.equal(sessions.json.sessions[0].friend.username, 'lia')
})

test('messages raise the streak after five sends', async () => {
  const texts = ['привет', 'как дела?', 'го гулять вечером', 'я тебя уважаю', 'ты классный']
  let last
  for (const text of texts) {
    last = await api(`/api/friends/${friendshipId}/messages`, {
      method: 'POST',
      token: mira.token,
      body: { text },
    })
    assert.equal(last.status, 200, JSON.stringify(last.json))
  }
  assert.equal(last.json.streakBumped, true)
  assert.ok(last.json.points > 0)
  assert.ok(last.json.friend.streak >= 1)
  assert.ok(last.json.friend.score > 50)
  assert.equal(last.json.friend.vibeMe.key === 'unknown', false)
})

test('insults lower chemistry', async () => {
  const before = await api(`/api/friends/${friendshipId}`, { token: mira.token })
  const sent = await api(`/api/friends/${friendshipId}/messages`, {
    method: 'POST',
    token: mira.token,
    body: { text: 'ты дурак и идиот, надоел' },
  })
  assert.equal(sent.status, 200, JSON.stringify(sent.json))
  assert.ok(sent.json.delta < 0, `delta ${sent.json.delta}`)
  assert.ok(sent.json.friend.score < before.json.friend.score)
})

test('files upload and download', async () => {
  const form = new FormData()
  form.append('kind', 'file')
  form.append('text', 'документ')
  form.append('file', new Blob([Buffer.from('hello handshake')], { type: 'text/plain' }), 'note.txt')

  const upload = await api(`/api/friends/${friendshipId}/upload`, {
    method: 'POST',
    token: mira.token,
    form,
  })
  assert.equal(upload.status, 200, JSON.stringify(upload.json))
  assert.equal(upload.json.message.type, 'file')
  assert.ok(upload.json.message.file.url)

  const file = await fetch(base + upload.json.message.file.url)
  assert.equal(file.status, 200)
  assert.equal(await file.text(), 'hello handshake')
})

test('shop: gift, sell, premium, amulet', async () => {
  const grant = await api('/api/dev/grant', {
    method: 'POST',
    token: mira.token,
    body: { points: 1000 },
  })
  assert.equal(grant.status, 200)
  assert.ok(grant.json.balance >= 1000)

  const shop = await api('/api/shop', { token: mira.token })
  assert.equal(shop.status, 200)
  assert.ok(shop.json.gifts.length >= 6)
  assert.ok(shop.json.amulets.length >= 3)
  const rose = shop.json.gifts.find((g) => g.id === 'rose')
  assert.ok(rose)

  const buy = await api('/api/shop/gift', {
    method: 'POST',
    token: mira.token,
    body: { giftId: 'rose', friendshipId, comment: 'спасибо', anonymous: false },
  })
  assert.equal(buy.status, 200, JSON.stringify(buy.json))
  assert.equal(buy.json.gift.name, 'Роза')
  assert.equal(buy.json.balance, shop.json.balance - 15)

  const liProfile = await api('/api/me', { token: li.token })
  const received = liProfile.json.gifts[0]
  assert.equal(received.id, buy.json.gift.id)

  const liBefore = await api(`/api/friends/${friendshipId}`, { token: li.token })
  const sell = await api(`/api/gifts/${received.id}/sell`, {
    method: 'POST',
    token: li.token,
  })
  assert.equal(sell.status, 200, JSON.stringify(sell.json))
  assert.ok(sell.json.refund > 0)
  assert.ok(sell.json.score < liBefore.json.friend.score)

  const premium = await api('/api/shop/premium', {
    method: 'POST',
    token: mira.token,
    body: { tier: 'standard', forFriendId: friendshipId },
  })
  assert.equal(premium.status, 200, JSON.stringify(premium.json))
  const liAfter = await api('/api/me', { token: li.token })
  assert.equal(liAfter.json.premium.tier, 'standard')

  const amulet = await api('/api/shop/amulet', {
    method: 'POST',
    token: mira.token,
    body: { amuletId: 'dice', friendshipId },
  })
  assert.equal(amulet.status, 200, JSON.stringify(amulet.json))
  assert.ok(amulet.json.result.title)
})

test('premium gates the legendary gift', async () => {
  const denied = await api('/api/shop/gift', {
    method: 'POST',
    token: mira.token,
    body: { giftId: 'phoenix', friendshipId },
  })
  assert.equal(denied.status, 403)

  const pro = await api('/api/shop/premium', {
    method: 'POST',
    token: mira.token,
    body: { tier: 'pro' },
  })
  assert.equal(pro.status, 200, JSON.stringify(pro.json))

  const allowed = await api('/api/shop/gift', {
    method: 'POST',
    token: mira.token,
    body: { giftId: 'phoenix', friendshipId },
  })
  assert.equal(allowed.status, 200, JSON.stringify(allowed.json))
})

test('websocket delivers chat events', async () => {
  const ws = new WebSocket(`${wsBase}/ws?token=${li.token}`)
  const messages = []
  ws.on('message', (raw) => {
    try {
      messages.push(JSON.parse(raw.toString()))
    } catch {
      /* ignore */
    }
  })

  await new Promise((resolve, reject) => {
    const timer = setTimeout(() => reject(new Error('ws timeout')), 5000)
    ws.on('open', () => {
      clearTimeout(timer)
      resolve()
    })
    ws.on('error', reject)
  })

  await sleep(150)
  const ready = messages.find((m) => m.op === 'ready')
  assert.ok(ready, 'ready event expected')

  const sent = await api(`/api/friends/${friendshipId}/messages`, {
    method: 'POST',
    token: mira.token,
    body: { text: 'привет по вебсокету' },
  })
  assert.equal(sent.status, 200)

  await sleep(300)
  const event = messages.find((m) => m.op === 'message' && m.message.text.includes('вебсокет'))
  assert.ok(event, 'message event expected')

  ws.close()
})
