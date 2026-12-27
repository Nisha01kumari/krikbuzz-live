# Krikbuzz Live

Real-time cricket match centre: live scoreboard, ball-by-ball feed, predictions,
leaderboard, fan chat, AI commentary and "Ask the match".

Stack: Java 21, Spring Boot (Maven), raw Spring WebSocket (no STOMP), Spring Security
with JWT, MySQL 8, React + Vite (mobile-first). One service serves API, WebSocket and UI.

Deadline: 27 Dec 11:59 PM (target: submit by 6 PM).

## Rules for Claude
- Explain before coding. Write small, reviewable pieces.
- Comment tricky logic. Write at least one test for every piece of business logic.
- Never invent features outside the brief. Say what could break.
- I am a fresher: explain simply and quiz me after each step.

## API contract (never change)
- GET  /api/health -> { "status": "ok" }
- POST /api/auth/signup {email,password,name} -> { "token", "user" }
- POST /api/auth/login {email,password} -> { "token", "user" }
- Auth uses a Bearer token.
- GET  /api/matches
- GET  /api/matches/:id/balls?since=<seq> -> { "balls": [...] } (every ball after seq)
- WS   /ws?matchId=<id>&since=<seq> : each ball is JSON with "type":"ball" and an
  increasing integer "seq"
- POST /api/matches/:id/predictions {innings, over, bucket}; bucket: "0-5" | "6-10" | "11+"
- GET  /api/matches/:id/leaderboard
- POST /api/matches/:id/chat {text}
- POST /api/matches/:id/ask {question} -> { "answer": "..." }
- POST /api/matches/:id/simulate (admin only)

## Requirements
- M1 Auth; roles fan and admin enforced on the server (10 pts)
- M2 Every ball stored with seq; runs, wickets, overs (legal balls only), run rate (12)
- M3 Every ball to every fan within 1 s; replay missed balls in order before live (20)
- M4 Predict the next over; lock at over start; one per fan per over; 10 for the right
  bucket, 3 for the next one; live leaderboard (15)
- M5 Chat; 5 messages per 10 s; AI moderation returns HTTP 422 (10)
- M6 One AI commentary line per ball, never blocking the feed; "Ask the match" from
  stored data only, refusing what it can't answer (18)
- M7 Responsive UI; loading, empty and error states; keyboard and screen-reader basics
- Engineering: contract tests, unit tests, docs, commits, UX (15)
- G1 2 instances with Redis pub/sub. G2 AI innings summary.
- Bonus (+30): wicket push notifications, offline PWA scorecard, voice Ask.

Demo match: id "demo", at least one ball every 3 s, loops forever.

## Design traps to handle
- The demo match loops, so balls and predictions need a server-side `cycle` column.
  Prediction unique key: (match_id, cycle, user_id, innings, over_no).
  Scoreboard uses only the current cycle. seq never resets.
- Spring's WebSocketSession is not safe for concurrent sends: wrap each session in
  ConcurrentWebSocketSessionDecorator.

## Response shapes as built (the contract above says what; this says exactly how)
These are the real shapes the server returns. Tests and the client rely on them.

### Errors
- Every error body is `{"error": "<reason>"}`, for example `message_blocked`, `already_predicted`.
- Validation errors (400) are `{"error":"validation_failed","fields":{"email":"..."}}`.
- Anonymous request to a protected route: 401. Wrong role: 403.

### Auth
- Signup and login return 200 with `{"token": "...", "user": {"id", "email", "name", "role"}}`. The role is `fan` for every new user; a `role` in the request body is ignored. No password or hash is ever returned.
- Wrong email or password: 401 (the same message for both). Duplicate email: 409. Bad input: 400.
- After 10 failed logins for one email in a minute: 429 `rate_limited` with a `Retry-After` header.

### Matches
- `GET /api/matches` returns an array. `GET /api/matches/:id` returns one. Each item is
  `{"id","teamA","teamB","status","oversLimit","currentCycle","scoreboard"}`.
- `scoreboard` is `{"innings","runs","wickets","legalBalls","overs","runRate","extras","currentOver":[ball,...],"batters":[...],"bowlers":[...],"isInningsOver"}`. `overs` is text like `4.2`. It is computed from the balls of the current cycle.
- `GET /api/matches/:id/balls?since=N` returns `{"balls":[ball,...]}` in increasing `seq`, at most 1000. A bad `since` gives 400, an unknown match gives 404.

### A ball
```json
{"type":"ball","matchId":"demo","seq":42,"innings":1,"over":6,"ballInOver":2,
 "batter":"...","bowler":"...","runs":4,"extraType":null,"extras":0,
 "isLegal":true,"wicket":false,"wicketType":null,"ts":1766800000000}
```
`over` and `ballInOver` are 0-based (the UI shows `over + 1`). `runs` is off the bat; `extras` is separate. `ts` is epoch milliseconds.

### WebSocket `/ws?matchId=&since=` (public, read-only)
- No `since`: live only. `since=N`: replay everything after N in order, then live.
- First message: `{"type":"hello"}`.
- Ball: the flat object above.
- Events (no `seq` ordering, only to fans already live):
  - `{"type":"leaderboard"}`: the client should refetch the leaderboard.
  - `{"type":"chat","id","userId","name","text","ts"}`
  - `{"type":"commentary","seq":N,"text":"..."}`: attach to the ball with that `seq`.
- Bad input (missing matchId, bad `since`, unknown match) closes the socket with code 1007.

### Predictions
- `POST /api/matches/:id/predictions {innings, over, bucket}`: 201 with an echo of the prediction: `{"matchId","innings","over","bucket"}`.
- 400 `invalid_bucket`, `invalid_innings`, `invalid_over` or `invalid_request`; 404 `match_not_found`; 409 `prediction_locked` (a legal ball of that over already exists); 409 `already_predicted`.
- Scoring: exact bucket 10, neighbouring bucket 3, otherwise 0.

### Leaderboard
- `GET /api/matches/:id/leaderboard?limit=20` returns an array ordered by points, each item `{"rank","userId","name","points"}`, with shared ranks for ties (1, 1, 3). `limit` is clamped to 1 to 100.

### Chat
- `POST /api/matches/:id/chat {text}`: 201 with the saved message `{"id","matchId","userId","name","text","ts"}`.
- 400 `empty_message` or `message_too_long` (over 300 characters); 404 unknown match; 429 `rate_limited` with `Retry-After` (5 messages per 10 s); 422 `message_blocked` (moderation).
- Check order: empty, length, match exists, rate limit, moderation, save, broadcast.
- `GET /api/matches/:id/chat?limit=50` returns the latest messages (same shape as above), oldest first.

### Ask
- `POST /api/matches/:id/ask {question}` returns `{"answer":"..."}`. A question that cannot be answered from the recorded balls gets the refusal text "I can only answer from this match's recorded balls."

### Simulate
- `POST /api/matches/:id/simulate` (admin only) plays one extra simulated ball. Anonymous: 401. Fan: 403.

### Other limits and headers
- API bodies over 16 KB get 413; chunked bodies without a size get 411.
- Every response carries a Content-Security-Policy, `X-Frame-Options: DENY`, `Referrer-Policy: no-referrer` and `X-Content-Type-Options: nosniff`.