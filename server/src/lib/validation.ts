import type { TrackPoint } from "../models";

export const MAX_POINTS_PER_TRACK_POINT_PACKET = 1000;

/** Validates a track point packet sent by the app (`{p: [...]}`). Returns its points, or an error message. */
export function parseTrackPointPacket(body: unknown): TrackPoint[] | string {
  if (typeof body !== "object" || body === null) return "body must be a JSON object";
  const { p: points } = body as Record<string, unknown>;

  if (!Array.isArray(points) || points.length === 0) return "p must be a non-empty array";
  if (points.length > MAX_POINTS_PER_TRACK_POINT_PACKET) return `p must contain at most ${MAX_POINTS_PER_TRACK_POINT_PACKET} items`;

  const parsed: TrackPoint[] = [];
  for (const [i, p] of points.entries()) {
    const point = parsePoint(p);
    if (!point) return `p[${i}] must be {t, lat, lon, acc} with valid values`;
    parsed.push(point);
  }
  return parsed;
}

/** Keeps only the known fields, so unexpected data is never stored. */
function parsePoint(p: unknown): TrackPoint | null {
  if (typeof p !== "object" || p === null) return null;
  const { t, lat, lon, acc = null } = p as Record<string, unknown>;
  const valid =
    Number.isSafeInteger(t) &&
    (t as number) > 0 &&
    isFiniteNumber(lat) &&
    lat >= -90 &&
    lat <= 90 &&
    isFiniteNumber(lon) &&
    lon >= -180 &&
    lon <= 180 &&
    (acc === null || (isFiniteNumber(acc) && acc >= 0));
  return valid ? { t: t as number, lat: lat as number, lon: lon as number, acc: acc as number | null } : null;
}

function isFiniteNumber(v: unknown): v is number {
  return typeof v === "number" && Number.isFinite(v);
}
