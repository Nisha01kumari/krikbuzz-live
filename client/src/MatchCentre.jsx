import { useCallback, useState } from "react";
import { useMatchSocket } from "./hooks/useMatchSocket.js";
import { useScoreboard } from "./hooks/useScoreboard.js";
import Scoreboard from "./Scoreboard.jsx";
import BallFeed from "./BallFeed.jsx";
import PredictPanel from "./PredictPanel.jsx";
import Leaderboard from "./Leaderboard.jsx";

const STATUS_LABEL = { connecting: "Connecting", live: "Live", reconnecting: "Reconnecting" };
const TABS = [
  { id: "live", label: "Live" },
  { id: "predict", label: "Predict" },
  { id: "board", label: "Board" },
];
const MATCH_ID = "demo";

export default function MatchCentre({ auth }) {
  const [tab, setTab] = useState("live");
  const [boardTick, setBoardTick] = useState(0); // bumps when the server says "leaderboard changed"

  // Chat events come in a later step; for now only the leaderboard event matters.
  const onEvent = useCallback((msg) => {
    if (msg.type === "leaderboard") setBoardTick((t) => t + 1);
  }, []);

  // The socket lives here (the parent), so switching tabs never disconnects it.
  const { status, balls, commentary } = useMatchSocket(MATCH_ID, onEvent);
  const latestSeq = balls[0]?.seq ?? null; // newest ball first
  const { match, error } = useScoreboard(auth.call, MATCH_ID, latestSeq);

  return (
    <div className="app">
      <header className="topbar">
        <span className="brand">
          Krikbuzz <span className="accent">Live</span>
        </span>
        <span className="pill">
          <span className={`dot ${status}`} />
          {STATUS_LABEL[status]}
        </span>
      </header>

      <main className="screen">
        <p className="muted">
          Hi {auth.user?.name}.{" "}
          <button type="button" className="btn-link" onClick={auth.logout}>
            Log out
          </button>
        </p>

        {tab === "live" && (
          <>
            <Scoreboard match={match} error={error} />
            <section className="card">
              <BallFeed balls={balls.slice(0, 30)} commentary={commentary} />
            </section>
          </>
        )}
        {tab === "predict" && <PredictPanel match={match} call={auth.call} />}
        {tab === "board" && (
          <Leaderboard
            call={auth.call}
            matchId={MATCH_ID}
            userId={auth.user?.id}
            refreshKey={boardTick}
          />
        )}
      </main>

      <nav className="tabs" aria-label="Sections">
        {TABS.map((t) => (
          <button
            key={t.id}
            type="button"
            className={`tab ${tab === t.id ? "active" : ""}`}
            aria-current={tab === t.id ? "page" : undefined}
            onClick={() => setTab(t.id)}
          >
            {t.label}
          </button>
        ))}
      </nav>
    </div>
  );
}