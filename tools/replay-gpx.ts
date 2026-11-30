// Replays a GPX track against the server, as the Android app would.
//
//   LIVETRACK_TOKEN=<token> node tools/replay-gpx.ts <file.gpx> [--url http://localhost:8787] [--speed 10]
//
// Starts a ride, sends the points in batches of 30 s of ride time, then stops the ride.
// Point timestamps are shifted so that the ride starts now. --speed N sends batches N times
// faster than real time (timestamps keep the real ride pace, so speeds stay realistic).
import { readFileSync } from "node:fs";
import { parseArgs } from "node:util";

interface TrackPoint {
  t: number;
  lat: number;
  lon: number;
  acc: number | null;
}

const BATCH_SPAN_MS = 30_000;

const { values, positionals } = parseArgs({
  allowPositionals: true,
  options: {
    url: { type: "string", default: "http://localhost:8787" },
    speed: { type: "string", default: "1" },
    token: { type: "string" },
  },
});

const file = positionals[0];
const token = values.token ?? process.env.LIVETRACK_TOKEN;
const speed = Number(values.speed);
if (!file || !token || !(speed > 0)) {
  console.error("Usage: LIVETRACK_TOKEN=<token> node tools/replay-gpx.ts <file.gpx> [--url <server>] [--speed <factor>]");
  process.exit(1);
}

function parseGpx(xml: string): TrackPoint[] {
  const points: TrackPoint[] = [];
  for (const m of xml.matchAll(/<trkpt\b([^>]*)>([\s\S]*?)<\/trkpt>/g)) {
    const attrs = m[1] ?? "";
    const lat = Number(/lat="([^"]+)"/.exec(attrs)?.[1]);
    const lon = Number(/lon="([^"]+)"/.exec(attrs)?.[1]);
    const time = Date.parse(/<time>([^<]+)<\/time>/.exec(m[2] ?? "")?.[1] ?? "");
    if (Number.isFinite(lat) && Number.isFinite(lon) && Number.isFinite(time)) points.push({ t: time, lat, lon, acc: null });
  }
  return points;
}

function toBatches(points: TrackPoint[]): TrackPoint[][] {
  const batches: TrackPoint[][] = [];
  for (const p of points) {
    const current = batches.at(-1);
    if (current && p.t - current[0]!.t < BATCH_SPAN_MS) current.push(p);
    else batches.push([p]);
  }
  return batches;
}

async function api(path: string, body?: unknown): Promise<Response> {
  const res = await fetch(new URL(path, values.url), {
    method: "POST",
    headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  if (!res.ok) throw new Error(`${path}: HTTP ${res.status} ${await res.text()}`);
  return res;
}

const sleep = (ms: number) => new Promise((resolve) => setTimeout(resolve, ms));

const gpxPoints = parseGpx(readFileSync(file, "utf8"));
if (gpxPoints.length === 0) {
  console.error(`No timed track points found in ${file}`);
  process.exit(1);
}
const shift = Date.now() - gpxPoints[0]!.t;
const batches = toBatches(gpxPoints.map((p) => ({ ...p, t: p.t + shift })));

const ride = (await (await api("/api/rides")).json()) as { id: string; shareUrl: string };
console.log(`Ride ${ride.id}\nTracking page: ${ride.shareUrl}\n`);
console.log(`${gpxPoints.length} points in ${batches.length} batches, one every ${BATCH_SPAN_MS / 1000 / speed} s`);

for (const [i, points] of batches.entries()) {
  if (i > 0) await sleep(BATCH_SPAN_MS / speed);
  await api(`/api/rides/${ride.id}/batches`, { points });
  console.log(`  batch ${i + 1}/${batches.length} sent (${points.length} points)`);
}

await api(`/api/rides/${ride.id}/stop`);
console.log("\nRide stopped.");
