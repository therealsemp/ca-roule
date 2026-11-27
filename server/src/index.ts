import { Hono } from "hono";
import { randomToken, sha256Hex } from "./crypto";
import {
  endSession,
  findSession,
  findSessionByShareToken,
  findUserByTokenHash,
  insertBatch,
  insertSession,
  listBatchesAfter,
  type User,
} from "./db";
import { parseBatch } from "./validation";

type AppEnv = { Bindings: Env; Variables: { user: User } };

const app = new Hono<AppEnv>();

app.onError((err, c) => {
  console.error(err);
  return c.json({ error: "internal_error" }, 500);
});

// ---------------------------------------------------------------------------
// Public tracking: authenticated by the share token in the URL.
// Registered before the app API so that its bearer auth does not apply here.
// ---------------------------------------------------------------------------

app.get("/api/view/:shareToken", async (c) => {
  const session = await findSessionByShareToken(c.env.DB, c.req.param("shareToken"));
  if (!session) return c.json({ error: "session_not_found" }, 404);

  const after = Number(c.req.query("after") ?? -1);
  const afterSeq = Number.isSafeInteger(after) ? after : -1;
  const batches = await listBatchesAfter(c.env.DB, session.id, afterSeq);

  return c.json({
    cyclist: session.user_name,
    startedAt: session.started_at,
    endedAt: session.ended_at,
    batches,
  });
});

// ---------------------------------------------------------------------------
// App API: authenticated with the user's personal token.
// ---------------------------------------------------------------------------

const api = new Hono<AppEnv>();

api.use("*", async (c, next) => {
  const match = /^Bearer (.+)$/.exec(c.req.header("Authorization") ?? "");
  const user = match?.[1] ? await findUserByTokenHash(c.env.DB, await sha256Hex(match[1])) : null;
  if (!user) return c.json({ error: "unauthorized" }, 401, { "WWW-Authenticate": "Bearer" });
  c.set("user", user);
  await next();
});

api.get("/me", (c) => {
  const { id, name } = c.get("user");
  return c.json({ id, name });
});

api.post("/sessions", async (c) => {
  const session = {
    id: crypto.randomUUID(),
    user_id: c.get("user").id,
    share_token: randomToken(16),
    started_at: Date.now(),
    ended_at: null,
  };
  await insertSession(c.env.DB, session);
  const shareUrl = new URL(`/s/${session.share_token}`, c.req.url).toString();
  return c.json({ id: session.id, shareUrl, startedAt: session.started_at }, 201);
});

api.post("/sessions/:id/batches", async (c) => {
  const session = await findSession(c.env.DB, c.req.param("id"));
  if (!session || session.user_id !== c.get("user").id) return c.json({ error: "session_not_found" }, 404);
  if (session.ended_at !== null) return c.json({ error: "session_ended" }, 409);

  const body = await c.req.json().catch(() => null);
  const batch = parseBatch(body);
  if (typeof batch === "string") return c.json({ error: "invalid_batch", message: batch }, 400);

  await insertBatch(c.env.DB, session.id, batch, Date.now());
  return c.body(null, 204);
});

api.post("/sessions/:id/stop", async (c) => {
  const session = await findSession(c.env.DB, c.req.param("id"));
  if (!session || session.user_id !== c.get("user").id) return c.json({ error: "session_not_found" }, 404);

  // Stopping twice is harmless: the first end time is kept.
  const endedAt = session.ended_at ?? Date.now();
  if (session.ended_at === null) await endSession(c.env.DB, session.id, endedAt);
  return c.json({ id: session.id, endedAt });
});

app.route("/api", api);

app.get("/s/:shareToken", (c) => c.env.ASSETS.fetch(new URL("/track.html", c.req.url)));

export default app;
