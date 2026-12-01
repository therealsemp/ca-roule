// Public tracking for followers: no account, the ride id in the URL is the secret.
import { Hono } from "hono";
import type { AppEnv } from "../models";
import { listBatchesAfter } from "../repositories/batch";
import { findRideWithCyclist } from "../repositories/ride";

export const trackingRoutes = new Hono<AppEnv>();

/** Tracking page (static HTML; its script reads the ride id from the URL). */
trackingRoutes.get("/s/:rideId", (c) => c.env.ASSETS.fetch(new URL("/track.html", c.req.url)));

/** Ride state and the batches newer than `after` (a batch time), so the page only loads what it lacks. */
trackingRoutes.get("/api/view/:rideId", async (c) => {
  const ride = await findRideWithCyclist(c.env.DB, c.req.param("rideId"));
  if (!ride) return c.json({ error: "ride_not_found" }, 404);

  const after = Number(c.req.query("after") ?? 0);
  const batches = await listBatchesAfter(c.env.DB, ride.id, Number.isSafeInteger(after) ? after : 0);

  return c.json({ cyclist: ride.cyclist, startedAt: ride.startedAt, endedAt: ride.endedAt, batches });
});
