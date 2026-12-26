// Turns one ball into the little badge shown in the feed.
// Order matters: a wicket is the biggest news, so it is checked first.
export function ballChip(ball) {
  if (ball.wicket) return { label: "W", kind: "wicket", words: "Wicket" };

  switch (ball.extraType) {
    case "wide": {
      // For a wide, "extras" holds the whole value: 1 for the wide + any runs run.
      const more = ball.extras - 1;
      return { label: more > 0 ? `Wd+${more}` : "Wd", kind: "extra", words: "Wide" };
    }
    case "noball":
      // runs = off the bat, extras = the no-ball penalty
      return { label: ball.runs > 0 ? `Nb+${ball.runs}` : "Nb", kind: "extra", words: "No ball" };
    case "bye":
      return { label: `B${ball.extras}`, kind: "extra", words: `${ball.extras} bye` };
    case "legbye":
      return { label: `Lb${ball.extras}`, kind: "extra", words: `${ball.extras} leg bye` };
    default:
      break;
  }

  if (ball.runs === 4) return { label: "4", kind: "four", words: "Four" };
  if (ball.runs === 6) return { label: "6", kind: "six", words: "Six" };
  if (ball.runs === 0) return { label: "•", kind: "dot", words: "Dot ball" };
  return { label: String(ball.runs), kind: "runs", words: `${ball.runs} run${ball.runs === 1 ? "" : "s"}` };
}