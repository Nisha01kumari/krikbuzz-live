import { ballChip } from "./ballChip.js";

export default function Scoreboard({ match, error }) {
  if (error && !match) {
    return (
      <section className="card">
        <p className="error" role="alert">{error}</p>
      </section>
    );
  }
  if (!match || !match.scoreboard) {
    return (
      <section className="card" aria-busy="true">
        <p className="muted">Loading scoreboard…</p>
      </section>
    );
  }

  const s = match.scoreboard;
  return (
    <section className="card scoreboard" aria-label="Scoreboard">
      <p className="muted">
        {match.teamA} vs {match.teamB} · Innings {s.innings}
      </p>
      <p className="score" aria-label={`${s.runs} runs for ${s.wickets} wickets`}>
        {s.runs}/{s.wickets}
      </p>
      <p className="muted">
        {s.overs} overs · RR {Number(s.runRate).toFixed(2)} · Extras {s.extras}
      </p>
      {s.isInningsOver && <p className="accent">Innings over</p>}
      <ul className="this-over" aria-label="This over">
        {s.currentOver.map((b) => {
          const chip = ballChip(b);
          return (
            <li key={b.seq} className={`chip chip-${chip.kind}`} aria-label={chip.words}>
              {chip.label}
            </li>
          );
        })}
      </ul>
    </section>
  );
}