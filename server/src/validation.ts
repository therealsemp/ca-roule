import type { Batch, Point } from "./db";

export const MAX_POINTS_PER_BATCH = 1000;

/** Validates a batch body sent by the app. Returns the batch, or an error message. */
export function parseBatch(body: unknown): Batch | string {
  if (typeof body !== "object" || body === null) return "body must be a JSON object";
  const { seq, points } = body as Record<string, unknown>;

  if (!Number.isSafeInteger(seq) || (seq as number) < 0) return "seq must be a non-negative integer";
  if (!Array.isArray(points) || points.length === 0) return "points must be a non-empty array";
  if (points.length > MAX_POINTS_PER_BATCH) return `points must contain at most ${MAX_POINTS_PER_BATCH} items`;

  for (const [i, p] of points.entries()) {
    if (!isPoint(p)) return `points[${i}] must be [timestamp, lat, lon, accuracy|null]`;
  }
  return { seq: seq as number, points: points as Point[] };
}

function isPoint(p: unknown): p is Point {
  if (!Array.isArray(p) || p.length !== 4) return false;
  const [ts, lat, lon, acc] = p;
  return (
    Number.isSafeInteger(ts) &&
    ts > 0 &&
    isFiniteNumber(lat) &&
    lat >= -90 &&
    lat <= 90 &&
    isFiniteNumber(lon) &&
    lon >= -180 &&
    lon <= 180 &&
    (acc === null || (isFiniteNumber(acc) && acc >= 0))
  );
}

function isFiniteNumber(v: unknown): v is number {
  return typeof v === "number" && Number.isFinite(v);
}
