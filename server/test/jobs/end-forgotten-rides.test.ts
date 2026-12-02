import { env } from "cloudflare:workers";
import { beforeEach, describe, expect, it } from "vitest";
import { endForgottenRides, MAX_RIDE_DURATION_MS } from "../../src/jobs/end-forgotten-rides";
import { endedAt, HOUR, insertPacket, insertRide, NOW, resetDatabase } from "./rides";

beforeEach(resetDatabase);

describe("forgotten rides (US10)", () => {
  it("ends a ride still open 12 h after its start, at the time of its last packet", async () => {
    await insertRide("forgotten", NOW - MAX_RIDE_DURATION_MS - HOUR, null);
    await insertPacket("forgotten", NOW - 13 * HOUR, NOW - 13 * HOUR + 1000);
    await insertPacket("forgotten", NOW - 2 * HOUR, NOW - 2 * HOUR + 1000);

    expect(await endForgottenRides(env.DB, NOW)).toBe(1);
    expect(await endedAt("forgotten")).toBe(NOW - 2 * HOUR + 1000);
  });

  it("ends a forgotten ride without any packet at its start time", async () => {
    await insertRide("empty", NOW - 20 * HOUR, null);
    await endForgottenRides(env.DB, NOW);
    expect(await endedAt("empty")).toBe(NOW - 20 * HOUR);
  });

  it("leaves alone a ride started less than 12 h ago, and the rides already ended", async () => {
    await insertRide("long", NOW - MAX_RIDE_DURATION_MS + HOUR, null);
    await insertRide("stopped", NOW - 20 * HOUR, NOW - 15 * HOUR);

    expect(await endForgottenRides(env.DB, NOW)).toBe(0);
    expect(await endedAt("long")).toBeNull();
    expect(await endedAt("stopped")).toBe(NOW - 15 * HOUR);
  });
});
