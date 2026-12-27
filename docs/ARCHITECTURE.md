# Architecture

This document explains how Krikbuzz Live is built and why. The short version is in the [README](../README.md).

## 1. The big picture

One Spring Boot service does everything: REST API, WebSocket hub, ball simulator, AI calls, and serving the built React app. It talks to one MySQL-compatible database and to the Groq API.

```mermaid
flowchart LR
  subgraph Browser
    UI[React client]
  end
  subgraph Render["One Render container (Spring Boot)"]
    API[REST controllers]
    HUB[WebSocket hub]
    SIM[Ball simulator]
    COM[Commentator]
    ASK[Ask the match]
    MOD[Chat moderation]
  end
  DB[(MySQL / TiDB)]
  LLM[Groq LLM]

  UI -- REST + Bearer token --> API
  UI <-- WebSocket /ws --> HUB
  SIM --> DB
  SIM --> HUB
  SIM --> COM
  COM --> LLM
  COM --> DB
  COM --> HUB
  API --> DB
  API --> ASK
  API --> MOD
  ASK --> LLM
  MOD --> LLM
```

**Why one service:** one URL, no CORS, one container, and WebSockets work without extra infrastructure. The cost is that everything scales together (see section 8).

## 2. What happens when a ball is played

The order matters: a fan must never see a ball that is not saved.

```mermaid
sequenceDiagram
  participant S as Simulator (every 2.5 s)
  participant D as Database
  participant H as WebSocket hub
  participant F as Fans
  participant C as Commentator
  participant L as Groq

  S->>D: save ball (seq = MAX + 1)
  S->>H: broadcast ball (serialized once)
  H->>F: ball message to every live fan
  S->>D: score finished overs, update leaderboard
  S->>H: leaderboard event
  S->>C: submit(ball) and return at once
  C->>L: facts of this ball only (own thread, max 3 at once)
  L-->>C: one line, or timeout
  C->>C: validate, else use a template
  C->>D: save commentary
  C->>H: commentary event (matched to the ball by seq)
```

Commentary runs on its own thread, so a slow or failing AI can never delay a ball.

## 3. Reconnect: how a fan gets the balls they missed

The client remembers the last `seq` it saw and connects with `/ws?matchId=demo&since=<lastSeq>`. The server does this in order:

1. **Register** the fan in the match room and start buffering live balls for that fan.
2. **Replay** every saved ball with `seq > since` from the database, in chunks of 500.
3. **Flush** the buffer, skipping any `seq` already sent, then switch the fan to live.

Why it has no gap and no duplicate: a ball is saved (time t1) before it is broadcast (time t2). A fan registered before t2 receives it by broadcast; otherwise the replay query (which runs after registering) already contains it. The server tracks the last `seq` it sent to each fan, so it never sends one twice.

Protecting the server from slow fans: every fan has a bounded outbox (256 messages) and its own sender thread. Broadcasting only offers a message to the queue and never waits for the network. A fan whose outbox is full is dropped and recovers with `since`. A ping goes out every 25 s, and a fan with no reply for 60 s is removed.

`/ws` is public and read-only, because a browser WebSocket cannot send an Authorization header. Everything that writes goes through authenticated REST.

## 4. Data model

| Table | Purpose | Important rules |
|---|---|---|
| `users` | Fans and the admin | Unique email, BCrypt hash, role (`fan` or `admin`) |
| `matches` | The demo match (India vs Australia) | `current_cycle`, `overs_limit` |
| `balls` | Every delivery | `UNIQUE(match_id, seq)`; `over` is 0-based; `runs` is off the bat and `extras` is separate; commentary is stored with the ball |
| `predictions` | One prediction per fan per over | `UNIQUE(match_id, cycle, user_id, innings, over_no)`; scored flag and points |
| `chat_messages` | Chat history | Saved only after moderation passes |

- `seq` is `MAX(seq) + 1` per match and never resets. The unique key is the last defence if two writers race.
- The demo match loops forever; the `cycle` column separates the loops. The scoreboard only uses the current cycle.
- The unique key is also a B-tree index, so a catch-up query seeks straight to the cursor instead of scanning all balls. The cost depends on the rows returned, not on the table size.
- The scoreboard is a pure function of the ball list, so it can be recomputed and tested without a database.
- The hosted TiDB database ignores CHECK constraints, so roles and buckets are also validated in code.

## 5. Predictions and scoring

- Buckets: `0-5`, `6-10`, `11+` runs in an over.
- One prediction per fan per over. It is locked as soon as a legal ball of that over exists.
- An over is finished when it has 6 legal balls, or any later ball exists. Over runs are the sum of `runs + extras`.
- Exact bucket scores 10, the neighbouring bucket 3, anything else 0. Scoring runs after every ball and is safe to repeat (it uses a `scored` flag).
- The leaderboard sums the points with shared ranks for ties.

## 6. AI design

The rule is: **the AI writes words, the database provides numbers.**

| Feature | What the AI gets | What guards it |
|---|---|---|
| Commentary | Facts of one ball only (over, batter, bowler, runs, extra, wicket yes/no) | Validator rejects digits not in the facts, score-like text, milestone words, and claims that contradict the facts; retry once; then a template |
| Ask the match | The question only, to pick one intent from a fixed list | Answers come from parameterised SQL on the recorded balls; unknown intent means "unsupported"; keyword matcher if the AI is down |
| Chat moderation | The message, wrapped in tags and treated as data | Local filter runs first; the AI can only add blocks; fail-open only after the local filter passed |

Cost and failure control:

- All AI calls go through a small `LlmClient` interface, so tests use a fake.
- Every failure (no key, timeout, bad JSON) returns "no answer", and each feature has a fallback.
- `AiBudget` caps commentary and Ask at 3 calls per minute and 30 per day each, because the Groq free tier allows about 10 per minute and 100 per day for everything.

## 7. Security

| Layer | What we do |
|---|---|
| Passwords | BCrypt; the same 401 for an unknown email and a wrong password |
| Tokens | JWT (HS256, 120 minutes), secret from an environment variable; the role is read from the signed token |
| Roles | Signup has no role field (mass assignment is impossible); `hasRole('ADMIN')` runs on the server; 401 for anonymous, 403 for a wrong role |
| Headers | Content-Security-Policy for our own origin only, `X-Frame-Options: DENY`, `Referrer-Policy: no-referrer`, `nosniff` |
| Input size | API bodies over 16 KB get `413`; chunked uploads without a size get `411` |
| Abuse limits | Chat: 5 messages per 10 s per fan. Login: 10 failed attempts per email per minute, then `429` with `Retry-After`. A loose per-IP limit stops BCrypt floods |
| Secrets | Only in environment variables (local `.bat` outside the repo, Render Environment tab); `.env` is never committed |

## 8. What breaks first at 100,000 fans

1. **Per-ball scoreboard refetch.** After each ball every client calls the API, which is 100,000 requests and database reads per ball. Fix: put the scoreboard in the WebSocket message, or compute it once per `seq` and cache it.
2. **One process holds every connection.** The hub and the limiters are in memory. Fix: several instances behind a load balancer; Redis pub/sub to fan balls out to every instance; shared counters for the limiters.
3. **Database reads.** Replay and the leaderboard would need caching or a read replica.
4. **AI cost.** Commentary is generated once per ball and shared by everyone, never per fan. The free tier would need a paid plan.

## 9. Key decisions

| Decision | Why | What we gave up |
|---|---|---|
| Raw WebSocket, not STOMP | Direct match with the `/ws?matchId=&since=` contract and full control of replay | No built-in topics or broker |
| `JdbcClient`, not JPA | Plain SQL is easy to read and explain; unique keys do the hard work | More SQL by hand |
| Bounded outbox per fan | One slow phone cannot slow everyone | A very slow fan is dropped and must reconnect |
| Commentary on its own thread | The ball feed never waits for the AI | A line can arrive a moment after its ball |
| Fail-open moderation after the local filter | A provider outage must not stop the chat | A few messages the AI would have blocked can pass |
| Public `/ws` | A browser socket cannot send an Authorization header | Read-only data is visible without a login |
| In-memory limiters | Simple and fast for one instance | Counters are per instance and reset on restart |

## 10. Code map

Backend root: `backend/src/main/java/com/krikbuzz/backend/`

| Package | Contents |
|---|---|
| `auth` | Signup, login, JWT service and filter, admin seeding, login rate limiter |
| `config` | Security configuration, body-size filter, API error handler |
| `match` | Ball model, scoreboard, ball generator, simulator and its scheduler, REST controller |
| `ws` | WebSocket config, hub, per-fan connection, socket handler |
| `prediction` | Prediction service, scoring rules, leaderboard |
| `chat` | Chat service, rate limiter, local and AI moderation |
| `ai` | Commentator, commentary text and validator, AI budget |
| `ask` | Intent classifier, answer writer, Ask service |
| `llm` | `LlmClient` interface and the Groq client |
| `health` | Health endpoint |

Client: `client/` (React 19 + Vite 8). Tools: `tools/ws-load-test.mjs`. Deploy: `Dockerfile` (multi-stage).