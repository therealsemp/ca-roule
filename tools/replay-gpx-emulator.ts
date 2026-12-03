// Replays a GPX track on the Android emulator: for each point, sets the emulator's GPS position and its barometer
// (the pressure of the point's altitude, <ele>), so that the app records the ride as on a real phone (US15).
// Start the ride in the app; the script only moves the phone. At the end, it prints the elevation gain of the GPX,
// computed like the tracking page, to compare with the page.
//
//   node tools/replay-gpx-emulator.ts <file.gpx> [--speed 3]
//
// --speed N replays N times faster than the ride. The app measures a position every 2 s of real time, so it sees
// one point every 2 × N s of the ride; the elevation gain stays right, the speeds shown are N times too high.
// Ctrl+C stops the replay. The barometer is set back to sea level (1013.25 hPa) at the end.
import { execFileSync } from "node:child_process";
import { existsSync, readFileSync, readdirSync } from "node:fs";
import { setTimeout as sleep } from "node:timers/promises";
import { parseArgs } from "node:util";
// @ts-expect-error plain JS module of the tracking page, no type declarations
import { elevationGain } from "../server/public/stats.js";

interface GpxPoint {
  t: number;
  lat: number;
  lon: number;
  alt: number | null;
}

/** Pressure of the standard atmosphere at sea level, in hPa: the reference the app uses to compute the altitude. */
const SEA_LEVEL_HPA = 1013.25;
/** How often the script checks which point is due; well below the app's 2 s between two positions. */
const TICK_MS = 250;

const { values, positionals } = parseArgs({
  allowPositionals: true,
  options: { speed: { type: "string", default: "3" } },
});
const file = positionals[0];
const speed = Number(values.speed);
if (!file || !(speed > 0)) {
  console.error("Usage: node tools/replay-gpx-emulator.ts <file.gpx> [--speed <factor, default 3>]");
  process.exit(1);
}

/** The adb of the Windows Android SDK (the emulator runs on Windows, see tools/emulator.sh), or ADB, or `adb`. */
function findAdb(): string {
  if (process.env.ADB) return process.env.ADB;
  const users = "/mnt/c/Users";
  for (const user of existsSync(users) ? readdirSync(users) : []) {
    const adb = `${users}/${user}/AppData/Local/Android/Sdk/platform-tools/adb.exe`;
    if (existsSync(adb)) return adb;
  }
  return "adb";
}
const ADB = findAdb();

/** Sends a command to the emulator console. */
function emulator(...command: string[]): void {
  execFileSync(ADB, ["emu", ...command], { stdio: "ignore" });
}

/** Inverse of Android's SensorManager.getAltitude: the pressure that the app reads as [altitude] metres. */
function pressureAt(altitude: number): number {
  return SEA_LEVEL_HPA * Math.pow(1 - altitude / 44330, 5.255);
}

function parseGpx(xml: string): GpxPoint[] {
  const points: GpxPoint[] = [];
  for (const m of xml.matchAll(/<trkpt\b([^>]*)>([\s\S]*?)<\/trkpt>/g)) {
    const attrs = m[1] ?? "";
    const body = m[2] ?? "";
    const lat = Number(/lat="([^"]+)"/.exec(attrs)?.[1]);
    const lon = Number(/lon="([^"]+)"/.exec(attrs)?.[1]);
    const time = Date.parse(/<time>([^<]+)<\/time>/.exec(body)?.[1] ?? "");
    const ele = Number(/<ele>([^<]+)<\/ele>/.exec(body)?.[1]);
    if (Number.isFinite(lat) && Number.isFinite(lon) && Number.isFinite(time)) {
      points.push({ t: time, lat, lon, alt: Number.isFinite(ele) ? ele : null });
    }
  }
  return points;
}

const points = parseGpx(readFileSync(file, "utf8"));
if (points.length === 0) {
  console.error(`No timed track points found in ${file}`);
  process.exit(1);
}
const first = points[0]!;
const rideMs = points.at(-1)!.t - first.t;
const withAltitude = points.filter((p) => p.alt !== null).length;
console.log(
  `${points.length} points (${withAltitude} with an altitude), ${Math.round(rideMs / 60_000)} min of ride, ` +
    `replayed ×${speed}: about ${Math.round(rideMs / speed / 60_000)} min.`,
);
console.log("Start the ride in the app now, if not done yet. Ctrl+C stops the replay.\n");

const interrupt = new AbortController();
process.on("SIGINT", () => interrupt.abort());

const start = Date.now();
let sent = -1;
while (!interrupt.signal.aborted && sent < points.length - 1) {
  // The last point due at this instant of the replay; the ones skipped in between the app would not see anyway.
  const due = first.t + (Date.now() - start) * speed;
  let index = sent;
  while (index + 1 < points.length && points[index + 1]!.t <= due) index++;
  if (index > sent) {
    const point = points[index]!;
    try {
      emulator("geo", "fix", String(point.lon), String(point.lat));
      if (point.alt !== null) emulator("sensor", "set", "pressure", pressureAt(point.alt).toFixed(4));
    } catch (error) {
      // Ctrl+C also stops the adb being run: not an error.
      if (interrupt.signal.aborted) break;
      throw error;
    }
    sent = index;
    const minutes = Math.round((point.t - first.t) / 60_000);
    process.stdout.write(`\r  ${minutes} / ${Math.round(rideMs / 60_000)} min of ride, altitude ${point.alt ?? "–"} m   `);
  }
  await sleep(TICK_MS, undefined, { signal: interrupt.signal }).catch(() => {});
}

emulator("sensor", "set", "pressure", String(SEA_LEVEL_HPA));
console.log(interrupt.signal.aborted ? "\n\nInterrupted." : "\n\nDone: stop the ride in the app.");
const gainM = elevationGain(points.slice(0, sent + 1));
console.log(
  gainM === null
    ? "No altitude in the GPX."
    : `Elevation gain of the GPX replayed so far, computed like the tracking page: ${Math.round(gainM)} m ` +
        "(the page may differ a little: the app records one point every 2 s of real time).",
);
