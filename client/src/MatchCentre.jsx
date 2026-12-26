import { useMatchSocket } from "./hooks/useMatchSocket.js";
import { useScoreboard } from "./hooks/useScoreboard.js";
import Scoreboard from "./Scoreboard.jsx";
import BallFeed from "./BallFeed.jsx";

const STATUS_LABEL = { connecting: "Connecting", live: "Live", reconnecting: "Reconnecting" };
const ignoreEvent = () => {}; // chat / leaderboard events come in later steps
const MATCH_ID = "demo";

export default function MatchCentre({ auth }) {
  const { status, balls, commentary } = useMatchSocket(MATCH_ID, ignoreEvent);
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
        <Scoreboard match={match} error={error} />
        <section className="card">
          <BallFeed balls={balls.slice(0, 30)} commentary={commentary} />
        </section>
      </main>
    </div>
  );
}