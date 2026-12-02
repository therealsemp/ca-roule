import { env } from "cloudflare:workers";
import { beforeEach, expect, it } from "vitest";
import worker from "../src/index";
import { DAY, HOUR, insertRide, NOW, resetDatabase, rideIds, endedAt } from "./jobs/rides";

beforeEach(resetDatabase);

it("the Cron Trigger runs every job", async () => {
  await insertRide("forgotten", NOW - 20 * HOUR, null);
  await insertRide("old", NOW - 10 * DAY, NOW - 9 * DAY);

  await worker.scheduled({ scheduledTime: NOW, cron: "0 3,15 * * *", noRetry() {} } as ScheduledController, env);

  expect(await endedAt("forgotten")).toBe(NOW - 20 * HOUR);
  expect(await rideIds()).toEqual(["forgotten"]);
});
