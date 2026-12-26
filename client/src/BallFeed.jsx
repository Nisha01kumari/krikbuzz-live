import { ballChip } from "./ballChip.js";

// "balls" is newest first. "commentary" maps seq -> text (it can arrive after the ball).
export default function BallFeed({ balls, commentary }) {
  if (balls.length === 0) {
    return <p className="muted">Waiting for the first ball…</p>;
  }

  return (
    <ol className="feed" role="log" aria-live="polite" aria-label="Ball by ball">
      {balls.map((b) => {
        const chip = ballChip(b);
        const text = commentary[b.seq];
        return (
          <li key={b.seq} className="feed-item">
            <span className="feed-over">
              {b.over + 1}.{b.ballInOver + 1}
            </span>
            <span className={`chip chip-${chip.kind}`} aria-label={chip.words}>
              {chip.label}
            </span>
            <span className="feed-text">
              <span className="feed-who">
                {b.bowler} to {b.batter}
              </span>
              <span className="feed-line">{text ?? "…"}</span>
            </span>
          </li>
        );
      })}
    </ol>
  );
}