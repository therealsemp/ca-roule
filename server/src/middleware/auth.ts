import { createMiddleware } from "hono/factory";
import { sha256Hex } from "../lib/crypto";
import type { AppEnv } from "../models";
import { findUserByTokenHash } from "../repositories/users";

/** Requires `Authorization: Bearer <token>` with a known API token, and exposes the user as `c.get("user")`. */
export const requireUser = createMiddleware<AppEnv>(async (c, next) => {
  const match = /^Bearer (.+)$/.exec(c.req.header("Authorization") ?? "");
  const user = match?.[1] ? await findUserByTokenHash(c.env.DB, await sha256Hex(match[1])) : null;
  if (!user) return c.json({ error: "unauthorized" }, 401, { "WWW-Authenticate": "Bearer" });
  c.set("user", user);
  await next();
});
