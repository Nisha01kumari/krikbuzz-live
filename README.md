# Krikbuzz Live

A real-time cricket match centre: live scoreboard, ball-by-ball feed, predictions, leaderboard, fan chat and "Ask the match". Built for a hiring challenge, with Claude as a pair programmer (see [PROMPTS.md](PROMPTS.md)).

**Live link:** https://krikbuzz-live-5i2r.onrender.com

> The app runs on Render's free plan. It sleeps after 15 minutes without traffic, and the first request after that can take about a minute. Open the link once to wake it up.

## Status (honest)

| Area | State |
|---|---|
| Spring Boot backend, `GET /api/health` | Done, deployed |
| React client (health page, dev proxy) | Done, deployed |
| One service: Spring Boot serves the built React app | Done, deployed |
| Docker multi-stage build, Render deploy | Done |
| MySQL schema (`schema.sql`) | Written, not connected yet |
| Auth and roles (M1) | Planned |
| Ball model and scoreboard (M2) | Planned |
| Simulator, WebSocket hub, reconnect replay (M3) | Planned |
| Predictions and leaderboard (M4) | Planned |
| Fan chat and AI moderation (M5) | Planned |
| AI commentary and "Ask the match" (M6) | Planned |

## Architecture

The full design is in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md). In short:

```mermaid
flowchart LR
  C[React client] -- REST --> API[Spring Boot API]
  C <-- WebSocket --> HUB[WS hub]
  SIM[Ball simulator] --> DB[(MySQL)]
  SIM --> HUB
  API <--> DB
  API --> LLM[LLM]
```

Only the client, the API (health endpoint) and static file serving exist today.

## Tech stack and why

| Part | Choice | Why |
|---|---|---|
| Backend | Spring Boot 4.0.11, Java 21, Maven | Mature, strong security and test support |
| Realtime | Spring WebSocket (raw handler) | Matches the `/ws?matchId=&since=` contract directly |
| Database | MySQL 8 | Relational data, unique constraints for `seq` and predictions |
| Frontend | React + Vite | Fast to build; Spring Boot serves the built files |
| Hosting | Docker on Render | One container, supports long-lived WebSockets |

One service serves the API, the WebSocket and the React app, so there is one URL and no CORS in production.

## Run locally

You need Java 21+, Node 20+ and (later) MySQL 8. No separate Maven install is needed; use the Maven Wrapper.

**Backend:**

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

**Tests:**

```bat
cd backend
mvnw.cmd test
```

## Environment variables

Copy `.env.example` to `.env` for your own reference. Spring Boot does not read `.env` by itself: set the variables in your shell or on the host (Render: Environment tab). Never commit `.env`.

| Variable | Used for | Default |
|---|---|---|
| `PORT` | HTTP port (Render sets it) | `8080` |
| `DB_URL` | JDBC URL of MySQL | `jdbc:mysql://localhost:3306/krikbuzz` |
| `DB_USER` | MySQL user | `root` |
| `DB_PASS` | MySQL password | empty |
| `JWT_SECRET`, `ADMIN_EMAIL`, `ADMIN_PASSWORD`, `LLM_API_KEY` | Planned (auth and AI steps) | none |

## API

| Method | Path | Auth | Status |
|---|---|---|---|
| GET | `/api/health` | none | Done, returns `{"status":"ok"}` |
| POST | `/api/auth/signup`, `/api/auth/login` | none | Planned |
| GET | `/api/matches`, `/api/matches/:id/balls?since=` | Bearer | Planned |
| WS | `/ws?matchId=&since=` | Bearer | Planned |
| POST | `/api/matches/:id/predictions`, `/chat`, `/ask`, `/simulate` | Bearer (simulate: admin) | Planned |

All `/api/**` routes except `/api/health` require a login. Everything else (the React files) is public.

## Deploy

The `Dockerfile` has three stages: build React with Node, build the Spring Boot jar with the React files inside it, and run the jar on a small Java runtime. Render builds this image from the `main` branch.

## Known limitations

- No database is connected yet, so the log shows a MySQL connection warning at startup. This is expected for now.
- Free-plan cold starts are slow (the container has 0.1 CPU).

## AI-assisted development

I used Claude as a pair programmer: learn prompts first, small build prompts, my own review, tests, and a log of the prompts in [PROMPTS.md](PROMPTS.md). Decisions I changed or rejected are listed in [NOTES.md](NOTES.md).
