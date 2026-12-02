// Job run by the Cron Trigger (see `scheduled` in src/index.ts).
import { endRidesStartedBefore } from "../repositories/ride";

/** A ride still in progress this long after its start was forgotten: it is ended (US10). */
export const MAX_RIDE_DURATION_MS = 12 * 60 * 60_000;

/** Ends the rides forgotten in progress, at the time of their last packet; returns how many were ended. */
export async function endForgottenRides(db: D1Database, now: number): Promise<number> {
  return endRidesStartedBefore(db, now - MAX_RIDE_DURATION_MS);
}
