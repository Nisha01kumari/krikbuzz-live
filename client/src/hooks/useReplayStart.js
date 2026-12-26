import { useEffect, useRef, useState } from "react";

// Finds where the live feed should start: "the newest ball minus <count>".
// Returns undefined while asking, null if we cannot tell (just go live), or a seq number.
export function useReplayStart(call, matchId, count = 30) {
  const [start, setStart] = useState(undefined);

  const callRef = useRef(call);
  useEffect(() => {
    callRef.current = call;
  }, [call]);

  useEffect(() => {
    let cancelled = false;
    callRef
      .current("/api/matches")
      .then((list) => {
        if (cancelled) return;
        const sb = list.find((m) => m.id === matchId)?.scoreboard;
        const last = sb?.currentOver?.[sb.currentOver.length - 1];
        setStart(last ? Math.max(last.seq - count, 0) : null);
      })
      .catch(() => {
        if (!cancelled) setStart(null); // could not ask: fall back to live only
      });
    return () => {
      cancelled = true;
    };
  }, [matchId, count]);

  return start;
}