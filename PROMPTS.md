# PROMPTS

The prompts that worked best, in the order I used them. I add to this file after every step.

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
