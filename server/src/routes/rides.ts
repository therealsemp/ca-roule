// Rides API used by the Android app, authenticated with the user's API token.
import { Hono } from "hono";
import { randomToken } from "../lib/crypto";
import { parseTrackPointPacket } from "../lib/validation";
import { requireUser } from "../middleware/auth";
import type { AppEnv, Ride } from "../models";
import { insertTrackPointPacket } from "../repositories/track-point-packet";
import { endRide, findRide, insertRide } from "../repositories/ride";

export const rideRoutes = new Hono<AppEnv>();

rideRoutes.use("*", requireUser);

rideRoutes.post("/", async (c) => {
  const ride: Ride = {
    id: randomToken(16),
    userId: c.get("user").id,
    startedAt: Date.now(),
    endedAt: null,
  };
  await insertRide(c.env.DB, ride);
  const shareUrl = new URL(`/s/${ride.id}`, c.req.url).toString();
  return c.json({ id: ride.id, shareUrl, startedAt: ride.startedAt }, 201);
});

rideRoutes.post("/:id/track-point-packets", async (c) => {
  const ride = await findRide(c.env.DB, c.req.param("id"));
  if (!ride || ride.userId !== c.get("user").id) return c.json({ error: "ride_not_found" }, 404);
  if (ride.endedAt !== null) return c.json({ error: "ride_ended" }, 409);

  const body = await c.req.json().catch(() => null);
  const points = parseTrackPointPacket(body);
  if (typeof points === "string") return c.json({ error: "invalid_track_point_packet", message: points }, 400);

  const t = Math.min(...points.map((p) => p.t));
  await insertTrackPointPacket(c.env.DB, ride.id, { t, points }, Date.now());
  return c.body(null, 204);
});

rideRoutes.post("/:id/stop", async (c) => {
  const ride = await findRide(c.env.DB, c.req.param("id"));
  if (!ride || ride.userId !== c.get("user").id) return c.json({ error: "ride_not_found" }, 404);

  // Stopping twice is harmless: the first end time is kept.
  const endedAt = ride.endedAt ?? Date.now();
  if (ride.endedAt === null) await endRide(c.env.DB, ride.id, endedAt);
  return c.json({ id: ride.id, endedAt });
});
