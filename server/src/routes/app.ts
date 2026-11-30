// API used by the Android app, authenticated with the user's API token.
import { Hono } from "hono";
import { randomToken } from "../lib/crypto";
import { parseBatchPoints } from "../lib/validation";
import { requireUser } from "../middleware/auth";
import type { AppEnv, Ride } from "../models";
import { insertBatch } from "../repositories/batches";
import { endRide, findRide, insertRide } from "../repositories/rides";

export const appRoutes = new Hono<AppEnv>();

appRoutes.use("*", requireUser);

/** Checks the token (the app's "Test connection" button). */
appRoutes.get("/me", (c) => {
  const { id, name } = c.get("user");
  return c.json({ id, name });
});

appRoutes.post("/rides", async (c) => {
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

appRoutes.post("/rides/:id/batches", async (c) => {
  const ride = await findRide(c.env.DB, c.req.param("id"));
  if (!ride || ride.userId !== c.get("user").id) return c.json({ error: "ride_not_found" }, 404);
  if (ride.endedAt !== null) return c.json({ error: "ride_ended" }, 409);

  const body = await c.req.json().catch(() => null);
  const points = parseBatchPoints(body);
  if (typeof points === "string") return c.json({ error: "invalid_batch", message: points }, 400);

  const t = Math.min(...points.map((p) => p.t));
  await insertBatch(c.env.DB, ride.id, { t, points }, Date.now());
  return c.body(null, 204);
});

appRoutes.post("/rides/:id/stop", async (c) => {
  const ride = await findRide(c.env.DB, c.req.param("id"));
  if (!ride || ride.userId !== c.get("user").id) return c.json({ error: "ride_not_found" }, 404);

  // Stopping twice is harmless: the first end time is kept.
  const endedAt = ride.endedAt ?? Date.now();
  if (ride.endedAt === null) await endRide(c.env.DB, ride.id, endedAt);
  return c.json({ id: ride.id, endedAt });
});
