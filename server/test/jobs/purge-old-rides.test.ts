import { env } from "cloudflare:workers";
import { beforeEach, describe, expect, it } from "vitest";
import worker from "../../src/index";
import { purgeOldRides, RETENTION_MS } from "../../src/jobs/purge-old-rides";
import { DAY, HOUR, insertPacket, insertRide, NOW, packetRideIds, resetDatabase, rideIds } from "./rides";

beforeEach(resetDatabase);

describe("automatic purge (US13)", () => {
  it("deletes the rides ended more than 7 days ago, with their packets", async () => {
    await insertRide("old", NOW - RETENTION_MS - DAY, NOW - RETENTION_MS - 1);
    await insertPacket("old", NOW - RETENTION_MS - DAY, NOW - RETENTION_MS - DAY);
    await insertRide("recent", NOW - RETENTION_MS, NOW - RETENTION_MS + HOUR);
    await insertPacket("recent", NOW - RETENTION_MS, NOW - RETENTION_MS);
    await insertRide("live", NOW - HOUR, null);

    expect(await purgeOldRides(env.DB, NOW)).toBe(1);
    expect(await rideIds()).toEqual(["live", "recent"]);
    expect(await packetRideIds()).toEqual(["recent"]);
  });

  it("the tracking link of a deleted ride answers 'not found'", async () => {
    await insertRide("old", NOW - 10 * DAY, NOW - 9 * DAY);
    await purgeOldRides(env.DB, NOW);
    const res = await worker.fetch(new Request("https://caroule.test/api/view/old"), env, {} as ExecutionContext);
    expect(res.status).toBe(404);
  });
});
