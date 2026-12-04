import { env, exports } from "cloudflare:workers";
import { sign } from "hono/jwt";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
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
  type: string;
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

describe("sign in with Google", () => {
  const rsaKeyPair = () =>
    crypto.subtle.generateKey(
      { name: "RSASSA-PKCS1-v1_5", modulusLength: 2048, publicExponent: new Uint8Array([1, 0, 1]), hash: "SHA-256" },
      true,
      ["sign", "verify"],
    ) as Promise<CryptoKeyPair>;

  const jwk = async (key: CryptoKey) =>
    ({ ...((await crypto.subtle.exportKey("jwk", key)) as JsonWebKey), kid: "google-key", alg: "RS256" }) as const;

  // A key pair standing for Google's: the server fetches the public key from Google's JWKS URL, mocked here.
  let privateJwk: JsonWebKey & { kid: string; alg: "RS256" };

  beforeEach(async () => {
    const keyPair = await rsaKeyPair();
    privateJwk = await jwk(keyPair.privateKey);
    const publicJwk = await jwk(keyPair.publicKey);
    const realFetch = globalThis.fetch;
    vi.spyOn(globalThis, "fetch").mockImplementation((input, init) =>
      String(input instanceof Request ? input.url : input) === "https://www.googleapis.com/oauth2/v3/certs"
        ? Promise.resolve(Response.json({ keys: [publicJwk] }))
        : realFetch(input, init),
    );
  });

  afterEach(() => vi.restoreAllMocks());

  /** A Google ID token for [email], valid unless [claims] override it. */
  function googleIdToken(email: string, claims: Record<string, unknown> = {}): Promise<string> {
    const now = Math.floor(Date.now() / 1000);
    return sign(
      { iss: "https://accounts.google.com", aud: env.GOOGLE_CLIENT_ID, sub: "123", email, email_verified: true, iat: now, exp: now + 3600, ...claims },
      privateJwk,
    );
  }

  const signIn = async (googleIdToken: unknown) => call("/api/auth/google", { method: "POST", json: { googleIdToken } });

  it("gives a new API token to a declared user, which then works", async () => {
    const res = await signIn(await googleIdToken("Alice@Example.com"));
    expect(res.status).toBe(201);
    const body = await res.json<{ token: string; user: unknown }>();
    expect(body).toEqual({
      token: expect.stringMatching(/^[\w-]{43}$/),
      user: { id: expect.any(Number), email: "alice@example.com", firstName: "Alice" },
    });

    expect((await call("/api/users/me", { token: body.token })).status).toBe(200);
    // The previous tokens of the user still work: one per phone.
    expect((await call("/api/users/me", { token: ALICE_TOKEN })).status).toBe(200);
    const stored = await env.DB.prepare("SELECT created_at FROM token WHERE token_hash = ?").bind(await sha256Hex(body.token)).first();
    expect(stored).toEqual({ created_at: expect.any(Number) });
  });

  it("refuses an e-mail address not declared by the admin", async () => {
    const res = await signIn(await googleIdToken("carol@example.com"));
    expect(res.status).toBe(403);
    expect(await res.json()).toEqual({ error: "unknown_email" });
  });

  it("refuses a token that is not a valid Google ID token for this app", async () => {
    const now = Math.floor(Date.now() / 1000);
    for (const idToken of [
      "not-a-jwt",
      await googleIdToken("alice@example.com", { aud: "another-app.apps.googleusercontent.com" }),
      await googleIdToken("alice@example.com", { iss: "https://evil.example.com" }),
      await googleIdToken("alice@example.com", { exp: now - 60 }),
      await googleIdToken("alice@example.com", { email_verified: false }),
    ]) {
      const res = await signIn(idToken);
      expect(res.status).toBe(401);
      expect(await res.json()).toEqual({ error: "invalid_google_id_token" });
    }
  });

  it("refuses a token signed by another key", async () => {
    privateJwk = await jwk((await rsaKeyPair()).privateKey);
    expect((await signIn(await googleIdToken("alice@example.com"))).status).toBe(401);
  });

  it("requires a googleIdToken", async () => {
    for (const googleIdToken of [undefined, "", 42]) {
      const res = await signIn(googleIdToken);
      expect(res.status).toBe(400);
      expect(await res.json()).toEqual({ error: "invalid_request", message: "googleIdToken is required" });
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

  it("stores the ride type sent at start and returns it on the public view", async () => {
    const res = await call("/api/rides", { method: "POST", token: ALICE_TOKEN, json: { type: "running" } });
    expect(res.status).toBe(201);
    const ride = await res.json<{ id: string }>();
    expect((await view(ride.id)).type).toBe("running");
  });

  it("starts a bike ride when no type is sent (apps released before US16)", async () => {
    const ride = await startRide();
    expect((await view(ride.id)).type).toBe("cycling");
  });

  it("refuses an unknown ride type", async () => {
    const res = await call("/api/rides", { method: "POST", token: ALICE_TOKEN, json: { type: "swimming" } });
    expect(res.status).toBe(400);
    expect(await res.json()).toEqual({ error: "invalid_ride_type" });
  });

  it("stores packets and serves them on the public view, identified by their first point", async () => {
    const ride = await startRide();
    expect((await sendTrackPointPacket(ride.id, [point(1000), point(2000)])).status).toBe(204);
    expect((await sendTrackPointPacket(ride.id, [point(3000)])).status).toBe(204);

    const v = await view(ride.id);
    expect(v.cyclist).toBe("Alice");
    expect(v.type).toBe("cycling");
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

  it("keeps the altitude when given, and accepts a missing or null one (US15)", async () => {
    const ride = await startRide();
    await sendTrackPointPacket(ride.id, [
      { t: 1000, lat: 45, lon: 5, acc: 4, alt: 212.5 },
      { t: 2000, lat: 45, lon: 5, acc: 4, alt: -3 },
      { t: 3000, lat: 45, lon: 5, acc: 4, alt: null },
    ]);
    expect((await view(ride.id)).packets[0]!.p).toEqual([
      { t: 1000, lat: 45, lon: 5, acc: 4, alt: 212.5 },
      { t: 2000, lat: 45, lon: 5, acc: 4, alt: -3 },
      { t: 3000, lat: 45, lon: 5, acc: 4 },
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
      { p: [{ t: 1000, lat: 45, lon: 5, alt: "212" }] },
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

describe("app download page", () => {
  it("serves the download page with the link to the APK", async () => {
    const res = await call("/app");
    expect(res.status).toBe(200);
    expect(res.headers.get("Content-Type")).toContain("text/html");
    const page = await res.text();
    expect(page).toContain('href="/app/caroule.apk"');
    // Android blocks the SMS permission of an app installed outside the store until it is allowed by hand (US20).
    expect(page).toContain("Autoriser les paramètres restreints");
  });
});
