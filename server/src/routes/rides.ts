// Rides API used by the Android app, authenticated with the user's API token.
import { Hono } from "hono";
import { randomToken } from "../lib/crypto";
import { requireUser } from "../middleware/auth";
import { RIDE_TYPES, type AppEnv, type Ride, type RideType, type TrackPoint, type TrackPointPacket } from "../models";
import { insertTrackPointPacket } from "../repositories/track-point-packet";
import { endRide, findRide, insertRide } from "../repositories/ride";

export const rideRoutes = new Hono<AppEnv>();

rideRoutes.use("*", requireUser);

rideRoutes.post("/", async (c) => {
  const type = toRideType(await c.req.json().catch(() => null));
  if (type === null) return c.json({ error: "invalid_ride_type" }, 400);

  const ride: Ride = {
    id: randomToken(16),
    userId: c.get("user").id,
    type,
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

  const packet = toTrackPointPacket(await c.req.json().catch(() => null));
  if (typeof packet === "string") return c.json({ error: "invalid_track_point_packet", message: packet }, 400);

  await insertTrackPointPacket(c.env.DB, ride.id, packet, Date.now());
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

// --- JSON received by these routes -> domain model ------------------------------------------

/**
 * Reads the type from the body of `POST /` (`{type}`, docs/api.md). No body, or no type, is a bike ride: the apps
 * released before US16 send none. Returns null if the type is unknown.
 */
function toRideType(body: unknown): RideType | null {
  const type = typeof body === "object" && body !== null ? (body as Record<string, unknown>).type : undefined;
  if (type === undefined) return "cycling";
  return RIDE_TYPES.find((known) => known === type) ?? null;
}

const MAX_POINTS_PER_TRACK_POINT_PACKET = 1000;

/**
 * Converts the body of `POST /:id/track-point-packets` (`{p: [{t, lat, lon, acc, alt}, …]}`, docs/api.md) into a
 * packet, identified by the time of its earliest point. Returns an error message if the body is invalid.
 */
function toTrackPointPacket(body: unknown): TrackPointPacket | string {
  if (typeof body !== "object" || body === null) return "body must be a JSON object";
  const { p } = body as Record<string, unknown>;

  if (!Array.isArray(p) || p.length === 0) return "p must be a non-empty array";
  if (p.length > MAX_POINTS_PER_TRACK_POINT_PACKET) return `p must contain at most ${MAX_POINTS_PER_TRACK_POINT_PACKET} items`;

  const points: TrackPoint[] = [];
  for (const [i, item] of p.entries()) {
    const point = toTrackPoint(item);
    if (!point) return `p[${i}] must be {t, lat, lon, acc} with valid values`;
    points.push(point);
  }
  return { t: Math.min(...points.map((point) => point.t)), points };
}

/** Keeps only the known fields, so unexpected data is never stored. */
function toTrackPoint(item: unknown): TrackPoint | null {
  if (typeof item !== "object" || item === null) return null;
  const { t, lat, lon, acc = null, alt = null } = item as Record<string, unknown>;
  const valid =
    Number.isSafeInteger(t) &&
    (t as number) > 0 &&
    isFiniteNumber(lat) &&
    lat >= -90 &&
    lat <= 90 &&
    isFiniteNumber(lon) &&
    lon >= -180 &&
    lon <= 180 &&
    (acc === null || (isFiniteNumber(acc) && acc >= 0)) &&
    (alt === null || isFiniteNumber(alt));
  if (!valid) return null;
  const point: TrackPoint = { t: t as number, lat: lat as number, lon: lon as number, acc: acc as number | null };
  // Stored only when measured: most points of a phone without a barometer would otherwise carry "alt":null.
  if (alt !== null) point.alt = alt as number;
  return point;
}

function isFiniteNumber(v: unknown): v is number {
  return typeof v === "number" && Number.isFinite(v);
}
