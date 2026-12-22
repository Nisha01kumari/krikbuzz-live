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
