// Helpers for the job tests: rides and packets written straight into the test database.
import { env } from "cloudflare:workers";

export const HOUR = 60 * 60_000;
export const DAY = 24 * HOUR;
export const NOW = Date.UTC(2026, 5, 10, 3, 0);

/** Empties the tables and creates the user 1 the rides belong to. */
export async function resetDatabase(): Promise<void> {
  await env.DB.batch([
    env.DB.prepare("DELETE FROM track_point_packet"),
    env.DB.prepare("DELETE FROM ride"),
    env.DB.prepare("DELETE FROM user"),
    env.DB.prepare("INSERT INTO user (id, email, first_name, created_at) VALUES (1, 'julien@example.com', 'Julien', 0)"),
  ]);
}

export async function insertRide(id: string, startedAt: number, endedAt: number | null): Promise<void> {
  await env.DB.prepare("INSERT INTO ride (id, user_id, started_at, ended_at) VALUES (?, 1, ?, ?)").bind(id, startedAt, endedAt).run();
}

export async function insertPacket(rideId: string, t: number, receivedAt: number): Promise<void> {
  await env.DB.prepare("INSERT INTO track_point_packet (ride_id, t, received_at, points) VALUES (?, ?, ?, '[]')")
    .bind(rideId, t, receivedAt)
    .run();
}

export const endedAt = (id: string) =>
  env.DB.prepare("SELECT ended_at FROM ride WHERE id = ?").bind(id).first<number>("ended_at");

export const rideIds = async () =>
  (await env.DB.prepare("SELECT id FROM ride ORDER BY id").all<{ id: string }>()).results.map((r) => r.id);

export const packetRideIds = async () =>
  (await env.DB.prepare("SELECT DISTINCT ride_id FROM track_point_packet ORDER BY ride_id").all<{ ride_id: string }>()).results.map(
    (r) => r.ride_id,
  );
