import { useMatchSocket } from "./hooks/useMatchSocket";

const STATUS_LABEL = { connecting: "Connecting", live: "Live", reconnecting: "Reconnecting" };

export default function MatchCentre({ auth }) {
  const { status, balls, commentary } = useMatchSocket("demo");

  return (
    <div className="app">
      <header className="topbar">
        <h1 className="brand">
          Krikbuzz <span className="accent">Live</span>
        </h1>
        <div className="pill" role="status">
          <span className={`dot ${status}`} />
          {STATUS_LABEL[status]}
        </div>
      </header>
      <main className="screen">
        <p className="muted">
          Hi {auth.user?.name}.{" "}
          <button className="btn-link" onClick={auth.logout}>
            Log out
          </button>
        </p>
        <section className="card" aria-live="polite">
          {balls.slice(0, 12).map((b) => (
            <div key={b.seq} style={{ padding: "8px 0", borderBottom: "1px solid var(--border)" }}>
              <strong>
                {b.over + 1}.{b.ballInOver + 1}
              </strong>{" "}
              runs {b.runs}
              {b.extraType !== "none" ? ` + ${b.extraType} ${b.extras}` : ""}
              {b.wicket ? " | WICKET" : ""}
              <div className="muted">{commentary[b.seq] ?? "..."}</div>
            </div>
          ))}
        </section>
      </main>
    </div>
  );
}