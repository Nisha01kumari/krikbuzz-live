import { useCallback, useEffect, useState } from "react";
import { useMatchSocket } from "./hooks/useMatchSocket.js";
import { useScoreboard } from "./hooks/useScoreboard.js";
import { useChat } from "./hooks/useChat.js";
import { useReplayStart } from "./hooks/useReplayStart.js";
import { useOnline } from "./hooks/useOnline.js";
import ConnectionBanner from "./ConnectionBanner.jsx";
import Scoreboard from "./Scoreboard.jsx";
import BallFeed from "./BallFeed.jsx";
import PredictPanel from "./PredictPanel.jsx";
import Leaderboard from "./Leaderboard.jsx";
import ChatPanel from "./ChatPanel.jsx";
import AskPanel from "./AskPanel.jsx";

const STATUS_LABEL = { connecting: "Connecting", live: "Live", reconnecting: "Reconnecting" };
const TABS = [
  { id: "live", label: "Live" },
  { id: "predict", label: "Predict" },
  { id: "board", label: "Board" },
  { id: "chat", label: "Chat" },
  { id: "ask", label: "Ask" },
];
const MATCH_ID = "demo";
const MAX_ASKS = 20;

export default function MatchCentre({ auth }) {
  const [tab, setTab] = useState("live");
  const [boardTick, setBoardTick] = useState(0); // bumps when the server says "leaderboard changed"
  const [asks, setAsks] = useState([]); // newest first
  const online = useOnline();
  const chat = useChat(auth.call, MATCH_ID);
  const startSince = useReplayStart(auth.call, MATCH_ID, 30); // where the feed should start
  const addChat = chat.add;

  const onEvent = useCallback(
    (msg) => {
      if (msg.type === "leaderboard") setBoardTick((t) => t + 1);
      if (msg.type === "chat") addChat([msg]);
    },
    [addChat],
  );

  const onAnswer = useCallback((item) => {
    setAsks((prev) => [item, ...prev].slice(0, MAX_ASKS));
  }, []);

  // The socket lives here (the parent), so switching tabs never disconnects it.
  // It waits until startSince is known, then replays the last balls and goes live.
  const { status, balls, commentary } = useMatchSocket(MATCH_ID, onEvent, startSince);
  const latestSeq = balls[0]?.seq ?? null; // newest ball first
  const { match, error } = useScoreboard(auth.call, MATCH_ID, latestSeq);

  // Load chat history whenever we become live (first connect and every reconnect).
  const reloadChat = chat.reload;
  useEffect(() => {
    if (status === "live") reloadChat();
  }, [status, reloadChat]);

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
        <ConnectionBanner status={status} online={online} />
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
        {tab === "chat" && (
          <ChatPanel
            call={auth.call}
            matchId={MATCH_ID}
            userId={auth.user?.id}
            messages={chat.messages}
            loaded={chat.loaded}
            error={chat.error}
          />
        )}
        {tab === "ask" && (
          <AskPanel call={auth.call} matchId={MATCH_ID} asks={asks} onAnswer={onAnswer} />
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