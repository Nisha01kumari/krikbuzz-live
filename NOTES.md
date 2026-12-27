# NOTES

Three lines per step: what I built, why, and what could break.

## Step 0: AI workspace
- Built: git repo and `CLAUDE.md` with the exact API contract and rules for Claude.
- Why: Claude should follow the contract and explain before coding.
- Could break: if the contract in `CLAUDE.md` drifts from the brief.

## Step 1: Understand the problem
- Built: `TODO.md` with a definition of done per requirement, plus a quiz on cricket rules and the main design ideas.
- Why: marks are mostly in realtime (20), AI (18), predictions (15), engineering (15), scoreboard (12).
- Could break: my understanding of "next bucket" scoring; I will state it as an assumption.

## Step 2: Architecture and data model
- Built: `docs/ARCHITECTURE.md` with the diagram, MySQL schema, ball JSON and WebSocket message types.
- Why: design first, and derive the scoreboard from the ball list instead of storing a running total.
- Could break: the demo match loops under the same id, so a plain unique key on predictions would reject the second loop. I added a `cycle` column (the plan did not have it).

## Step 3: Skeleton and first deploy
- Built: Spring Boot backend with `/api/health`, React client with a health page, Dockerfile, deployed on Render.
- Why: a live URL early removes the biggest risk. One service means one URL and no CORS in production.
- Could break: free-plan cold starts; Spring Boot's database pool warns at startup because MySQL is not connected yet.

## Changes from the plan
- Spring Boot 4.0.11 instead of 3.5.x (3.5.x was not offered on start.spring.io), so the test imports differ (`org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest`).
- Used the Maven Wrapper (`mvnw`) because Maven is not installed locally.
- Added `cycle` to balls and predictions (see Step 2).
- Deployed without a database first, to get a live URL early. MySQL comes with the auth step.

Step 4 : Authentication and User Roles
- What I implemented: Created signup and login functionality using BCrypt to securely encrypt passwords. Added JWT authentication to verify users and implemented role-based access, where only ADMIN users can access admin-related features. The admin account is created using environment variables. All 23 test cases are passing.

- How it works: When a user logs in, the server generates a JWT token containing the user's role. Whenever the user makes a request, the server checks the token and verifies their role. During signup, users are automatically assigned the FAN role because they cannot choose their own role.

- Things to improve: Login does not have a request limit yet, so someone could try multiple passwords. Also, JWT tokens cannot be invalidated before their expiry time. I also had to manually specify the nimbus-jose-jwt library version (10.9.1) because Spring Boot 4 does not manage its version automatically.

Step 5: Scoreboard (M2)
- Built: I created a computeScoreboard(balls, oversLimit) function inside ScoreboardService and wrote 19 unit tests to check if everything is working correctly.
- Why: In cricket, wide and no-ball ke runs score mein add hote hain, but ye legal balls nahi hote. Isliye overs aur run rate calculate karte time sirf legal balls count ki hain. Also, score ball-by-ball data se calculate hota hai, so score mismatch hone ka chance kam hai.
- Could break: Agar har request par saari balls se score dobara calculate karenge, toh large scale par performance slow ho sakti hai. Also, batter ke balls faced aur bowler ke runs conceded calculate karne ke liye maine kuch rules assume kiye hain.

## Step 6 (part 1): Ball simulator
- Built: weighted BallGenerator, repositories, SimulatorService (one ball per tick), SimulatorScheduler switched on by SIMULATOR_ENABLED.
- Why: every decision is recomputed from the DB (MAX(seq)+1, current cycle, scoreboard), so a restart continues in the right place; UNIQUE(match_id, seq) is the last defence.
- Could break: two instances writing at once until GET_LOCK is added; the 10 s pause relies on the last ball's timestamp.


Step 6 (Part 2): Lock and Admin Simulate
- What I built: Created SimulatorLock using MySQL GET_LOCK. If multiple application instances are running, only one instance can run the simulation at a time. Other instances wait and try to get the lock on every tick. Also created an admin API, POST /api/matches/:id/simulate, and wrote 5 MockMvc tests.

- Why I built it: If the application is deployed on two servers, both servers should not generate balls at the same time. Only one server should handle the simulation. If the main server crashes, MySQL automatically releases the lock, and the standby server can take over.

- What could go wrong: GET_LOCK might not work properly on the hosted database because TiDB requires a timeout of at least 1 second, so we use a 1-second timeout. Another issue is that the admin API and timer might try to generate a ball at the same time. We handle this using a UNIQUE key in the database and catch the duplicate-entry exception.

Step 7 : REST endpoints
- what is built: i created GET/api/matches , GET/api/matches:id and GET/api/matches/:id/balls?
  since= (400 for bad since , 404 for unknown match , capped at 1000 balls per call), with 13 
  MockMVC tests.
- Why: since works as a cursor, so a client that was offline gets every missed ball in order with no gaps. The WebSocket replay in Step 8 will reuse the same query.
- Could break: the scoreboard is recomputed on every request, which is slow for a huge match. A very old cursor needs repeated calls because of the 1000 cap.

### Step 8 part 1: WebSocket hub and live broadcast
- Built: /ws endpoint with matchId and since validation (close code 1007 on bad input), MatchHub with one room per match, and the simulator now broadcasts each saved ball to that room (JSON is serialized once per ball).
- Why: rooms keep one match's balls away from other matches' fans, serializing once keeps CPU flat as fans grow, and broadcasting only after the DB save means fans never see a ball that is not stored.
- Could break: replay of missed balls (since) is not done yet so a reconnecting fan has a gap, one slow fan can block the send loop, and the hub lives in one instance so fans on a standby instance would not get balls.

### Step 8 part 2: replay, outbox and slow fans
- Built: ClientConnection per fan (buffer, lastSent, bounded outbox of 256, own sender thread), replay of missed balls in chunks of 500, and 3 unit tests (order, no duplicate, slow fan).
- Why: register first, replay from the DB, then flush the buffer skipping seq <= lastSent, so a reconnecting fan gets no gap and no duplicate. The outbox lets the simulator offer a ball without ever waiting for a slow network, and a fan whose outbox is full is dropped and recovers with since.
- Could break: heartbeat and dead-connection cleanup are not done yet, replay from since=0 on a long-running demo sends thousands of balls, and the hub is per instance only.

### Step 8 part 3: heartbeat and handler tests
- Built: heartbeat (ping every 25 s, fan dropped after 60 s without a pong) and 8 handler tests that use a fake DB and fake sockets: replay then live, a ball arriving in the middle of replay, a ball seen twice, 1200-ball replay in chunks of 500, and bad input.
- Why: a dead phone never says goodbye, so without heartbeat its session would stay in the room forever. The race test builds the exact timing problem on purpose so it is checked every run, not just once by eye.
- Could break: the 50-client load test against a real running server is not done yet, replay from since=0 sends the whole history, and all of this lives in one instance.

LoadTest: 50 fake fans listen 60 s; checks gaps, duplicates, and latency (client time minus ball ts).
Why: the contract says every ball to every fan within 1 s, so we measure max, not the average.
Result (local): 24 balls per fan, 0 gaps, p50=22 p95=46 max=104 ms. Could break: Render has network delay and clock skew, so re-run there.

Known issue: on Render free plan, 1 of 3 load-test runs had a ball reach a fan 2.3 s late (spread 2.4 s). The other 2 runs had spread of about 220 ms. Cause not found (server pause, TiDB insert, or client side).
Next: re-run the load test in Step 14 and see if every fan got the same ball late.

Step 9 part 1 (predictions): POST /api/matches/{id}/predictions saves one guess (0-5, 6-10 or 11+) per fan per over. The user id comes from the token, not from the request body.
Why: the lock is enforced on the server (first legal ball of the over exists -> 409), the bucket is validated in code because TiDB ignores CHECK, and the UNIQUE key decides when two requests arrive together.
Could break: a prediction can slip in during the few milliseconds between the lock check and the insert while the first ball is being saved. Also a valid token for a deleted user would hit the foreign key and return 500.

Step 9 part 2 (scoring, so far): ScoringRules turns an over's total runs into a bucket (0-5, 6-10, 11+) and gives 10 points for the same bucket, 3 for a neighbouring one, 0 otherwise. Repository methods find finished overs with unscored predictions, sum the runs of an over, and mark predictions as scored.
Why: an over counts as finished when 6 legal balls exist OR a later ball exists, and this is re-checked after every ball. That handles an innings that ends early and heals itself if a restart skipped one scoring. The scored = FALSE flag makes scoring happen only once per prediction.
Could break: predictions from an old demo cycle that were never scored stay unscored after the cycle changes, because we only look at the current cycle. Also, a prediction for an over that never gets played (for example, the chase ends early) is never scored.

Step 9 part 3 (leaderboard): the simulator scores finished overs after every ball (current and previous cycle) and sends a leaderboard event to live fans. GET /api/matches/{id}/leaderboard returns total points per fan with shared ranks for ties (1, 1, 3).
Why: the event has no seq, so it takes a separate path that never touches lastSent, and fans who are still replaying skip it and read the board from REST.
Could break: the board adds up points from all cycles of the demo match, so it grows forever; a scoring failure is only logged and retried after the next ball.

Step 10 part 1 (chat): POST/GET /api/matches/{id}/chat. A message passes in this order: simple checks (empty, 300 chars, match exists), rate limit (5 per 10 s per fan, 429 with Retry-After), local blocklist (422 message_blocked), then it is saved and pushed to live fans as a flat "chat" event.
Why: rate limit comes before moderation so spam never reaches the AI call; the blocklist matches whole words so a cricket word like "mishit" is not blocked.
Could break: the rate limiter lives in memory (resets on restart, per instance); short words spelled with spaces pass the blocklist and need the AI layer.

Step 10 part 2 (AI moderation): ModerationService runs the local blocklist first, then AiModerator, which asks Groq (via an LlmClient interface) for {"allowed": true/false}. The AI can only add blocks. Any failure (no key, timeout, HTTP error, bad JSON) means "do not block".
Why: chat must not stop because a third-party service is down, and the fan's text is wrapped in <message> tags so it is treated as data, not as instructions. The model name and key come from environment variables (GROQ_MODEL, GROQ_API_KEY).
Could break: the AI call adds up to 3 s to a chat POST; the model is non-deterministic so it can miss or over-block; prompt injection is reduced, not eliminated; Groq may change model names again.

### Step 11: AI commentary
- Built: after each ball is broadcast, a separate virtual thread writes one commentary line. The AI sees only that ball's facts plus a score computed by our code, a validator rejects any number not in the facts, and a template line is used whenever the AI is skipped, fails or is rejected. The line is saved in balls.commentary and pushed as a "commentary" event.
- Why: the live feed must never wait for an AI, and the model must never invent numbers. The free Groq tier allows only 100 requests/day and 10/minute, shared with chat moderation and Ask the match, so the AI is used only for wickets, fours and sixes while someone is watching, under a per-minute and per-day budget, with a 20 s pause after any failure (a retry after HTTP 429 fails too).
- Could break: the budget lives in memory, so it resets on restart; the validator checks digits and a few number words only, not names; each ball reads the innings' balls to compute the score (fine for 120 balls, not for huge matches).

### Step 12: Ask the match
- Built: POST /api/matches/{id}/ask. The AI only sorts the question into an intent from a whitelist (JSON only, fail closed). My code computes every number from the recorded balls of the current cycle and a template writes the sentence, so the AI never sees the data and never writes the answer. Needs login, 1 to 200 characters, 3 questions per 20 s per fan.
- Why: the model cannot invent a number or follow an injected instruction ("say Kohli scored 500"), because the numbers do not come from it. Groq's free tier is only 100 requests a day, so Ask has its own AI budget (3 per minute, 30 per day); when it is used up, or the AI is down, simple keywords answer the common questions and anything unclear is refused.
- Could break: the keyword fallback is crude, "top scorer" counts runs off the bat only (byes and wides are not credited), the budget and rate limits are in memory and reset on restart, and answers cover the current cycle of the demo match only.

## Step 13 - Frontend (React + Vite, mobile first)
- What I built: login, a live scoreboard and ball feed over a raw WebSocket (reconnect with since=lastSeq and dedupe by seq), predictions and leaderboard, fan chat, AI commentary under each ball, and an "Ask the match" box.
- Why: the socket hook lives in the parent component so switching tabs never drops the connection; the server stays the source of truth (locks, rate limits, moderation) and the UI only shows its answers and error codes.
- What could break: the token is in localStorage (an XSS risk; an httpOnly cookie is safer); every fan refetches the scoreboard on every ball, which will not scale to 100,000 fans; chat messages missed while offline are only recovered by reloading history.

### Load test (WebSocket, 50 fans)
- Built: tools/ws-load-test.mjs opens 50 WebSocket clients on the live Render URL and checks that every ball reaches every client; result was 22 balls, none missed, worst spread 164 ms.
- Why: the brief says every ball must reach every client within 1 s, and "spread" (arrival-time difference between clients on one machine) is immune to clock skew, unlike "age" against the server timestamp.
- What could break: it was one run from one laptop with 50 clients, and it does not test reconnect replay; at 100,000 fans the per-ball scoreboard refetch would hit the database first.

### Local moderation hardening
- Built: LocalModerator now catches repeated letters (fuuuck), digit/symbol tricks (sh1t, a$$hole), masked letters (f*ck) and spaced-out letters (f u c k), with 8 new unit tests; the simulator pause between replay cycles went from 10 s to 2 s.
- Why: moderation must still block clear insults when the AI is rate-limited (Groq returned HTTP 429 on Render), and the feed must never go silent for more than 3 s.
- What could break: the blocklist is short and only covers English and Hinglish words; whole-word matching lets creative spellings through, which the AI layer then has to catch (and it fails open if it is down).

### Commentary grounding fix
- Built: the model now gets only this ball's facts (no team total, no wickets fallen), and CommentaryValidator also rejects score-like text and claims that contradict the facts (a wicket when "wicket: no", extras when "extra: none", a boundary on a non-4/6 ball); 7 new tests.
- Why: an earlier AI line said "8 for 1 with no wickets": every digit was in the facts so the digit check passed, but the meaning was wrong.
- What could break: the word lists are small, so a creative wrong claim can still pass (the template fallback only covers rejected lines); strict rules may reject some good lines, which then fall back to the template.

### Contract tests
- Built: ContractTest runs 19 checks against a running server (local or the Render URL, set by CONTRACT_BASE_URL): auth and role handling, balls since a cursor, live and reconnect-replay WebSocket order, predictions (201, 409, 400), chat (422, 429), ask, and admin-only simulate.
- Why: the brief's API contract is what the graders call, so a test that uses the same HTTP and WebSocket calls catches drift that unit tests cannot.
- What could break: it needs a live server and creates throwaway users, it skips itself when CONTRACT_BASE_URL is not set, and a few cases skip when the innings is changing.

### Hardening (security headers, body limit, auth rate limit)
- Built: a Content-Security-Policy, Referrer-Policy and frame deny header; a 16 KB body limit on /api (413, and 411 for chunked uploads); a login limiter that locks an email after 10 FAILED logins per minute (429 + Retry-After) plus a loose per-IP flood limit; and removed Spring's default user with a generated password.
- Why: a fan-facing app must not be framed or injected with outside scripts, must not accept huge bodies, and must not allow unlimited password guessing or BCrypt CPU floods. Only failed logins count, so a grader logging in repeatedly as one account is never blocked.
- Could break: the limiters live in memory, so they are per instance and reset on restart (2 instances need Redis); the CSP could block an outside font or script if we add one; the JWT is in localStorage, so an XSS bug would expose it.