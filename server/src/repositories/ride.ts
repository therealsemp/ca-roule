import type { Ride, RideType } from "../models";

interface RideRow {
  id: string;
  user_id: number;
  type: RideType;
  started_at: number;
  ended_at: number | null;
}

const toRide = (row: RideRow): Ride => ({
  id: row.id,
  userId: row.user_id,
  type: row.type,
  startedAt: row.started_at,
  endedAt: row.ended_at,
});

export async function insertRide(db: D1Database, ride: Ride): Promise<void> {
  await db
    .prepare("INSERT INTO ride (id, user_id, type, started_at, ended_at) VALUES (?, ?, ?, ?, ?)")
    .bind(ride.id, ride.userId, ride.type, ride.startedAt, ride.endedAt)
    .run();
}

export async function findRide(db: D1Database, id: string): Promise<Ride | null> {
  const row = await db.prepare("SELECT * FROM ride WHERE id = ?").bind(id).first<RideRow>();
  return row && toRide(row);
}

/** A ride with its cyclist's first name, for the public view. */
export async function findRideWithCyclist(db: D1Database, id: string): Promise<(Ride & { cyclist: string }) | null> {
  const row = await db
    .prepare("SELECT r.*, u.first_name AS cyclist FROM ride r JOIN user u ON u.id = r.user_id WHERE r.id = ?")
    .bind(id)
    .first<RideRow & { cyclist: string }>();
  return row && { ...toRide(row), cyclist: row.cyclist };
}

/** Sets the end time, unless the ride has already ended. */
export async function endRide(db: D1Database, id: string, endedAt: number): Promise<void> {
  await db.prepare("UPDATE ride SET ended_at = ? WHERE id = ? AND ended_at IS NULL").bind(endedAt, id).run();
}

/**
 * Ends the rides still in progress that started before `startedBefore`, at the time their last packet was
 * received (their start if none). Returns how many were ended.
 */
export async function endRidesStartedBefore(db: D1Database, startedBefore: number): Promise<number> {
  const { meta } = await db
    .prepare(
      `UPDATE ride
       SET ended_at = COALESCE((SELECT MAX(received_at) FROM track_point_packet WHERE ride_id = ride.id), started_at)
       WHERE ended_at IS NULL AND started_at < ?`,
    )
    .bind(startedBefore)
    .run();
  return meta.changes;
}

/** Deletes the rides that ended before `endedBefore`, their packets with them (ON DELETE CASCADE). Returns how many. */
export async function deleteRidesEndedBefore(db: D1Database, endedBefore: number): Promise<number> {
  // RETURNING rather than meta.changes, which also counts the packets deleted by the cascade.
  const { results } = await db.prepare("DELETE FROM ride WHERE ended_at < ? RETURNING id").bind(endedBefore).all();
  return results.length;
}
