# Handshake API

Base URL: `http://<host>:8080`

All responses are JSON. Errors look like `{ "error": "text", "code": "CODE" }` with a matching HTTP status.

Auth: `Authorization: Bearer <token>`.
Tokens are HMAC-signed, valid for 30 days.

Timestamps are milliseconds since epoch.

---

## Auth

### POST /api/auth/register
```json
{ "username": "mira", "password": "secret1", "displayName": "Мира", "emoji": "🦊" }
```
→ `{ "token": "...", "user": User }`

### POST /api/auth/login
```json
{ "username": "mira", "password": "secret1" }
```
→ `{ "token": "...", "user": User }`

### GET /api/me
→ `{ "user": User, "premium": { "tier": "none" }, "gifts": [GiftInstance] }`

### PATCH /api/me
`{ "displayName"?: string, "emoji"?: string, "bio"?: string }` → `{ "user": User }`

### User
```json
{
  "id": "u_...", "username": "mira", "displayName": "Мира", "emoji": "🦊",
  "bio": "", "points": 42, "premiumTier": "none", "premiumUntil": 0
}
```

---

## Friends

### GET /api/friends
→ `{ "friends": [Friend], "requests": { "incoming": [Request], "outgoing": [Request] } }`

Friend:
```json
{
  "friendshipId": "f_...",
  "user": User,
  "score": 57.4,
  "streak": 3,
  "todayStreak": 0,
  "vibeMe": { "key": "warm", "label": "нежный", "emoji": "🌤" },
  "vibeFriend": { "key": "calm", "label": "спокойный", "emoji": "🌙" },
  "msgs": 128,
  "days": 12,
  "since": 1730000000000,
  "online": true
}
```

`online` is present in `GET /api/friends` and `GET /api/friends/:id`.

### POST /api/friends/request
`{ "username": "li" }` → `{ "request": Request }`

### POST /api/friends/accept
`{ "friendshipId": "f_..." }` → `{ "friend": Friend }`

### POST /api/friends/decline
`{ "friendshipId": "f_..." }` → `{ "ok": true }`

### DELETE /api/friends/:friendshipId
→ `{ "ok": true }`

### GET /api/friends/:friendshipId
→ `{ "friend": Friend, "gifts": [GiftInstance], "stats": { "pos": 12, "neg": 2, "sent": 80, "received": 48 } }`

---

## Handshake sessions (core mechanic)

Flow:
1. `POST /api/handshake/start` → challenge in `waiting` state. The caller becomes the initiator.
2. Partner calls `POST /api/handshake/:id/accept` → both poll `GET /api/handshake/:id`.
3. When `status = "go"` both phones record ~2.4s of accelerometer magnitude and post it via `/samples`.
4. Server scores the two signals; both see `match` (0..1) and shake points.
5. Both call `/confirm`. A `Session` is created, streak and chemistry are updated.

If the rhythms did **not** match (`matchPercent < 30`), the next `/start` expires that attempt and creates a fresh challenge immediately — a retry does not need to wait for the 15s cooldown. The cooldown only applies between successful sessions.

### POST /api/handshake/start
`{ "friendId": "f_..." }` → `{ "challenge": Challenge, "partner": User, "friend": Friend }`

### GET /api/handshake/:id
→ `{ "challenge": Challenge, "partner": User, "friend": Friend }`

### POST /api/handshake/:id/accept
→ `{ "challenge": Challenge }`

### POST /api/handshake/:id/samples
```json
{ "samples": [1.02, 0.98, 1.4, ...], "energy": 0.61, "durationMs": 2400 }
```
→ `{ "challenge": Challenge }`

### POST /api/handshake/:id/confirm
→ `{ "challenge": Challenge, "session": Session|null }`

Challenge:
```json
{
  "id": "h_...", "friendshipId": "f_...", "status": "waiting|ready|go|scored|confirmed|expired",
  "goAt": 1730000000000, "expiresAt": 1730000100000,
  "iAmInitiator": true,
  "mySamples": false, "partnerSamples": false,
  "match": 0.83, "matchPercent": 83,
  "shakePoints": 2, "confirmPoints": 4,
  "myConfirm": false, "partnerConfirm": false,
  "sessionId": null
}
```

`iAmInitiator` lets the second phone know it should call `/accept` and start the countdown.

Session:
```json
{ "id": "s_...", "friendshipId": "f_...", "match": 0.83, "points": 6, "streak": 4, "createdAt": 1730000000000 }
```

### GET /api/sessions
→ `{ "sessions": [ { ...Session, "friend": User } ] }`

---

## Chat

### GET /api/friends/:friendshipId/messages?before=<ts>&limit=50
→ `{ "messages": [Message], "friend": Friend }`

Message:
```json
{
  "id": "m_...", "friendshipId": "f_...", "senderId": "u_...",
  "type": "text|image|video|voice|file|call|system",
  "text": "привет",
  "file": { "id": "fl_...", "name": "photo.jpg", "mime": "image/jpeg", "size": 12345, "url": "/files/fl_..." } | null,
  "meta": { "durationMs": 4200, "callStatus": "ended", "callSeconds": 61 } | null,
  "sentiment": 0.33,
  "createdAt": 1730000000000
}
```

### POST /api/friends/:friendshipId/messages
`{ "type": "text", "text": "го гулять" }`
→ `{ "message": Message, "friend": Friend, "points": 4, "streakBumped": true, "delta": 1.2 }`

### POST /api/friends/:friendshipId/upload  (multipart/form-data)
Fields: `kind` = `image|video|voice|file`, `file`, optional `text`, optional `durationMs`.
→ same shape as above.

### GET /files/:fileId
Raw bytes.

---

## Shop

### GET /api/shop
```json
{
  "balance": 120,
  "myPremium": "none",
  "premium": [
    { "id": "standard", "name": "Стандарт", "price": 120, "days": 30, "perks": ["..."] },
    { "id": "pro", "name": "Про", "price": 300, "days": 30, "perks": ["..."] }
  ],
  "gifts": [ { "id": "rose", "name": "Роза", "emoji": "🌹", "price": 15, "rarity": "common", "proOnly": false, "locked": false, "lockText": null } ],
  "amulets": [ { "id": "horseshoe", "name": "Подкова", "emoji": "🧲", "price": 30, "description": "...", "locked": false, "lockText": null } ],
  "received": [GiftInstance]
}
```

### POST /api/shop/premium
`{ "tier": "standard|pro", "forFriendId"?: "f_..." }` → `{ "ok": true, "balance": 80, "tier": "standard" }`

### POST /api/shop/gift
`{ "giftId": "rose", "friendshipId": "f_...", "comment"?: "спасибо", "anonymous"?: false }`
→ `{ "ok": true, "gift": GiftInstance, "balance": 105 }`

### POST /api/gifts/:id/sell
→ `{ "ok": true, "balance": 120, "score": 52.0, "refund": 7 }`
(The receiver sells a received gift: gets points, chemistry drops.)

### POST /api/gifts/:id/upgrade
→ `{ "ok": true, "gift": GiftInstance, "balance": 95, "level": 2 }`

### POST /api/shop/amulet
`{ "amuletId": "dice", "friendshipId"?: "f_..." }`
→ `{ "ok": true, "balance": 95, "result": { "title": "...", "text": "...", "scoreDelta": 6, "pointsDelta": 5, "gift": GiftInstance|null } }`

### GET /api/points
→ `{ "balance": 120, "history": [ { "delta": 4, "reason": "streak", "at": 1730000000000 } ] }`

GiftInstance:
```json
{
  "id": "g_...", "giftId": "rose", "name": "Роза", "emoji": "🌹", "rarity": "common",
  "level": 1, "price": 15, "from": { "id": "...", "displayName": "..." } | null,
  "to": "u_...", "comment": "", "anonymous": false, "status": "active", "createdAt": 1730000000000
}
```

Anonymous gifts keep `anonymous: true` and return `from: null` to the receiver, so the sender stays hidden until they choose to reveal it.

---

## Realtime (WebSocket)

`ws://<host>:8080/ws?token=<token>`

Server → client events:
```json
{ "op": "ready", "online": ["u_..."] }
{ "op": "pong" }
{ "op": "message", "friendshipId": "f_...", "message": Message }
{ "op": "typing", "friendshipId": "f_...", "from": "u_..." }
{ "op": "presence", "userId": "u_...", "online": true }
{ "op": "friend_request", "friendshipId": "f_...", "from": User }
{ "op": "friend_accepted", "friendshipId": "f_..." }
{ "op": "friend_removed", "friendshipId": "f_..." }
{ "op": "handshake_invite", "challengeId": "h_...", "friendshipId": "f_..." }
{ "op": "handshake_update", "challengeId": "h_...", "status": "go" }
{ "op": "handshake_done", "challengeId": "h_...", "status": "confirmed" }
{ "op": "gift", "gift": GiftInstance }
{ "op": "premium", "tier": "standard" }
{ "op": "call_ringing", "callId": "c_..." }
{ "op": "call_invite", "callId": "c_...", "from": User, "friendshipId": "f_..." }
{ "op": "call_accepted", "callId": "c_..." }
{ "op": "call_declined", "callId": "c_..." }
{ "op": "call_ended", "callId": "c_...", "seconds": 61 }
```

Client → server events:
```json
{ "op": "typing", "friendshipId": "f_..." }
{ "op": "call_invite", "friendshipId": "f_..." }
{ "op": "call_accept", "callId": "c_..." }
{ "op": "call_decline", "callId": "c_..." }
{ "op": "call_end", "callId": "c_..." }
{ "op": "ping" }
```
Binary frames during an active call are relayed as raw 8 kHz mono 16-bit PCM to the other participant.
