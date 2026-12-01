import { env, exports } from "cloudflare:workers";
import { beforeEach, describe, expect, it } from "vitest";
import { sha256Hex } from "../src/lib/crypto";

const ALICE_TOKEN = "alice-token";
const BOB_TOKEN = "bob-token";

async function createUser(firstName: string, ...tokens: string[]): Promise<void> {
  const user = await env.DB.prepare("INSERT INTO user (email, first_name, created_at) VALUES (?, ?, ?) RETURNING id")
    .bind(`${firstName.toLowerCase()}@example.com`, firstName, Date.now())
    .first<{ id: number }>();
  for (const token of tokens) {
    await env.DB.prepare("INSERT INTO token (token_hash, user_id, created_at) VALUES (?, ?, ?)")
      .bind(await sha256Hex(token), user!.id, Date.now())
      .run();
  }
}

function call(path: string, init: RequestInit & { token?: string; json?: unknown } = {}): Promise<Response> {
  const headers = new Headers(init.headers);
  if (init.token) headers.set("Authorization", `Bearer ${init.token}`);
  let body = init.body;
  if (init.json !== undefined) {
    headers.set("Content-Type", "application/json");
    body = JSON.stringify(init.json);
  }
  return exports.default.fetch(new Request(`https://caroule.test${path}`, { ...init, headers, body }));
}

async function startRide(token = ALICE_TOKEN): Promise<{ id: string; shareUrl: string }> {
  const res = await call("/api/rides", { method: "POST", token });
  expect(res.status).toBe(201);
  return res.json();
}

function sendTrackPointPacket(rideId: string, points: unknown[], token = ALICE_TOKEN): Promise<Response> {
  return call(`/api/rides/${rideId}/track-point-packets`, { method: "POST", token, json: { p: points } });
}

const stop = (rideId: string, token = ALICE_TOKEN) => call(`/api/rides/${rideId}/stop`, { method: "POST", token });

interface View {
  cyclist: string;
  startedAt: number;
  endedAt: number | null;
  packets: { t: number; p: unknown[] }[];
}
const view = async (rideId: string, after?: number): Promise<View> =>
  (await call(`/api/view/${rideId}${after === undefined ? "" : `?after=${after}`}`)).json();

const point = (t: number, acc: number | null = 5) => ({ t, lat: 45.0, lon: 5.0, acc });

beforeEach(async () => {
  await env.DB.batch(["track_point_packet", "ride", "token", "user"].map((t) => env.DB.prepare(`DELETE FROM ${t}`)));
  await createUser("Alice", ALICE_TOKEN);
  await createUser("Bob", BOB_TOKEN);
});

describe("authentication", () => {
  it("rejects requests without a token", async () => {
    expect((await call("/api/users/me")).status).toBe(401);
    expect((await call("/api/rides", { method: "POST" })).status).toBe(401);
  });

  it("rejects an unknown token", async () => {
    expect((await call("/api/users/me", { token: "nope" })).status).toBe(401);
  });

  it("returns the current user on /api/users/me", async () => {
    const res = await call("/api/users/me", { token: ALICE_TOKEN });
    expect(res.status).toBe(200);
    expect(await res.json()).toEqual({ id: expect.any(Number), email: "alice@example.com", firstName: "Alice" });
  });

  it("accepts any of the user's tokens", async () => {
    await createUser("Carol", "carol-phone-1", "carol-phone-2");
    for (const token of ["carol-phone-1", "carol-phone-2"]) {
      expect(await (await call("/api/users/me", { token })).json()).toMatchObject({ firstName: "Carol" });
    }
  });
});

describe("rides", () => {
  it("creates a ride whose random id is the share link", async () => {
    const before = Date.now();
    const res = await call("/api/rides", { method: "POST", token: ALICE_TOKEN });
    expect(res.status).toBe(201);
    const data = await res.json<{ id: string; shareUrl: string; startedAt: number }>();
    expect(data.id).toMatch(/^[A-Za-z0-9_-]{22}$/);
    expect(data.shareUrl).toBe(`https://caroule.test/s/${data.id}`);
    expect(data.startedAt).toBeGreaterThanOrEqual(before);
  });

  it("stores packets and serves them on the public view, identified by their first point", async () => {
    const ride = await startRide();
    expect((await sendTrackPointPacket(ride.id, [point(1000), point(2000)])).status).toBe(204);
    expect((await sendTrackPointPacket(ride.id, [point(3000)])).status).toBe(204);

    const v = await view(ride.id);
    expect(v.cyclist).toBe("Alice");
    expect(v.endedAt).toBeNull();
    expect(v.packets).toEqual([
      { t: 1000, p: [point(1000), point(2000)] },
      { t: 3000, p: [point(3000)] },
    ]);
  });

  it("uses the earliest point as packet time, even if points are unordered", async () => {
    const ride = await startRide();
    await sendTrackPointPacket(ride.id, [point(2000), point(1000)]);
    expect((await view(ride.id)).packets.map((p) => p.t)).toEqual([1000]);
  });

  it("serves only packets after the given time", async () => {
    const ride = await startRide();
    for (const t of [1000, 2000, 3000]) await sendTrackPointPacket(ride.id, [point(t)]);
    expect((await view(ride.id, 2000)).packets.map((p) => p.t)).toEqual([3000]);
  });

  it("ignores a packet resent with the same first point", async () => {
    const ride = await startRide();
    await sendTrackPointPacket(ride.id, [point(1000)]);
    expect((await sendTrackPointPacket(ride.id, [point(1000), point(1500)])).status).toBe(204);
    expect((await view(ride.id)).packets).toEqual([{ t: 1000, p: [point(1000)] }]);
  });

  it("accepts a missing or null accuracy, and drops unknown fields", async () => {
    const ride = await startRide();
    await sendTrackPointPacket(ride.id, [{ t: 1000, lat: 45, lon: 5 }, { t: 2000, lat: 45, lon: 5, acc: null, extra: "x" }]);
    expect((await view(ride.id)).packets[0]!.p).toEqual([
      { t: 1000, lat: 45, lon: 5, acc: null },
      { t: 2000, lat: 45, lon: 5, acc: null },
    ]);
  });

  it("rejects invalid packets", async () => {
    const ride = await startRide();
    const invalid = [
      { p: [] },
      { p: [{ t: 1000, lat: 91, lon: 5 }] },
      { p: [{ t: 1000, lat: 45 }] },
      { p: [{ t: "x", lat: 45, lon: 5 }] },
      { p: [{ t: 1000, lat: 45, lon: 5, acc: -1 }] },
      { p: [[1000, 45, 5, 5]] },
      { points: [{ t: 1000, lat: 45, lon: 5 }] },
      "not an object",
    ];
    for (const json of invalid) {
      const res = await call(`/api/rides/${ride.id}/track-point-packets`, { method: "POST", token: ALICE_TOKEN, json });
      expect(res.status, JSON.stringify(json)).toBe(400);
    }
    const malformed = await call(`/api/rides/${ride.id}/track-point-packets`, {
      method: "POST",
      token: ALICE_TOKEN,
      headers: { "Content-Type": "application/json" },
      body: "{",
    });
    expect(malformed.status).toBe(400);
  });

  it("does not let a user write to another user's ride", async () => {
    const ride = await startRide(ALICE_TOKEN);
    expect((await sendTrackPointPacket(ride.id, [point(1000)], BOB_TOKEN)).status).toBe(404);
    expect((await stop(ride.id, BOB_TOKEN)).status).toBe(404);
  });

  it("returns 404 for an unknown ride", async () => {
    expect((await sendTrackPointPacket("unknown", [point(1000)])).status).toBe(404);
    expect((await call("/api/view/unknown")).status).toBe(404);
  });

  it("stops a ride, keeps the first end time and refuses new packets", async () => {
    const ride = await startRide();
    await sendTrackPointPacket(ride.id, [point(1000)]);

    const first = await (await stop(ride.id)).json<{ endedAt: number }>();
    const second = await (await stop(ride.id)).json<{ endedAt: number }>();
    expect(second.endedAt).toBe(first.endedAt);

    expect((await sendTrackPointPacket(ride.id, [point(2000)])).status).toBe(409);

    const v = await view(ride.id);
    expect(v.endedAt).toBe(first.endedAt);
    expect(v.packets).toHaveLength(1);
  });
});

describe("tracking page", () => {
  it("serves the tracking page for any ride id", async () => {
    const res = await call("/s/some-ride");
    expect(res.status).toBe(200);
    expect(res.headers.get("Content-Type")).toContain("text/html");
    expect(await res.text()).toContain("<title>");
  });
});
