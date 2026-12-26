import { useEffect, useRef, useState } from "react";

const MAX_LEN = 300;

function sendErrorText(err) {
  if (err.status === 429) {
    return err.retryAfter
      ? `You are sending too fast. Try again in ${err.retryAfter} seconds.`
      : "You are sending too fast. Please wait a moment.";
  }
  if (err.status === 422 || err.code === "message_blocked") {
    return "That message was blocked by moderation. Please keep it respectful.";
  }
  if (err.status === 400) return "A message must be between 1 and 300 characters.";
  if (err.status === 404) return "This match could not be found.";
  return "Could not send your message. Please try again.";
}

export default function ChatPanel({ call, matchId, userId, messages, loaded, error }) {
  const [text, setText] = useState("");
  const [sending, setSending] = useState(false);
  const [sendError, setSendError] = useState(null);
  const listRef = useRef(null);

  // Keep the newest message in view.
  useEffect(() => {
    const el = listRef.current;
    if (el) el.scrollTop = el.scrollHeight;
  }, [messages.length]);

  async function submit(e) {
    e.preventDefault();
    const clean = text.trim();
    if (!clean || sending) return;
    setSending(true);
    setSendError(null);
    try {
      // We do not add the message ourselves: the server broadcasts it back to everyone,
      // including us, and that is the one copy we show.
      await call(`/api/matches/${matchId}/chat`, { method: "POST", body: { text: clean } });
      setText("");
    } catch (err) {
      setSendError(sendErrorText(err));
    } finally {
      setSending(false);
    }
  }

  return (
    <section className="card chat">
      <h2>Fan chat</h2>

      {error && !loaded && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
      {!loaded && !error && <p className="muted">Loading messages…</p>}
      {loaded && messages.length === 0 && <p className="muted">No messages yet. Say hello!</p>}

      <ul className="chat-list" ref={listRef} role="log" aria-live="polite" aria-label="Chat messages">
        {messages.map((m) => (
          <li key={m.id} className={`chat-msg${m.userId === userId ? " mine" : ""}`}>
            <span className="chat-name">{m.name}</span>
            <span className="chat-text">{m.text}</span>
          </li>
        ))}
      </ul>

      <form className="chat-form" onSubmit={submit}>
        <label className="sr-only" htmlFor="chat-text">
          Message
        </label>
        <input
          id="chat-text"
          value={text}
          maxLength={MAX_LEN}
          autoComplete="off"
          placeholder="Say something…"
          onChange={(e) => setText(e.target.value)}
        />
        <button type="submit" className="btn btn-primary" disabled={sending || !text.trim()}>
          {sending ? "…" : "Send"}
        </button>
      </form>
      <p className="muted counter">
        {text.length}/{MAX_LEN}
      </p>
      {sendError && (
        <p className="error" role="alert">
          {sendError}
        </p>
      )}
    </section>
  );
}