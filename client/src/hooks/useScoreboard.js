import { useEffect, useRef, useState } from "react";

// Loads the scoreboard from GET /api/matches and reloads it whenever a new ball arrives.
// "call" is auth.call (adds the token). "latestSeq" is the newest ball's seq.
export function useScoreboard(call, matchId, latestSeq) {
  const [match, setMatch] = useState(null);
  const [error, setError] = useState(null);

  // Keep the newest "call" in a ref so it never has to be a dependency (no fetch loop).
  const callRef = useRef(call);
  useEffect(() => {
    callRef.current = call;
  }, [call]);

  useEffect(() => {
    let cancelled = false; // ignore answers that arrive after a newer request started
    callRef
      .current("/api/matches")
      .then((list) => {
        if (cancelled) return;
        setMatch(list.find((m) => m.id === matchId) ?? null);
        setError(null);
      })
      .catch(() => {
        if (!cancelled) setError("Could not load the scoreboard.");
      });
    return () => {
      cancelled = true;
    };
  }, [matchId, latestSeq]);

  return { match, error };
}