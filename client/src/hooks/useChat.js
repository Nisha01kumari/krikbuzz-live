import { useCallback, useEffect, useRef, useState } from "react";

const MAX_MESSAGES = 100;

// Merge by id: the same message arriving twice (history + live) collapses into one,
// and the order we receive them in does not matter.
function merge(prev, incoming) {
  const byId = new Map();
  for (const m of prev) byId.set(m.id, m);
  for (const m of incoming) {
    byId.set(m.id, { id: m.id, userId: m.userId, name: m.name, text: m.text, ts: m.ts });
  }
  return [...byId.values()].sort((a, b) => a.id - b.id).slice(-MAX_MESSAGES);
}

export function useChat(call, matchId) {
  const [messages, setMessages] = useState([]); // oldest first
  const [loaded, setLoaded] = useState(false);
  const [error, setError] = useState(null);

  const callRef = useRef(call);
  useEffect(() => {
    callRef.current = call;
  }, [call]);

  const add = useCallback((incoming) => {
    setMessages((prev) => merge(prev, incoming));
  }, []);

  // Loads recent history. Called when the socket becomes live (also after a reconnect,
  // because chat messages missed while offline are not replayed by the socket).
  const reload = useCallback(() => {
    callRef
      .current(`/api/matches/${matchId}/chat?limit=50`)
      .then((list) => {
        add(list);
        setLoaded(true);
        setError(null);
      })
      .catch(() => setError("Could not load earlier messages."));
  }, [matchId, add]);

  return { messages, loaded, error, add, reload };
}