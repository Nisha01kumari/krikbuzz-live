import { useEffect, useRef, useState } from "react";

const MAX_BALLS = 200;          // keep the list small
const BACKOFF_START_MS = 1000;  // first retry after 1 s
const BACKOFF_MAX_MS = 10000;   // never wait more than 10 s

// Goes through the Vite proxy in dev and straight to the server on Render.
function socketUrl(matchId, since) {
  const proto = window.location.protocol === "https:" ? "wss" : "ws";
  let url = `${proto}://${window.location.host}/ws?matchId=${encodeURIComponent(matchId)}`;
  if (since !== null) {
    url += `&since=${since}`;   // ask the server to replay everything after our last ball
  }
  return url;
}

/**
 * Live feed for one match.
 * Returns { status, balls (newest first), commentary (seq -> text) }.
 * Other events (leaderboard, chat) are passed to onEvent.
 *
 * startSince: undefined = still finding where to start (do not connect yet),
 *             null      = just go live,
 *             number    = replay every ball after this seq, then go live.
 */
export function useMatchSocket(matchId, onEvent, startSince) {
  const [status, setStatus] = useState("connecting"); // connecting | live | reconnecting
  const [balls, setBalls] = useState([]);
  const [commentary, setCommentary] = useState({});
  const lastSeq = useRef(null);          // last ball we saw. A ref: changing it must not redraw the screen
  const onEventRef = useRef(onEvent);

  useEffect(() => {
    onEventRef.current = onEvent;        // always call the newest callback
  }, [onEvent]);

  useEffect(() => {
    if (startSince === undefined) return; // wait until we know where to start
    if (lastSeq.current === null && startSince !== null) {
      lastSeq.current = startSince;       // first connect replays from here
    }

    let ws = null;
    let timer = null;
    let attempt = 0;
    let stopped = false;                 // true after the component goes away

    function handle(text) {
      let msg;
      try {
        msg = JSON.parse(text);
      } catch {
        return;                          // ignore anything that is not JSON
      }
      if (msg.type === "ball") {
        if (lastSeq.current !== null && msg.seq <= lastSeq.current) {
          return;                        // already seen: replay and live can overlap
        }
        lastSeq.current = msg.seq;
        setBalls((prev) => [msg, ...prev].slice(0, MAX_BALLS));
      } else if (msg.type === "commentary") {
        setCommentary((prev) => ({ ...prev, [msg.seq]: msg.text }));
      } else if (msg.type !== "hello" && onEventRef.current) {
        onEventRef.current(msg);         // leaderboard, chat, ...
      }
    }

    function connect() {
      ws = new WebSocket(socketUrl(matchId, lastSeq.current));
      ws.onopen = () => {
        if (stopped) return;
        attempt = 0;                     // a good connection resets the waiting time
        setStatus("live");
      };
      ws.onmessage = (e) => {
        if (!stopped) handle(e.data);
      };
      ws.onclose = () => {
        if (stopped) return;
        setStatus("reconnecting");
        const delay = Math.min(BACKOFF_START_MS * 2 ** attempt, BACKOFF_MAX_MS);
        attempt += 1;
        timer = setTimeout(connect, delay);   // 1 s, 2 s, 4 s, 8 s, 10 s, 10 s ...
      };
    }

    connect();
    return () => {                       // cleanup: stop everything
      stopped = true;
      clearTimeout(timer);
      if (ws) ws.close();
    };
  }, [matchId, startSince]);

  return { status, balls, commentary };
}