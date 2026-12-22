# TODO: Krikbuzz Live (deadline 27 Dec, submit by 6 PM)

Priority: MUST = mandatory, GOOD = good to have, BONUS = bonus.
Cut order if late: Bonus -> G1 -> G2 -> UI polish. Never cut M1-M6.

## 22 Dec (today): Steps 1-4
- [ ] Step 1-2: understand problem, ARCHITECTURE.md with schema (include `cycle`)
- [ ] Step 3: skeleton + /api/health deployed. DONE WHEN: https://<app>/api/health returns {"status":"ok"}
- [ ] MUST M1 Auth + roles (10). DONE WHEN: signup ok, duplicate email 409, wrong login 401, no token 401, fan on admin route 403, signup ignores "role"

## 23 Dec: Steps 5-7
- [ ] MUST M2 computeScoreboard (12). DONE WHEN: 15+ unit tests pass (wide, no-ball, wicket, 7-delivery over, first ball, innings end)
- [ ] MUST Simulator for match "demo". DONE WHEN: 1 ball every 3s for 10 min, seq has no gaps or duplicates, loops forever
- [ ] MUST REST: /matches, /matches/:id, /balls?since. DONE WHEN: contract tests pass (400 bad since, 404 unknown match)

## 24 Dec: Steps 8-9 (most marks, take your time)
- [ ] MUST M3 WebSocket hub + reconnect replay (20). DONE WHEN: LoadTest with 50 clients, max latency < 1000ms, no gaps, no duplicates
- [ ] MUST M3 replay test. DONE WHEN: disconnect after 3 balls, reconnect with since=<last seq>, get exactly missed balls in order, then live
- [ ] MUST M4 predictions + leaderboard (15). DONE WHEN: duplicate 409, started over 409, bad bucket 400, scoring 10/3/0 correct, scored once

## 25 Dec: Steps 10-12
- [ ] MUST M5 chat (10). DONE WHEN: 6th message in 10s gives 429, abusive gives 422 and is not stored or broadcast
- [ ] MUST M6a AI commentary (part of 18). DONE WHEN: ball is broadcast even if LLM hangs; fallback line used on failure
- [ ] MUST M6b Ask the match. DONE WHEN: top scorer answered from DB, unsupported question refused, injection does not change numbers

## 26 Dec: Steps 13-14
- [ ] MUST M7 frontend, all screens. DONE WHEN: works at 360px, loading/empty/error states, reconnecting banner, keyboard + aria-live
- [ ] MUST ContractTest.java. DONE WHEN: passes against local and deployed URL
- [ ] GOOD G2 innings summary (cheap)
- [ ] BONUS voice Ask (cheapest, ~30 min)

## 27 Dec: Steps 16-18
- [ ] README, PROMPTS.md, NOTES.md. DONE WHEN: no secrets in git history
- [ ] Deploy hardening. DONE WHEN: wss:// works, balls keep coming 10+ min on live link
- [ ] Rehearse 20-min walkthrough 3 times
- [ ] SUBMIT BY 6 PM, screenshot confirmation
- [ ] GOOD G1 Redis 2 instances (only if everything else is solid)
