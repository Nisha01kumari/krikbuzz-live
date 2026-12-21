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
