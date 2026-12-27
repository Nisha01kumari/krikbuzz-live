# Krikbuzz Live

A real-time cricket match centre: live scoreboard, ball-by-ball feed, over predictions with a leaderboard, fan chat with moderation, AI commentary and "Ask the match". Built for a hiring challenge, with Claude as a pair programmer (see [PROMPTS.md](PROMPTS.md)).

**Live link:** https://krikbuzz-live-5i2r.onrender.com

> The app runs on Render's free plan. It sleeps after 15 minutes without traffic, and the first request after that can take about a minute. Open the link once to wake it up.

## What it does

- **Live scoreboard and ball feed.** A simulator plays a demo match (India vs Australia, one ball every 2.5 s) and every ball is saved with an increasing `seq`.
- **Real-time delivery.** Every ball is pushed to all connected fans over a WebSocket. A fan who reconnects gets the missed balls replayed, in order.
- **Predictions and leaderboard.** Fans predict the runs of an over; scoring updates the leaderboard live.
- **Fan chat.** Rate limited, with two-layer moderation (a local word filter and an AI check).
- **AI commentary.** One short line per ball, grounded on that ball's facts, checked by a validator, with a template fallback.
- **Ask the match.** Fans ask questions in plain English and get answers computed from the recorded balls.
- **Auth and roles.** Signup and login with JWT; the `admin` role controls the simulator.
- **React client.** Login, scoreboard, ball feed, Predict, Board, Chat and Ask tabs, a connection banner, and a layout that works on a 360 px phone.

## Architecture

The full design is in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md). In short:

```mermaid
flowchart LR
  C[React client] -- REST + Bearer token --> API[Spring Boot API]
  C <-- WebSocket /ws --> HUB[WebSocket hub]
  SIM[Ball simulator] --> DB[(MySQL / TiDB)]
  SIM --> HUB
  API <--> DB
  API --> GROQ[Groq LLM]
  SIM --> COM[Commentator]
  COM --> GROQ
  COM --> DB
  COM --> HUB
```

One service serves the API, the WebSocket and the built React app. That means one URL, no CORS, and one container to deploy.

## Tech stack and why

| Part | Choice | Why |
|---|---|---|
| Backend | Spring Boot 4.0.11, Java 21, Maven | Mature, strong security and test support |
| Data access | `JdbcClient` (no JPA) | Plain SQL is easy to read, and `seq` and prediction rules are SQL constraints |
| Auth | Spring Security, JWT (HS256, 120 min), BCrypt | Stateless, works the same for REST and tests |
| Realtime | Spring WebSocket (raw handler) | Matches the `/ws?matchId=&since=` contract directly |
| Database | MySQL 8 locally, TiDB Cloud Starter on Render | MySQL-compatible, free hosted tier |
| AI | Groq (`openai/gpt-oss-20b`) | Fast and free tier, behind our own limits and checks |
| Frontend | React 19 + Vite 8 | Fast to build; Spring Boot serves the built files |
| Hosting | Docker (multi-stage) on Render | One container, supports long-lived WebSockets |

## How the important parts work

### Ball data and `seq`
Each ball has a `seq` per match: `MAX(seq) + 1`, and it never resets, even when the demo match loops (a `cycle` column tells the loops apart). `UNIQUE(match_id, seq)` stops duplicates and also serves as the index for catch-up queries. `over` and `ballInOver` are 0-based, so the UI shows `over + 1`. A wide or no-ball is not a legal ball and does not advance the over. The scoreboard is a pure function of the stored balls.

A ball message is flat:

```json
{"type":"ball","matchId":"demo","seq":42,"innings":1,"over":6,"ballInOver":2,
 "batter":"...","bowler":"...","runs":4,"extraType":null,"extras":0,
 "isLegal":true,"wicket":false,"wicketType":null,"ts":1766800000000}
```

### Reconnect replay
The WebSocket URL is `/ws?matchId=demo&since=N`.

- Without `since`, the fan gets live balls only.
- With `since=N`, the server does three things in order: (1) registers the fan and buffers live balls, (2) replays every saved ball with `seq > N` from the database in chunks of 500, (3) flushes the buffer, skipping anything already sent, and goes live. So there is no gap (a ball is saved before it is broadcast) and no duplicate (the server tracks the last `seq` it sent).
- The client remembers the last `seq` it saw and sends it when it reconnects.
- The first message is a `hello`. Other messages are events: `leaderboard`, `chat` and `commentary` (matched to a ball by `seq`).
- Every fan has a bounded outbox (256 messages) and its own sender thread, so broadcasting never waits for a slow network. A fan whose outbox is full is dropped and recovers with `since`. A ping goes out every 25 s and a fan with no reply for 60 s is removed.
- `/ws` is public and read-only, because a browser WebSocket cannot send an Authorization header. Everything that writes (chat, predictions) goes through authenticated REST.

### Predictions and leaderboard
`POST /api/matches/:id/predictions` takes `{innings, over, bucket}` where the bucket is `0-5`, `6-10` or `11+`.

- One prediction per fan per over, and it cannot be changed (`409 already_predicted`).
- It is locked once a legal ball of that over already exists (`409 prediction_locked`). A bad innings, over or bucket gives `400`.
- An over is finished when it has 6 legal balls, or any later ball exists. The server then scores it: **exact bucket 10 points, neighbouring bucket 3 points, otherwise 0**. Scoring is re-checked after every ball and is safe to repeat.
- After scoring, a `leaderboard` event is pushed. The leaderboard sums the points, with shared ranks for ties (1, 1, 3).

### Fan chat and moderation
- Checks run in this order: empty text, length (max 300 characters), match exists, **rate limit (5 messages per 10 seconds per fan)**, **moderation**, save, broadcast. The rate limit comes before moderation so spam never reaches the AI.
- **Layer 1, local filter:** whole-word matching on a banned list. It handles repeated letters and simple disguises (`f u c k`, `f*ck`, leet) and avoids false positives such as "mishit".
- **Layer 2, AI check:** it can only add blocks. The fan's text is wrapped in tags and treated as data, which reduces prompt injection. If the AI is down, the message passes only because the local filter already passed it (fail-open after the local check).
- A blocked message gets `422 {"error":"message_blocked"}`; too many messages get `429` with `Retry-After`.

### AI features and how they are stopped from inventing stats
- **Commentary:** the model sees only the facts of **that one ball** (over, batter, bowler, runs, extra, wicket yes/no). It never sees the team total, wickets or run rate. A validator rejects any line that contains a number not in the facts, score-like text (`8/1`, `8 for 1`), milestone words ("fifty", "century"), or claims that contradict the facts (a wicket when `wicket: no`, a boundary when runs are not 4 or 6). A rejected line is retried and then replaced by a template line. Commentary runs on its own thread with at most 3 calls at once, a timeout, one retry, and an immediate template when all slots are busy, so it can never delay the ball feed.
- **Ask the match:** the AI only picks the type of question from a fixed list (top scorer, top wicket taker, current score, run rate, wickets, boundaries, sixes, last N balls, over summary, unsupported). The answer is built from the recorded balls with parameterised SQL, so every number comes from the database. An unknown or unsupported question gets "I can only answer from this match's recorded balls." If the AI does not answer, a keyword matcher takes over.
- **Budget:** the Groq free tier allows about 10 requests per minute and 100 per day, shared by moderation, commentary and Ask. `AiBudget` caps commentary at 3 per minute and 30 per day, and Ask at 3 per minute and 30 per day.

### Security
- Passwords are hashed with BCrypt. Signup has no role field, so a `role` sent by the client is ignored; the admin account is created from `ADMIN_EMAIL` and `ADMIN_PASSWORD`.
- `/api/**` needs a Bearer token except `/api/health` and `/api/auth/**`. `/api/admin/**` and `/api/matches/*/simulate` need the admin role. Anonymous requests get `401`, a wrong role gets `403`.
- Response headers: Content-Security-Policy (own origin only), Referrer-Policy `no-referrer`, `X-Frame-Options: DENY`, `nosniff`.
- API request bodies are limited to 16 KB (`413`), and chunked uploads without a size are refused (`411`).
- After 10 **failed** logins for one email in a minute, that email gets `429` with `Retry-After`. Only failed logins count, so a real user logging in again is never blocked. A loose per-IP limit protects the CPU from BCrypt floods.
- Spring's default generated-password user is removed.
- Secrets live only in environment variables. `.env` is never committed.

## API

Errors use `{"error": "<reason>"}`. Validation errors (`400`) also include `fields`.

| Method | Path | Auth | Notes |
|---|---|---|---|
| GET | `/api/health` | none | `{"status":"ok"}` |
| POST | `/api/auth/signup` | none | `{email, password, name}` returns `{token, user}` (`400`, `409` duplicate) |
| POST | `/api/auth/login` | none | `{email, password}` returns `{token, user}` (`401`, `429`) |
| GET | `/api/matches` | Bearer | Array of matches, each with a `scoreboard` |
| GET | `/api/matches/:id` | Bearer | One match with its scoreboard (`404`) |
| GET | `/api/matches/:id/balls?since=` | Bearer | `{balls:[...]}` after the cursor, in order, at most 1000 per call (`400`, `404`) |
| GET | `/api/matches/:id/leaderboard?limit=20` | Bearer | Array of fans with points (limit 1 to 100) |
| POST | `/api/matches/:id/predictions` | Bearer | `201`, `409 already_predicted`, `409 prediction_locked`, `400`, `404` |
| GET | `/api/matches/:id/chat?limit=50` | Bearer | Latest messages, oldest first |
| POST | `/api/matches/:id/chat` | Bearer | `201`, `400`, `404`, `422 message_blocked`, `429` |
| POST | `/api/matches/:id/ask` | Bearer | `{question}` returns `{answer}` |
| POST | `/api/matches/:id/simulate` | Admin | Plays one extra simulated ball for the match (handy for demos and tests) |
| WS | `/ws?matchId=&since=` | public | Live and replayed events |

## Run locally

You need Java 21+, Node 20+ and MySQL 8. No separate Maven install is needed; use the Maven Wrapper.

**Backend** (set the variables below in your shell first):

```bat
cd backend
mvnw.cmd spring-boot:run
```

**Client (development, with hot reload):**

```bat
cd client
npm install
npm run dev
```

Open http://localhost:5173. Vite forwards `/api` and `/ws` to the backend on port 8080 (see `client/vite.config.js`).

**Single-service mode (what production does):**

```bat
cd client
npm run build
xcopy /E /I /Y dist ..\backend\src\main\resources\static
cd ..\backend
mvnw.cmd spring-boot:run
```

Open http://localhost:8080.

## Environment variables

Spring Boot does not read `.env` by itself: set the variables in your shell or on the host (Render: Environment tab). `.env.example` lists the names. Never commit real values.

| Variable | Used for | Default |
|---|---|---|
| `PORT` | HTTP port (Render sets it) | `8080` |
| `DB_URL`, `DB_USER`, `DB_PASS` | JDBC URL, user and password of MySQL | local MySQL |
| `JWT_SECRET` | Signing key for tokens (at least 32 characters) | none (required) |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | The admin account created at startup | none |
| `SIMULATOR_ENABLED` | Runs the ball simulator | `false` |
| `GROQ_API_KEY` | Groq API key | none (AI falls back to templates and keywords) |
| `GROQ_MODEL` | Groq model | `openai/gpt-oss-20b` |
| `GROQ_TIMEOUT_MS` | Timeout for one AI call | `3000` |

## Tests

```bat
cd backend
mvnw.cmd test
```

- More than 230 unit and web-layer tests: scoring, simulator, scoreboard, WebSocket hub and replay, auth, rate limiters, moderation, the AI validator and fallbacks, the body-size filter.
- **Contract tests** call a running server the way a client would (auth, roles, `since` replay, predictions, chat limits, security headers, oversized body, login lock). They run only when `CONTRACT_BASE_URL` is set:

```bat
set CONTRACT_BASE_URL=https://krikbuzz-live-5i2r.onrender.com
mvnw.cmd test -Dtest=ContractTest,HardeningContractTest
```

  For the admin check, also set `CONTRACT_ADMIN_EMAIL` and `CONTRACT_ADMIN_PASSWORD` in the same window. The prediction test skips itself in the last overs of an innings, so run it again if it is skipped.
- **Load test** (`tools/ws-load-test.mjs`): opens many WebSocket clients and checks that every ball reaches every client. On the live URL, 50 clients all connected, 0 balls were missed, and the worst gap between clients for the same ball was 164 ms. This was one run from one laptop.

## Deploy

The `Dockerfile` has three stages: build React with Node, build the Spring Boot jar with the React files inside it, and run the jar on a small Java runtime. Render builds this image from the `main` branch on every push.

## What breaks first at 100,000 fans

1. **The per-ball scoreboard refetch.** After each ball, every client asks the API for the scoreboard, which is 100,000 requests and database reads per ball. Fix: send the scoreboard inside the WebSocket message, or compute it once per `seq` and cache it.
2. **One server holds all the connections.** The WebSocket hub and rate limiters are in memory. Fix: several instances behind a load balancer, with Redis pub/sub to fan out balls and shared counters for limits.
3. **The database.** Reads for replay and leaderboard would need caching or a read replica.
4. **The AI.** The Groq free tier is tiny, so commentary is generated once per ball and shared (as now), never per fan.

## Known limitations

- The WebSocket hub, the chat limiter and the auth limiter are per instance and reset on restart. The simulator runs only on the instance that holds the database lock, so a fan connected to another instance would not get live balls. Render runs one instance, so this does not show today.
- A prediction can slip in during the few milliseconds between the lock check and the insert. Predictions for overs that are never played stay unscored, and leaderboard points add up across demo loops.
- The Groq free tier is small. When it is exhausted, commentary uses templates and Ask uses keywords. If the AI is down, moderation relies on the local filter alone.
- A chat message waits for the moderation check, so it can take 0.3 to 1.5 s (at most 3 s) when the AI is slow.
- Render's free plan sleeps, and the first request is slow.
- The token is kept in `localStorage`, so a future XSS bug would expose it. The CSP lowers that risk.
- TiDB (hosted database) ignores CHECK constraints, so the same rules are enforced in code.
- The match is simulated; there is no real cricket data feed.

## AI-assisted development

I used Claude as a pair programmer: learn prompts first, small build prompts, my own review, tests, and a log of the prompts in [PROMPTS.md](PROMPTS.md). Decisions I changed or rejected, and what could break at each step, are in [NOTES.md](NOTES.md).

## Test logins

- **Fan:** open the live link and sign up with any email (for example `grader1@example.com`) and a password of at least 8 characters. Every new account is a `fan`.
- **Admin:** the admin account is created on the server from `ADMIN_EMAIL` and `ADMIN_PASSWORD`, so its password is not published in this public repo. The admin-only endpoint (`POST /api/matches/demo/simulate`) is covered by `ContractTest` when you set `CONTRACT_ADMIN_EMAIL` and `CONTRACT_ADMIN_PASSWORD`.

## Test logins

Live app: https://krikbuzz-live-5i2r.onrender.com

| Role | How to get it |
|------|---------------|
| Fan | Sign up with any email, for example `grader1@example.com`, and a password of at least 8 characters. Every new account is a fan. |
| Admin (demo) | Email `demoadmin@example.com`, password `volleyball123` |

The demo admin can only play one extra simulated ball
(`POST /api/matches/demo/simulate`). It is a dedicated demo account and its
password is used nowhere else.