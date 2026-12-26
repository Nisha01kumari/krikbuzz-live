import { useState } from "react";

const MAX_LEN = 200;
const EXAMPLES = [
  "Who is the top scorer?",
  "What is the current score?",
  "What is the run rate?",
  "How many wickets have fallen?",
  "How many sixes?",
  "Show the last 6 balls",
];

function askErrorText(err) {
  if (err.status === 429) {
    return err.retryAfter
      ? `Too many questions. Try again in ${err.retryAfter} seconds.`
      : "Too many questions. Please wait a moment.";
  }
  if (err.status === 400) return "A question must be between 1 and 200 characters.";
  if (err.status === 404) return "This match could not be found.";
  return "Could not get an answer. Please try again.";
}

// "asks" (newest first) and "onAnswer" live in the parent, so answers survive tab switches.
export default function AskPanel({ call, matchId, asks, onAnswer }) {
  const [text, setText] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);

  async function submit(e) {
    e.preventDefault();
    const question = text.trim();
    if (!question || busy) return;
    setBusy(true);
    setError(null);
    try {
      const res = await call(`/api/matches/${matchId}/ask`, {
        method: "POST",
        body: { question },
      });
      onAnswer({ id: `${Date.now()}-${asks.length}`, question, answer: res.answer });
      setText("");
    } catch (err) {
      setError(askErrorText(err));
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="card">
      <h2>Ask the match</h2>
      <p className="muted">Answers come only from this match&apos;s recorded balls.</p>

      <div className="suggest-row">
        {EXAMPLES.map((q) => (
          <button key={q} type="button" className="suggest" onClick={() => setText(q)}>
            {q}
          </button>
        ))}
      </div>

      <form className="chat-form" onSubmit={submit}>
        <label className="sr-only" htmlFor="ask-text">
          Your question
        </label>
        <input
          id="ask-text"
          value={text}
          maxLength={MAX_LEN}
          autoComplete="off"
          placeholder="Ask about this match…"
          onChange={(e) => setText(e.target.value)}
        />
        <button type="submit" className="btn btn-primary" disabled={busy || !text.trim()}>
          {busy ? "Thinking…" : "Ask"}
        </button>
      </form>
      <p className="muted counter">
        {text.length}/{MAX_LEN}
      </p>
      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}

      <ul className="ask-list" role="log" aria-live="polite" aria-label="Answers">
        {asks.map((a) => (
          <li key={a.id}>
            <p className="ask-q">You asked: {a.question}</p>
            <p className="ask-a">{a.answer}</p>
          </li>
        ))}
      </ul>
    </section>
  );
}