// Public tracking for followers: no account, the ride id in the URL is the secret.
import { Hono } from "hono";
import type { AppEnv } from "../models";
import { listTrackPointPacketsAfter } from "../repositories/track-point-packet";
import { findRideWithCyclist } from "../repositories/ride";

export const trackingRoutes = new Hono<AppEnv>();

/** Tracking page (static HTML; its script reads the ride id from the URL). */
trackingRoutes.get("/s/:rideId", (c) => c.env.ASSETS.fetch(new URL("/track.html", c.req.url)));

/** Ride state and the packets newer than `after` (a packet time), so the page only loads what it lacks. */
trackingRoutes.get("/api/view/:rideId", async (c) => {
  const ride = await findRideWithCyclist(c.env.DB, c.req.param("rideId"));
  if (!ride) return c.json({ error: "ride_not_found" }, 404);

  const after = Number(c.req.query("after") ?? 0);
  const packets = await listTrackPointPacketsAfter(c.env.DB, ride.id, Number.isSafeInteger(after) ? after : 0);

  return c.json({
    cyclist: ride.cyclist,
    type: ride.type,
    startedAt: ride.startedAt,
    endedAt: ride.endedAt,
    // Short JSON names: "p" are the packet's points.
    packets: packets.map((packet) => ({ t: packet.t, p: packet.points })),
  });
});
