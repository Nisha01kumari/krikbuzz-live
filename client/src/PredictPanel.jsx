import { useState } from "react";

const BUCKETS = ["0-5", "6-10", "11+"];

// Turn what the server said into a sentence a fan understands.
// Turn what the server said into a sentence a fan understands.
// 409 means two different things, so we go by the error code, not the status.
function errorText(err) {
  if (err.code === "already_predicted") {
    return "You have already predicted this over.";
  }
  if (err.code === "prediction_locked") {
    return "Predictions for this over are closed. Try the next over.";
  }
  if (err.code === "invalid_over") {
    return "There are no more overs to predict in this innings.";
  }
  return "Could not save your prediction. Please try again.";
}

export default function PredictPanel({ match, call }) {
  // Hooks first, before any early return (rules of hooks).
  const [bucket, setBucket] = useState(null);
  const [saved, setSaved] = useState(null); // { key, bucket } of our last saved pick
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);

  const s = match?.scoreboard;
  if (!s) {
    return (
      <section className="card" aria-busy="true">
        <p className="muted">Loading…</p>
      </section>
    );
  }

  // over is 0-based. The next over is the one after the newest ball we know of.
  const last = s.currentOver[s.currentOver.length - 1];
  const nextOver = last ? last.over + 1 : 0;
  const key = `${s.innings}-${nextOver}`;
  const closed = s.isInningsOver || nextOver >= match.oversLimit;
  const alreadySaved = saved && saved.key === key;

  async function submit(e) {
    e.preventDefault();
    if (!bucket || busy) return;
    setBusy(true);
    setError(null);
    try {
      await call(`/api/matches/${match.id}/predictions`, {
        method: "POST",
        body: { innings: s.innings, over: nextOver, bucket },
      });
      setSaved({ key, bucket });
    } catch (err) {
      setError(errorText(err));
    } finally {
      setBusy(false);
    }
  }

  if (closed) {
    return (
      <section className="card">
        <h2>Predict</h2>
        <p className="muted">There are no more overs to predict in this innings.</p>
      </section>
    );
  }

  return (
    <section className="card">
      <h2>Predict over {nextOver + 1}</h2>
      <p className="muted">
        How many runs will be scored? Right bucket: 10 points. Next bucket: 3 points.
      </p>

      {alreadySaved ? (
        <p className="accent" role="status">
          Saved: over {nextOver + 1} → {saved.bucket} runs. Good luck!
        </p>
      ) : (
        <form onSubmit={submit}>
          <fieldset className="bucket-row">
            <legend className="muted">Runs in this over</legend>
            {BUCKETS.map((b) => (
              <label key={b} className="bucket">
                <input
                  type="radio"
                  name="bucket"
                  value={b}
                  checked={bucket === b}
                  onChange={() => setBucket(b)}
                />
                <span>{b}</span>
              </label>
            ))}
          </fieldset>
          {error && (
            <p className="error" role="alert">
              {error}
            </p>
          )}
          <button type="submit" className="btn btn-primary" disabled={!bucket || busy}>
            {busy ? "Saving…" : "Lock in my prediction"}
          </button>
        </form>
      )}
    </section>
  );
}