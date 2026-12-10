import http from 'node:http'
import express from 'express'
import { auth } from './auth.js'
import { ORIGIN, PORT } from './config.js'
import { award, balance } from './economy.js'
import { errorHandler, wrap } from './errors.js'
import { findFile, filePath } from './files.js'
import { initRealtime } from './realtime.js'
import authRoutes from './routes/auth.js'
import friendsRoutes from './routes/friends.js'
import handshakeRoutes, { sessionsRouter } from './routes/handshake.js'
import shopRoutes from './routes/shop.js'

const app = express()
app.disable('x-powered-by')

app.use((req, res, next) => {
  res.setHeader('Access-Control-Allow-Origin', ORIGIN === '*' ? '*' : ORIGIN)
  res.setHeader('Access-Control-Allow-Headers', 'Content-Type, Authorization')
  res.setHeader('Access-Control-Allow-Methods', 'GET,POST,PATCH,DELETE,OPTIONS')
  if (req.method === 'OPTIONS') return res.sendStatus(204)
  next()
})

app.use(express.json({ limit: '2mb' }))

app.get('/api/health', (req, res) => res.json({ ok: true, time: Date.now() }))
app.use('/api', authRoutes)
app.use('/api/friends', friendsRoutes)
app.use('/api/handshake', handshakeRoutes)
app.use('/api/sessions', sessionsRouter)
app.use('/api', shopRoutes)

// Local demos and automated tests only. Never enabled in production.
if (process.env.ALLOW_DEV === '1') {
  app.post(
    '/api/dev/grant',
    auth,
    wrap(async (req, res) => {
      const amount = Math.min(5000, Math.max(1, Number(req.body?.points) || 100))
      award(req.userId, amount, 'dev')
      res.json({ balance: balance(req.userId) })
    }),
  )
}

app.get('/files/:id', (req, res) => {
  const row = findFile(req.params.id)
  if (!row) return res.status(404).json({ error: 'Файл не найден', code: 'NOT_FOUND' })
  res.type(row.mime)
  res.sendFile(filePath(row))
})

app.use((req, res) => res.status(404).json({ error: 'Не найдено', code: 'NOT_FOUND' }))
app.use(errorHandler)

const server = http.createServer(app)
initRealtime(server)

server.listen(PORT, '0.0.0.0', () => {
  console.log(`handshake server listening on http://0.0.0.0:${PORT}`)
})

export { app, server }
