# Rukopozhatie · Рукопожатие

**Two phones. One rhythm. A friendship you can physically feel.**

Rukopozhatie is a full-stack Android app with a real server behind it. Two people shake
their phones at the same time, the server compares the motion signals, and a shared
**session** is created only if the rhythms match. A session unlocks a private chat with
text, photos, video, files and voice messages, plus live voice calls.

Friendship itself is a game layer: chemistry, communication character, daily streaks,
points, premium tiers, gifts and amulets.

The interface is strictly monochrome — black, white and grey, vector icons only, no emoji.

[![Android APK](https://github.com/Volodymyr538/rukopozhatie/actions/workflows/android.yml/badge.svg)](https://github.com/Volodymyr538/rukopozhatie/actions/workflows/android.yml)
[![Server](https://github.com/Volodymyr538/rukopozhatie/actions/workflows/server.yml/badge.svg)](https://github.com/Volodymyr538/rukopozhatie/actions/workflows/server.yml)
[![Release](https://img.shields.io/github/v/release/Volodymyr538/rukopozhatie)](https://github.com/Volodymyr538/rukopozhatie/releases/latest)
[![License: MIT](https://img.shields.io/badge/license-MIT-white.svg)](LICENSE)

---

## The core mechanic

There is no QR code, no Bluetooth handshake and no “add me” link at the moment of
connection. The connection is the movement:

```
 phone A                        server                        phone B
    │                             │                             │
    │  start challenge            │                             │
    ├────────────────────────────►│◄─────────── accept ─────────┤
    │                             │                             │
    │◄────────── "go" ────────────┼────────── "go" ────────────►│
    │                             │                             │
    │  ~2.4 s accelerometer       │       ~2.4 s accelerometer  │
    ├────────────────────────────►│◄────────────────────────────┤
    │                             │                             │
    │        resample → z-score → cross-correlation ±lag         │
    │                             │                             │
    │◄──── match % + points ──────┼──── match % + points ──────►│
    │                             │                             │
    │  confirm                    │                    confirm  │
    ├────────────────────────────►│◄────────────────────────────┤
    │                             │                             │
    │◄───────── session saved, chat unlocked, streak continues ─►│
```

- Acceleration magnitude is resampled to 96 points and z-normalised.
- The maximum cross-correlation is searched over a lag of ±12 points, so the two
  people do not have to start shaking with millisecond precision.
- A match below **30%** is a miss. The failed challenge expires immediately and a new
  attempt can be started without waiting for a cooldown.
- Shake points (1–3) depend on average motion energy; confirmation points (1–5) depend
  on the match percentage.

## Features

**People**
- Registration and login, display name, bio, points and subscription state.
- Friend requests by `@username`, accept/decline, remove, online presence.
- Friendship ring: 0–100% chemistry with a daily cap so it cannot be farmed with spam.
- Communication character for each side: tender, friendly, calm, tense, toxic.
- Streaks from daily handshakes or five messages in a day; the streak awards 1–10 points.

**Sessions**
- Every confirmed handshake is stored as a session with match %, points and streak.
- A session opens a private chat: text, photos, video, arbitrary files and voice notes.
- Messages are delivered over WebSocket; typing indicators and system events included.
- Voice calls use WebSocket signalling and relayed 8 kHz mono PCM. If the microphone
  is denied, the call still connects silently instead of failing.

**Economy**
- Points shop: Standard and Pro subscriptions for yourself or a friend.
- Premium adds features without taking away the free ones (Pro opens the legendary
  gift and extended perks; Standard unlocks the owl amulet and streak protection).
- Gifts from the Telegram-like catalog: rose, heart, bear, star, crown, crystal, comet,
  phoenix. Optional comment, optional anonymity, visible on the profile.
- The receiver can sell a gift for points (chemistry drops) or upgrade it to a new style
  (chemistry rises).
- Amulets: guaranteed boost, 50/50 outcomes, or full chaos with a gift attached.

## Tech stack

| Layer | Choice |
|---|---|
| Android | Kotlin 2.0, Jetpack Compose (Material 3), single activity, manual navigation |
| Networking | OkHttp + `org.json`, plain REST and a raw WebSocket client |
| Audio | `AudioRecord` / `AudioTrack`, PCM relayed through the server |
| Server | Node.js 24, Express, `ws`, built-in `node:sqlite` — zero native dependencies |
| Storage | SQLite + files on disk served by unguessable UUID |
| CI | GitHub Actions: debug APK, server tests, Docker image |

No Retrofit, no kotlinx.serialization, no navigation-compose, no local Android SDK needed
for development: the APK is built by GitHub Actions.

## Repository layout

```
android/                    Android client
  app/src/main/java/com/handshake/app/
    MainActivity.kt         app shell, navigation, call overlay
    Api.kt Store.kt         REST client, state, repository
    Models.kt               DTOs for handshake, friendship, chat, shop
    HandshakeScreen.kt      accelerometer recording and confirmation
    ChatScreen.kt           chat, attachments, voice notes, calling
    CallManager.kt          WebSocket signalling + PCM audio
    ShakeDetector.kt        motion capture and energy
    Components.kt Theme.kt  monochrome design system and vector icons
server/                     Node 24 server
  src/
    index.js                HTTP, REST, /files, WebSocket upgrade
    handshake.js            challenge lifecycle
    matching.js             signal comparison (pure function)
    friendship.js           chemistry, vibes, streaks
    economy.js              points, shop, gifts, amulets
    realtime.js             presence, chat, calls, PCM relay
    routes/                 auth, friends, handshake, shop
  test/                     17 tests: e2e and unit
docs/API.md                 complete REST/WebSocket contract
.github/workflows/          APK build, server tests and Docker build
```

## Run the server

Requires **Node.js 24** (minimum 22.5 because of the built-in `node:sqlite`).

```bash
cd server
npm ci
npm run seed      # demo friends mira/lia with history and a saved session
npm start         # http://0.0.0.0:8080
```

Demo accounts after seeding:

```
mira / secret1
lia  / secret1
```

Environment variables:

| Variable | Default | Meaning |
|---|---|---|
| `PORT` | `8080` | HTTP/WebSocket port |
| `DATA_DIR` | `server/data` | SQLite database and token secret |
| `UPLOAD_DIR` | `server/uploads` | chat attachments |
| `SECRET` | generated | HMAC key for tokens |
| `ALLOW_DEV` | off | enables `POST /api/dev/grant` |

Docker:

```bash
cd server
docker build -t rukozhatie-server .
docker run -p 8080:8080 -v rukozhatie:/data rukozhatie-server
```

Tests:

```bash
cd server && npm test
```

The full contract is in [docs/API.md](docs/API.md).

## Android app

Download the latest APK from [Releases](https://github.com/Volodymyr538/rukopozhatie/releases/latest),
or grab the `handshake-debug-apk` artifact from the latest **Android APK** workflow run.

The APK is built exclusively in CI:

1. Create a repository and push `main`.
2. The workflow installs JDK 17 and Android SDK 35, caches Gradle and runs
   `./gradlew :app:assembleDebug`.
3. Download `app-debug.apk` from the run artifacts.

On the login screen, set the server address:

- emulator: `http://10.0.2.2:8080`
- phone on the same Wi-Fi: `http://<computer-ip>:8080`
- production: your HTTPS deployment (the WebSocket URL becomes `wss://` automatically)

Cleartext HTTP is allowed explicitly for local testing.

## Try the handshake with two phones

1. Start the server and run `npm run seed` on a computer.
2. Install the APK on two phones (or an emulator and a phone).
3. Set the same server address on both.
4. Sign in as `mira` on the first and `lia` on the second.
5. On both, open the friend and tap **Рукопожатие**. The second client joins the room
   and starts the countdown automatically.
6. After the **go** signal, shake both phones vigorously for about two seconds, ideally
   with a similar rhythm.
7. When the percentage appears, both tap **Подтвердить**. A session is saved, points and
   the streak are awarded, and chat plus calling are unlocked.

A match below 30% shows **Ещё раз** and starts a new round immediately.

## Scoring and chemistry

- **Signal**: acceleration magnitude in g, resampled to 96 points, z-normalised.
- **Match**: maximum cross-correlation over ±12 lags; threshold 0.3.
- **Shake points**: 1–3 from average motion energy.
- **Confirm points**: `1 + round(match × 4)` → 1–5.
- **Chemistry**: starts at 50. Messages are dampened to at most +3 / −6 per day;
  handshake +2, gift +1, gift upgrade +3, gift sold −5; amulets vary.
- **Daily gameplay cap** for shake, confirm and streak points: 60.

## Honest limitations

- SQLite and the WebSocket hub live in one process: this is a real single-node server,
  not a horizontally scalable platform.
- Calls are not WebRTC. Audio is relayed as raw PCM, enough for a one-to-one demo but
  a production build would need WebRTC and TURN.
- Files are limited to 25 MB and served by unguessable UUID without authorization,
  like direct links in messengers.
- Tokens live for 30 days; production should add refresh and revocation.
- Passwords are hashed with scrypt, but any public deployment still needs HTTPS,
  backups and a proper secret.
- The app UI is in Russian; the code and documentation are in English.

## License

[MIT](LICENSE) © 2026 Volodymyr538
