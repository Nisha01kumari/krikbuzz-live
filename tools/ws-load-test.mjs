// WebSocket load test: N fans watch the live match; we check every ball reaches every fan quickly.
// Usage: node tools/ws-load-test.mjs <baseUrl> [clients=50] [seconds=60]
const base = process.argv[2];
const CLIENTS = Number(process.argv[3] ?? 50);
const SECONDS = Number(process.argv[4] ?? 60);
if (!base) {
  console.log("Usage: node ws-load-test.mjs https://your-app.onrender.com 50 60");
  process.exit(1);
}

const wsUrl = base.replace(/^http/, "ws") + "/ws?matchId=demo";
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const arrivals = new Map(); // seq -> { ts, times: [arrival time of each client] }
let opened = 0;
let errors = 0;

function startClient() {
  const ws = new WebSocket(wsUrl);
  ws.onopen = () => {
    opened++;
  };
  ws.onmessage = (e) => {
    const now = Date.now();
    let msg;
    try {
      msg = JSON.parse(e.data);
    } catch {
      return;
    }
    if (msg.type !== "ball") return;
    let rec = arrivals.get(msg.seq);
    if (!rec) {
      rec = { ts: msg.ts, times: [] };
      arrivals.set(msg.seq, rec);
    }
    rec.times.push(now);
  };
  ws.onerror = () => {
    errors++;
  };
  return ws;
}

console.log(`Waking the server: ${base}`);
try {
  const r = await fetch(base + "/api/health");
  console.log("health status:", r.status);
} catch (e) {
  console.log("health check failed:", e.message);
}

const sockets = [];
for (let i = 0; i < CLIENTS; i++) sockets.push(startClient());

const waitStart = Date.now();
while (opened < CLIENTS && Date.now() - waitStart < 30000) await sleep(200);
console.log(`connected: ${opened}/${CLIENTS} (errors: ${errors})`);

const startedAt = Date.now(); // only balls broadcast after everyone connected are judged
console.log(`Watching for ${SECONDS} seconds ...`);
await sleep(SECONDS * 1000);
sockets.forEach((s) => s.close());
await sleep(500);

const ages = [];
let evaluated = 0;
let incomplete = 0;
let worstSpread = 0;
for (const [, rec] of [...arrivals].sort((a, b) => a[0] - b[0])) {
  const first = Math.min(...rec.times);
  if (first < startedAt) continue;
  evaluated++;
  if (rec.times.length < opened) incomplete++;
  worstSpread = Math.max(worstSpread, Math.max(...rec.times) - first);
  for (const t of rec.times) ages.push(t - rec.ts);
}
ages.sort((a, b) => a - b);
const pct = (p) => (ages.length ? ages[Math.min(ages.length - 1, Math.floor(p * ages.length))] : NaN);
const maxAge = ages.length ? ages[ages.length - 1] : NaN;

console.log("----- RESULT -----");
console.log(`balls judged:            ${evaluated}`);
console.log(`balls missing a client:  ${incomplete}`);
console.log(`worst spread (ms):       ${worstSpread}`);
console.log(`age p50 / p95 / max (ms): ${pct(0.5)} / ${pct(0.95)} / ${maxAge}`);
const pass = opened === CLIENTS && evaluated >= 5 && incomplete === 0 && maxAge < 1000;
console.log(pass ? "PASS: every ball reached every client within 1 s" : "NOT PASSED: look at the numbers above");
console.log("Note: 'age' includes any clock difference between this PC and the server.");