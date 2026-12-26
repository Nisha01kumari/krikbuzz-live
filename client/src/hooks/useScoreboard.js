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
    // Wait a moment: a burst of replayed balls changes latestSeq many times in a row,
    // and only the last change should cause a request (a "debounce").
    const timer = setTimeout(() => {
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
    }, 150);
    return () => {
      cancelled = true;
      clearTimeout(timer);
    };
  }, [matchId, latestSeq]);

  return { match, error };
}