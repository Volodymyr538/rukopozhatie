import path from 'node:path'
import { DatabaseSync } from 'node:sqlite'
import { DATA_DIR } from './config.js'

export const db = new DatabaseSync(path.join(DATA_DIR, 'handshake.db'))

db.exec('PRAGMA journal_mode = WAL;')
db.exec('PRAGMA foreign_keys = OFF;')

db.exec(`
CREATE TABLE IF NOT EXISTS users (
  id TEXT PRIMARY KEY,
  username TEXT UNIQUE NOT NULL,
  pass TEXT NOT NULL,
  display_name TEXT NOT NULL,
  emoji TEXT NOT NULL DEFAULT '🫱',
  bio TEXT NOT NULL DEFAULT '',
  points INTEGER NOT NULL DEFAULT 0,
  premium_tier TEXT NOT NULL DEFAULT 'none',
  premium_until INTEGER NOT NULL DEFAULT 0,
  created_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS friendships (
  id TEXT PRIMARY KEY,
  a TEXT NOT NULL,
  b TEXT NOT NULL,
  status TEXT NOT NULL DEFAULT 'pending',
  requested_by TEXT NOT NULL,
  score REAL NOT NULL DEFAULT 50,
  streak INTEGER NOT NULL DEFAULT 0,
  last_streak_day TEXT,
  msgs INTEGER NOT NULL DEFAULT 0,
  pos INTEGER NOT NULL DEFAULT 0,
  neg INTEGER NOT NULL DEFAULT 0,
  pos_a INTEGER NOT NULL DEFAULT 0,
  neg_a INTEGER NOT NULL DEFAULT 0,
  pos_b INTEGER NOT NULL DEFAULT 0,
  neg_b INTEGER NOT NULL DEFAULT 0,
  day TEXT,
  day_pos REAL NOT NULL DEFAULT 0,
  day_neg REAL NOT NULL DEFAULT 0,
  msgs_since_streak INTEGER NOT NULL DEFAULT 0,
  msg_streak_day TEXT,
  created_at INTEGER NOT NULL,
  UNIQUE(a, b)
);

CREATE TABLE IF NOT EXISTS messages (
  id TEXT PRIMARY KEY,
  friendship_id TEXT NOT NULL,
  sender_id TEXT NOT NULL,
  type TEXT NOT NULL,
  text TEXT NOT NULL DEFAULT '',
  file_id TEXT,
  meta TEXT,
  sentiment REAL NOT NULL DEFAULT 0,
  created_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_messages_friend ON messages(friendship_id, created_at);

CREATE TABLE IF NOT EXISTS files (
  id TEXT PRIMARY KEY,
  owner_id TEXT NOT NULL,
  name TEXT NOT NULL,
  mime TEXT NOT NULL,
  size INTEGER NOT NULL,
  path TEXT NOT NULL,
  created_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS challenges (
  id TEXT PRIMARY KEY,
  friendship_id TEXT NOT NULL,
  initiator TEXT NOT NULL,
  status TEXT NOT NULL DEFAULT 'waiting',
  samples_a TEXT,
  samples_b TEXT,
  energy_a REAL,
  energy_b REAL,
  match REAL,
  shake_points INTEGER,
  confirm_points INTEGER,
  confirm_a INTEGER NOT NULL DEFAULT 0,
  confirm_b INTEGER NOT NULL DEFAULT 0,
  awarded_a INTEGER NOT NULL DEFAULT 0,
  awarded_b INTEGER NOT NULL DEFAULT 0,
  session_id TEXT,
  go_at INTEGER NOT NULL DEFAULT 0,
  created_at INTEGER NOT NULL,
  expires_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS sessions (
  id TEXT PRIMARY KEY,
  friendship_id TEXT NOT NULL,
  challenge_id TEXT NOT NULL,
  match REAL NOT NULL,
  points INTEGER NOT NULL,
  streak INTEGER NOT NULL,
  created_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS gifts (
  id TEXT PRIMARY KEY,
  gift_id TEXT NOT NULL,
  from_id TEXT NOT NULL,
  to_id TEXT NOT NULL,
  friendship_id TEXT NOT NULL,
  comment TEXT NOT NULL DEFAULT '',
  anonymous INTEGER NOT NULL DEFAULT 0,
  level INTEGER NOT NULL DEFAULT 1,
  status TEXT NOT NULL DEFAULT 'active',
  created_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS amulet_uses (
  id TEXT PRIMARY KEY,
  user_id TEXT NOT NULL,
  amulet_id TEXT NOT NULL,
  friendship_id TEXT,
  result TEXT NOT NULL,
  created_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS ledger (
  id TEXT PRIMARY KEY,
  user_id TEXT NOT NULL,
  delta INTEGER NOT NULL,
  reason TEXT NOT NULL,
  meta TEXT,
  created_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_ledger_user ON ledger(user_id, created_at);

CREATE TABLE IF NOT EXISTS calls (
  id TEXT PRIMARY KEY,
  friendship_id TEXT NOT NULL,
  from_id TEXT NOT NULL,
  to_id TEXT NOT NULL,
  status TEXT NOT NULL DEFAULT 'ringing',
  started_at INTEGER NOT NULL,
  ended_at INTEGER
);
`)

// Forward-compatible migrations for databases created by older builds.
try {
  db.exec('ALTER TABLE friendships ADD COLUMN msg_streak_day TEXT')
} catch {
  /* column already exists */
}

const conv = (v) => (typeof v === 'boolean' ? (v ? 1 : 0) : v === undefined ? null : v)

export const all = (sql, ...params) => db.prepare(sql).all(...params.map(conv))
export const get = (sql, ...params) => db.prepare(sql).get(...params.map(conv))
export const run = (sql, ...params) => db.prepare(sql).run(...params.map(conv))

export function tx(fn) {
  db.exec('BEGIN')
  try {
    const result = fn()
    db.exec('COMMIT')
    return result
  } catch (err) {
    db.exec('ROLLBACK')
    throw err
  }
}
