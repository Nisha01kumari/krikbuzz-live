import { useEffect, useRef, useState } from "react";

// refreshKey changes every time the server says "the leaderboard changed".
export default function Leaderboard({ call, matchId, userId, refreshKey }) {
  const [rows, setRows] = useState(null);
  const [error, setError] = useState(null);

  const callRef = useRef(call);
  useEffect(() => {
    callRef.current = call;
  }, [call]);

  useEffect(() => {
    let cancelled = false; // ignore stale answers
    callRef
      .current(`/api/matches/${matchId}/leaderboard`)
      .then((list) => {
        if (cancelled) return;
        setRows(list);
        setError(null);
      })
      .catch(() => {
        if (!cancelled) setError("Could not load the leaderboard.");
      });
    return () => {
      cancelled = true;
    };
  }, [matchId, refreshKey]);

  if (error && !rows) {
    return (
      <section className="card">
        <p className="error" role="alert">{error}</p>
      </section>
    );
  }
  if (!rows) {
    return (
      <section className="card" aria-busy="true">
        <p className="muted">Loading leaderboard…</p>
      </section>
    );
  }
  if (rows.length === 0) {
    return (
      <section className="card">
        <h2>Leaderboard</h2>
        <p className="muted">No points yet. Make a prediction and check back after the over.</p>
      </section>
    );
  }

  return (
    <section className="card">
      <h2>Leaderboard</h2>
      <ol className="board">
        {rows.map((r) => (
          <li key={r.userId} className={`board-row${r.userId === userId ? " me" : ""}`}>
            <span className="board-rank">{r.rank}</span>
            <span className="board-name">
              {r.name}
              {r.userId === userId && " (you)"}
            </span>
            <span className="board-points">{r.points} pts</span>
          </li>
        ))}
      </ol>
    </section>
  );
}