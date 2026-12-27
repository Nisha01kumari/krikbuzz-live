# PROMPTS

The prompts that worked best, in the order I used them. Wording is shortened from my real chats. I add to this file after every step.

## How I worked with the AI
For every step I used the same loop: **learn** (short explanation with an analogy), **quiz** (I answer in my own words and get graded), **build** (small pieces), **test** (real output), **commit**, then three lines in NOTES.md ("what I built, why, what could break"). I never merged code I could not explain.

## Step 0: set up the workspace
```text
Create a CLAUDE.md for my project "Krikbuzz Live". Include: project summary, rules for you
(explain before coding, write small pieces, comment tricky logic, always write a test for
business logic, never invent features outside the brief, tell me what could break), rules for me
(I am a fresher, explain simply and quiz me), and the exact API contract so you never deviate.
```

## Step 1: understand before coding
```text
Act as a senior engineer mentoring a fresher. Re-explain the product in 5 simple sentences,
list every requirement as a checklist with points, tell me the hard part of each one, tell me
what a good answer to each walkthrough question sounds like, and which requirements give the
most marks. Don't write code yet.
```

## Step 2: design, not just accept
```text
Give me 2 options for each design decision (seq storage, replay without duplicates, stored vs
derived scoreboard, AI commentary as separate message, one service vs two), with pros and cons,
then recommend one for a solo fresher with 6 days.
```

## Step 3: learn, then build, then debug
```text
Explain for a fresher: what is Spring Boot, what is a filter, what is an environment variable,
why must secrets never be committed to GitHub, and what is .env vs .env.example?
```
```text
Teach me React and Vite for a fresher: components, state, useEffect, dev server vs production
build, and why Spring Boot can serve the built files (one service, no CORS).
```
```text
My deploy failed with this error: <paste logs>. Don't just fix it; explain what the error
means, why it happened, and how I can find this kind of problem myself next time.
```

## Realtime: reconnect without gaps or duplicates
```text
A fan reconnects with since=N. Teach me the algorithm so there is no gap and no duplicate even
if a ball is broadcast while I am replaying. Use an analogy, then ask me one question.
```
```text
Review my WebSocket hub for what happens when one fan has a slow connection. Show me how a
single stuck send could block everyone, and what a bounded per-fan queue changes.
```

## Making the AI safe
```text
My AI commentary once said "8 for 1 with no wickets". Why can a digit check alone not catch
this? Propose a fix that gives the model only the facts of one ball and a validator that checks
the claims against those facts.
```
```text
For "Ask the match", the model must never invent numbers. Design it so the AI only picks an
intent from a fixed list and the answer is built from parameterised SQL on the stored balls.
```
```text
Explain two-layer chat moderation (local filter first, AI second). What should happen when the
AI is down, and why must matching be whole-word so "mishit" is not blocked?
```

## Tests and proof
```text
Write contract tests that call my RUNNING server like a client would (signup and login, roles,
since replay in order, predictions, chat limits). They must be skipped unless
CONTRACT_BASE_URL is set.
```
```text
Write a Node WebSocket load test with 50 clients on the live URL. Judge every ball: did every
client get it, and how far apart did they receive it? Explain why spread is safe against my
laptop's clock being off but age is not.
```

## Security hardening
```text
What does "hardening" mean? Then review my SecurityConfig and AuthController and add: security
headers with a Content-Security-Policy, a request body size limit, a login rate limit that
only counts FAILED logins, and remove Spring's default generated-password user. Add tests.
```

## Debugging with evidence
```text
Here is the full test output <paste>. What is the real cause? Explain it for a fresher before
you change anything.
```
```text
There is a 10 second gap between two balls in the Render logs when the match restarts. Find
the cause in the code, don't guess.
```

## Keeping context across chats
```text
Write a handoff note with: who I am and how to work with me, security rules, deadline, what is
done and pending, exact commands to start my local setup, and the quiz answers I still owe.
No secrets in it.
```

## Prompt patterns I rely on
```text
Before writing code, list the steps, edge cases and what could go wrong. Wait for my OK.
```
```text
Explain this code line by line like I'm a fresher, then ask me 3 questions to check I understood.
```
```text
Interview me about this code, one question at a time, and grade my answers.
```

## Things I changed or rejected from AI suggestions
- Spring Boot 3.5.x was suggested, but start.spring.io only offered 4.x, so I used 4.0.11 and adapted the test imports.
- The plan's prediction unique key had no `cycle`, which breaks on the looping demo match. We added it.
- A Dockerfile saved as `dockerfile` (lowercase) would fail on Render's Linux build, so I renamed it to `Dockerfile` before committing.
- A first design sent the ball as a nested message; I changed it to one flat message that is the same for replay and live.
- A first version relied on the WebSocket session wrapper alone to drop slow fans. That is wrong for one broadcaster thread, so each fan got its own bounded outbox and sender thread.
- The hosted database (TiDB) ignores CHECK constraints, so roles and buckets are also validated in code and tested.
- The models first planned for Groq were shut down, so I switched to `openai/gpt-oss-20b`.
- A guess that the 10 second gap between matches came from a slow database was wrong. The real cause was a pause constant (10 s), which I lowered to 2 s. Changing it broke one test that had a hard-coded time, so that test now uses the constant.
- A digit check alone could not stop wrong wording like "8 for 1 with no wickets", so commentary now sees only one ball's facts and a validator checks claims against them.
- Counting every login for the rate limit would block a grader who logs in repeatedly as one account, so only failed logins count.