import type { TrackPointPacket, TrackPoint } from "../models";

/**
 * Stores a packet. A packet already stored for the same ride and time is left untouched,
 * so the app can safely resend a packet after a network error.
 */
export async function insertTrackPointPacket(db: D1Database, rideId: string, packet: TrackPointPacket, receivedAt: number): Promise<void> {
  await db
    .prepare("INSERT OR IGNORE INTO track_point_packet (ride_id, t, received_at, points) VALUES (?, ?, ?, ?)")
    .bind(rideId, packet.t, receivedAt, JSON.stringify(packet.points))
    .run();
}

/** Packets of a ride whose time is strictly after `after`, oldest first. */
export async function listTrackPointPacketsAfter(db: D1Database, rideId: string, after: number): Promise<TrackPointPacket[]> {
  const { results } = await db
    .prepare("SELECT t, points FROM track_point_packet WHERE ride_id = ? AND t > ? ORDER BY t")
    .bind(rideId, after)
    .all<{ t: number; points: string }>();
  return results.map((row) => ({ t: row.t, points: JSON.parse(row.points) as TrackPoint[] }));
}
