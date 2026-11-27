import { env, exports } from "cloudflare:workers";
import { beforeEach, describe, expect, it } from "vitest";
import { sha256Hex } from "../src/crypto";

const ALICE_TOKEN = "alice-token";
const BOB_TOKEN = "bob-token";

async function createUser(name: string, token: string): Promise<void> {
  await env.DB.prepare("INSERT INTO users (name, token_hash, created_at) VALUES (?, ?, ?)")
    .bind(name, await sha256Hex(token), Date.now())
    .run();
}

function call(path: string, init: RequestInit & { token?: string; json?: unknown } = {}): Promise<Response> {
  const headers = new Headers(init.headers);
  if (init.token) headers.set("Authorization", `Bearer ${init.token}`);
  let body = init.body;
  if (init.json !== undefined) {
    headers.set("Content-Type", "application/json");
    body = JSON.stringify(init.json);
  }
  return exports.default.fetch(new Request(`https://livetrack.test${path}`, { ...init, headers, body }));
}

async function startSession(token = ALICE_TOKEN): Promise<{ id: string; shareUrl: string; shareToken: string }> {
  const res = await call("/api/sessions", { method: "POST", token });
  expect(res.status).toBe(201);
  const data = await res.json<{ id: string; shareUrl: string }>();
  return { ...data, shareToken: new URL(data.shareUrl).pathname.split("/").pop()! };
}

function sendBatch(sessionId: string, seq: number, points: unknown[], token = ALICE_TOKEN): Promise<Response> {
  return call(`/api/sessions/${sessionId}/batches`, { method: "POST", token, json: { seq, points } });
}

const point = (ts: number, lat = 45.0, lon = 5.0, acc: number | null = 5) => [ts, lat, lon, acc];

beforeEach(async () => {
  await env.DB.batch(["batches", "sessions", "users"].map((t) => env.DB.prepare(`DELETE FROM ${t}`)));
  await createUser("Alice", ALICE_TOKEN);
  await createUser("Bob", BOB_TOKEN);
});

describe("authentication", () => {
  it("rejects requests without a token", async () => {
    expect((await call("/api/me")).status).toBe(401);
    expect((await call("/api/sessions", { method: "POST" })).status).toBe(401);
  });

  it("rejects an unknown token", async () => {
    expect((await call("/api/me", { token: "nope" })).status).toBe(401);
  });

  it("returns the current user on /api/me", async () => {
    const res = await call("/api/me", { token: ALICE_TOKEN });
    expect(res.status).toBe(200);
    expect(await res.json()).toMatchObject({ name: "Alice" });
  });
});

describe("sessions", () => {
  it("creates a session with a share URL", async () => {
    const before = Date.now();
    const res = await call("/api/sessions", { method: "POST", token: ALICE_TOKEN });
    expect(res.status).toBe(201);
    const data = await res.json<{ id: string; shareUrl: string; startedAt: number }>();
    expect(data.id).toMatch(/^[0-9a-f-]{36}$/);
    expect(data.shareUrl).toMatch(/^https:\/\/livetrack\.test\/s\/[A-Za-z0-9_-]{22}$/);
    expect(data.startedAt).toBeGreaterThanOrEqual(before);
  });

  it("stores batches and serves them on the public view", async () => {
    const s = await startSession();
    expect((await sendBatch(s.id, 0, [point(1000), point(2000)])).status).toBe(204);
    expect((await sendBatch(s.id, 1, [point(3000)])).status).toBe(204);

    const res = await call(`/api/view/${s.shareToken}`);
    expect(res.status).toBe(200);
    const view = await res.json<{ cyclist: string; endedAt: number | null; batches: { seq: number }[] }>();
    expect(view.cyclist).toBe("Alice");
    expect(view.endedAt).toBeNull();
    expect(view.batches.map((b) => b.seq)).toEqual([0, 1]);
    expect(view.batches[0]).toEqual({ seq: 0, points: [point(1000), point(2000)] });
  });

  it("serves only batches after the given seq", async () => {
    const s = await startSession();
    for (const seq of [0, 1, 2]) await sendBatch(s.id, seq, [point(1000 + seq)]);

    const view = await (await call(`/api/view/${s.shareToken}?after=1`)).json<{ batches: { seq: number }[] }>();
    expect(view.batches.map((b) => b.seq)).toEqual([2]);
  });

  it("ignores a batch resent with the same seq", async () => {
    const s = await startSession();
    await sendBatch(s.id, 0, [point(1000)]);
    expect((await sendBatch(s.id, 0, [point(9999)])).status).toBe(204);

    const view = await (await call(`/api/view/${s.shareToken}`)).json<{ batches: unknown[] }>();
    expect(view.batches).toEqual([{ seq: 0, points: [point(1000)] }]);
  });

  it("rejects invalid batches", async () => {
    const s = await startSession();
    const invalid = [
      { seq: -1, points: [point(1000)] },
      { seq: 0, points: [] },
      { seq: 0, points: [[1000, 91, 5, 5]] },
      { seq: 0, points: [[1000, 45, 5]] },
      { seq: 0, points: [["x", 45, 5, null]] },
      "not an object",
    ];
    for (const json of invalid) {
      const res = await call(`/api/sessions/${s.id}/batches`, { method: "POST", token: ALICE_TOKEN, json });
      expect(res.status, JSON.stringify(json)).toBe(400);
    }
    const malformed = await call(`/api/sessions/${s.id}/batches`, {
      method: "POST",
      token: ALICE_TOKEN,
      headers: { "Content-Type": "application/json" },
      body: "{",
    });
    expect(malformed.status).toBe(400);
  });

  it("accepts a null accuracy", async () => {
    const s = await startSession();
    expect((await sendBatch(s.id, 0, [point(1000, 45, 5, null)])).status).toBe(204);
  });

  it("does not let a user write to another user's session", async () => {
    const s = await startSession(ALICE_TOKEN);
    expect((await sendBatch(s.id, 0, [point(1000)], BOB_TOKEN)).status).toBe(404);
    expect((await call(`/api/sessions/${s.id}/stop`, { method: "POST", token: BOB_TOKEN })).status).toBe(404);
  });

  it("returns 404 for an unknown session", async () => {
    expect((await sendBatch("unknown", 0, [point(1000)])).status).toBe(404);
    expect((await call("/api/view/unknown")).status).toBe(404);
  });

  it("stops a session, keeps the first end time and refuses new batches", async () => {
    const s = await startSession();
    await sendBatch(s.id, 0, [point(1000)]);

    const first = await (await call(`/api/sessions/${s.id}/stop`, { method: "POST", token: ALICE_TOKEN })).json<{
      endedAt: number;
    }>();
    const second = await (await call(`/api/sessions/${s.id}/stop`, { method: "POST", token: ALICE_TOKEN })).json<{
      endedAt: number;
    }>();
    expect(second.endedAt).toBe(first.endedAt);

    expect((await sendBatch(s.id, 1, [point(2000)])).status).toBe(409);

    const view = await (await call(`/api/view/${s.shareToken}`)).json<{ endedAt: number; batches: unknown[] }>();
    expect(view.endedAt).toBe(first.endedAt);
    expect(view.batches).toHaveLength(1);
  });
});

describe("tracking page", () => {
  it("serves the tracking page for any share token", async () => {
    const res = await call("/s/some-token");
    expect(res.status).toBe(200);
    expect(res.headers.get("Content-Type")).toContain("text/html");
    expect(await res.text()).toContain("<title>");
  });
});
