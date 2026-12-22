# Krikbuzz Live: Architecture

## Decisions (and why)
| # | Decision | Why |
|---|---|---|
| a | `seq` = `MAX(seq)+1` per match, read inside a transaction. `UNIQUE(match_id, seq)` is the last line of defence | One simulator at a time (MySQL named lock), so clashes are rare, and the constraint catches the rest |
| b | Reconnect: buffer live balls, replay `seq > since` from DB, flush buffer skipping `seq <= lastSent`, then go live | No gaps, no duplicates, strictly increasing |
| c | Scoreboard is derived from the ball list (`computeScoreboard`), never stored as a running total | Single source of truth, easy to test, cannot drift |
| d | AI commentary is a separate `commentary` message sent after the ball | A slow LLM can never delay the ball |
| e | One service: Spring Boot serves API, WebSocket and the built React app | One URL, no CORS, one deploy |
| f | Balls and predictions carry a `cycle` number | The demo match loops under id `demo`; without `cycle` a fan's prediction for "innings 1, over 3" would clash with the next loop |

## Diagram
```mermaid
flowchart LR
  C[React client<br/>mobile-first] -- REST --> API[Spring Boot API<br/>auth, matches, predictions, chat, ask]
  C <-- WebSocket /ws --> HUB[WS hub<br/>rooms per match]
  SIM[Ball simulator<br/>1 ball / 3s] -- save ball --> DB[(MySQL)]
  SIM -- publish ball --> HUB
  API <--> DB
  HUB -- replay since seq --> DB
  SIM -. async after broadcast .-> AI[Commentator]
  API -- moderation, ask --> LLM[LLM Groq / Gemini]
  AI --> LLM
  AI -- commentary --> HUB
```

## MySQL schema
```sql
CREATE TABLE users (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY,
  email         VARCHAR(255) NOT NULL UNIQUE,
  password_hash VARCHAR(100) NOT NULL,
  name          VARCHAR(100) NOT NULL,
  role          VARCHAR(10)  NOT NULL DEFAULT 'fan',
  created_at    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT chk_users_role CHECK (role IN ('fan','admin'))
);

CREATE TABLE matches (
  id            VARCHAR(32) PRIMARY KEY,           -- e.g. 'demo'
  team_a        VARCHAR(60) NOT NULL,
  team_b        VARCHAR(60) NOT NULL,
  status        VARCHAR(20) NOT NULL DEFAULT 'live', -- live | break | finished
  current_cycle INT         NOT NULL DEFAULT 1,
  overs_limit   INT         NOT NULL DEFAULT 20,
  created_at    TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE balls (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY,
  match_id      VARCHAR(32) NOT NULL,
  seq           BIGINT      NOT NULL,              -- never resets, even across cycles
  cycle         INT         NOT NULL,
  innings       INT         NOT NULL,              -- 1 or 2
  over_no       INT         NOT NULL,              -- 0-based (0 = first over)
  ball_in_over  INT         NOT NULL,              -- legal balls bowled in this over after this delivery (0..6)
  batter        VARCHAR(60) NOT NULL,
  bowler        VARCHAR(60) NOT NULL,
  runs          INT         NOT NULL DEFAULT 0,    -- runs off the bat
  extra_type    VARCHAR(10) NOT NULL DEFAULT 'none', -- none | wide | noball | bye | legbye
  extras        INT         NOT NULL DEFAULT 0,    -- extra runs; ball total = runs + extras
  is_legal      BOOLEAN     NOT NULL,
  wicket        BOOLEAN     NOT NULL DEFAULT FALSE,
  wicket_type   VARCHAR(20) NULL,
  commentary    VARCHAR(300) NULL,                 -- filled later by the AI (or fallback)
  ts            BIGINT      NOT NULL,              -- epoch millis when saved
  CONSTRAINT fk_balls_match FOREIGN KEY (match_id) REFERENCES matches(id),
  CONSTRAINT uq_balls_match_seq UNIQUE (match_id, seq)   -- also the replay index
);
CREATE INDEX idx_balls_over ON balls (match_id, cycle, innings, over_no);

CREATE TABLE predictions (
  id         BIGINT AUTO_INCREMENT PRIMARY KEY,
  match_id   VARCHAR(32) NOT NULL,
  cycle      INT         NOT NULL,
  user_id    BIGINT      NOT NULL,
  innings    INT         NOT NULL,
  over_no    INT         NOT NULL,
  bucket     VARCHAR(5)  NOT NULL,                 -- '0-5' | '6-10' | '11+'
  scored     BOOLEAN     NOT NULL DEFAULT FALSE,   -- flips once, inside a transaction
  points     INT         NOT NULL DEFAULT 0,
  created_at TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_pred_match FOREIGN KEY (match_id) REFERENCES matches(id),
  CONSTRAINT fk_pred_user  FOREIGN KEY (user_id)  REFERENCES users(id),
  CONSTRAINT chk_pred_bucket CHECK (bucket IN ('0-5','6-10','11+')),
  CONSTRAINT uq_pred_one_per_over UNIQUE (match_id, cycle, user_id, innings, over_no)
);

CREATE TABLE chat_messages (
  id         BIGINT AUTO_INCREMENT PRIMARY KEY,
  match_id   VARCHAR(32) NOT NULL,
  user_id    BIGINT      NOT NULL,
  text       VARCHAR(300) NOT NULL,
  created_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  CONSTRAINT fk_chat_match FOREIGN KEY (match_id) REFERENCES matches(id),
  CONSTRAINT fk_chat_user  FOREIGN KEY (user_id)  REFERENCES users(id)
);
CREATE INDEX idx_chat_match ON chat_messages (match_id, id);
```

## Tables in 2 lines (say this in the interview)
- **users**: one row per fan or admin. Password is stored only as a BCrypt hash, and `role` is set by the server (signup always gives `fan`).
- **matches**: one row per match (`demo` is always there). `current_cycle` tells which loop of the demo match is running.
- **balls**: the event log and single source of truth; every delivery has a unique, increasing `seq`. The scoreboard and replay are both built from this table.
- **predictions**: one row per fan per over. The unique key stops double predictions, and `scored` makes sure points are given exactly once.
- **chat_messages**: only moderated, allowed messages are stored. Blocked ones are never saved or broadcast.

## Ball JSON (WebSocket and REST)
```json
{
  "type": "ball", "matchId": "demo", "seq": 128, "cycle": 1, "innings": 1,
  "over": 4, "ballInOver": 3, "batter": "Rohit", "bowler": "Bumrah",
  "runs": 4, "extraType": "none", "extras": 0, "isLegal": true,
  "wicket": false, "wicketType": null, "commentary": null, "ts": 1766400000000
}
```
`commentary` is null at first; it arrives later as a separate message and is included in `GET /balls` for replay.

## WebSocket message types
| type | Payload | When |
|---|---|---|
| `ball` | ball JSON above | right after the ball is saved |
| `commentary` | `{seq, text}` | after the AI (or fallback) line is ready |
| `over_end` | `{innings, over, runs, bucket}` | when the 6th legal ball is saved |
| `leaderboard` | `{top: [{rank, name, points}]}` | after an over is scored |
| `chat` | `{id, user, text, ts}` | after moderation allows a message |
| `summary` (G2) | `{innings, bullets: [...]}` | when an innings ends |
