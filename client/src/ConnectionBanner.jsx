// A thin bar that tells the fan what the live connection is doing.
export default function ConnectionBanner({ status, online }) {
  let text = null;
  let kind = "info";

  if (!online) {
    text = "You are offline. Live updates will resume when your connection returns.";
    kind = "warn";
  } else if (status === "reconnecting") {
    text = "Connection lost. Reconnecting… we will catch up on any missed balls.";
    kind = "warn";
  } else if (status === "connecting") {
    text = "Connecting to the live feed…";
  }

  if (!text) return null;
  return (
    <div className={`banner banner-${kind}`} role="status">
      {text}
    </div>
  );
}