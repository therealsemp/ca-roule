import type { Batch, TrackPoint } from "../models";

/**
 * Stores a batch. A batch already stored for the same ride and time is left untouched,
 * so the app can safely resend a batch after a network error.
 */
export async function insertBatch(db: D1Database, rideId: string, batch: Batch, receivedAt: number): Promise<void> {
  await db
    .prepare("INSERT OR IGNORE INTO batches (ride_id, t, received_at, points) VALUES (?, ?, ?, ?)")
    .bind(rideId, batch.t, receivedAt, JSON.stringify(batch.points))
    .run();
}

/** Batches of a ride whose time is strictly after `after`, oldest first. */
export async function listBatchesAfter(db: D1Database, rideId: string, after: number): Promise<Batch[]> {
  const { results } = await db
    .prepare("SELECT t, points FROM batches WHERE ride_id = ? AND t > ? ORDER BY t")
    .bind(rideId, after)
    .all<{ t: number; points: string }>();
  return results.map((row) => ({ t: row.t, points: JSON.parse(row.points) as TrackPoint[] }));
}
