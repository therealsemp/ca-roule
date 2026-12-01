// Replays a GPX track against the server, as the Android app would.
//
//   CAROULE_TOKEN=<token> node tools/replay-gpx.ts <file.gpx> [--url http://localhost:8787] [--speed 10] [--no-stop]
//
// Starts a ride, sends the points in packets of 30 s of ride time, then stops the ride.
// Ctrl+C stops the ride early (a second Ctrl+C quits at once).
// --no-stop never stops the ride, at the end or on Ctrl+C: it simulates a phone that loses the
// network or shuts down, the tracking page then shows "No news" after 5 min.
// Point timestamps are shifted so that the ride starts now. --speed N sends packets N times
// faster than real time (timestamps keep the real ride pace, so speeds stay realistic).
import { readFileSync } from "node:fs";
import { setTimeout as sleep } from "node:timers/promises";
import { parseArgs } from "node:util";

interface TrackPoint {
  t: number;
  lat: number;
  lon: number;
  acc: number | null;
}

const TRACK_POINT_PACKET_SPAN_MS = 30_000;

const { values, positionals } = parseArgs({
  allowPositionals: true,
  options: {
    url: { type: "string", default: "http://localhost:8787" },
    speed: { type: "string", default: "1" },
    token: { type: "string" },
    "no-stop": { type: "boolean", default: false },
  },
});

const file = positionals[0];
const token = values.token ?? process.env.CAROULE_TOKEN;
const speed = Number(values.speed);
if (!file || !token || !(speed > 0)) {
  console.error(
    "Usage: CAROULE_TOKEN=<token> node tools/replay-gpx.ts <file.gpx> [--url <server>] [--speed <factor>] [--no-stop]",
  );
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

function toTrackPointPackets(points: TrackPoint[]): TrackPoint[][] {
  const packets: TrackPoint[][] = [];
  for (const p of points) {
    const current = packets.at(-1);
    if (current && p.t - current[0]!.t < TRACK_POINT_PACKET_SPAN_MS) current.push(p);
    else packets.push([p]);
  }
  return packets;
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

const gpxPoints = parseGpx(readFileSync(file, "utf8"));
if (gpxPoints.length === 0) {
  console.error(`No timed track points found in ${file}`);
  process.exit(1);
}
const shift = Date.now() - gpxPoints[0]!.t;
const packets = toTrackPointPackets(gpxPoints.map((p) => ({ ...p, t: p.t + shift })));

const ride = (await (await api("/api/rides")).json()) as { id: string; shareUrl: string };
console.log(`Ride ${ride.id}\nTracking page: ${ride.shareUrl}\n`);
console.log(`${gpxPoints.length} points in ${packets.length} packets, one every ${TRACK_POINT_PACKET_SPAN_MS / 1000 / speed} s`);

// First Ctrl+C: interrupt the replay (the packet being sent is finished first). Second one: quit at once.
const interrupt = new AbortController();
process.on("SIGINT", () => {
  if (interrupt.signal.aborted) process.exit(130);
  interrupt.abort();
});

for (const [i, points] of packets.entries()) {
  if (i > 0) await sleep(TRACK_POINT_PACKET_SPAN_MS / speed, undefined, { signal: interrupt.signal }).catch(() => {});
  if (interrupt.signal.aborted) {
    console.log(`\nInterrupted after ${i}/${packets.length} packets.`);
    break;
  }
  await api(`/api/rides/${ride.id}/track-point-packets`, { p: points });
  console.log(`  packet ${i + 1}/${packets.length} sent (${points.length} points)`);
}

if (values["no-stop"]) {
  console.log("\nRide left open (--no-stop): the tracking page will show \"No news\" after 5 min.");
} else {
  await api(`/api/rides/${ride.id}/stop`);
  console.log("\nRide stopped.");
}
