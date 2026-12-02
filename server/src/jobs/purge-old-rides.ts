// Job run by the Cron Trigger (see `scheduled` in src/index.ts).
import { deleteRidesEndedBefore } from "../repositories/ride";

/** A ride and its packets are deleted this long after its end (US13). */
export const RETENTION_MS = 7 * 24 * 60 * 60_000;

/** Deletes the rides ended long ago, their packets with them (ON DELETE CASCADE); returns how many were deleted. */
export async function purgeOldRides(db: D1Database, now: number): Promise<number> {
  return deleteRidesEndedBefore(db, now - RETENTION_MS);
}
