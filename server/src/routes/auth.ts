// Sign-in of the app (US14): gives an API token. No API token needed, the Google ID token is the proof.
import { Hono } from "hono";
import { verifyWithJwks } from "hono/jwt";
import { randomToken, sha256Hex } from "../lib/crypto";
import type { AppEnv } from "../models";
import { insertToken } from "../repositories/token";
import { findUserByEmail } from "../repositories/user";

export const authRoutes = new Hono<AppEnv>();

/** Exchanges a Google ID token for a new API token, if its e-mail belongs to a user declared by the admin. */
authRoutes.post("/google", async (c) => {
  const googleIdToken = await readGoogleIdToken(c.req.raw);
  if (!googleIdToken) return c.json({ error: "invalid_request", message: "googleIdToken is required" }, 400);

  const email = await verifyGoogleIdToken(googleIdToken, c.env.GOOGLE_CLIENT_ID);
  if (!email) return c.json({ error: "invalid_google_id_token" }, 401);

  const user = await findUserByEmail(c.env.DB, email);
  if (!user) return c.json({ error: "unknown_email" }, 403);

  const token = randomToken(32);
  await insertToken(c.env.DB, await sha256Hex(token), user.id, Date.now());
  return c.json({ token, user }, 201);
});

/** The `googleIdToken` of the body `{"googleIdToken": "…"}`, or null if the body is not that. */
async function readGoogleIdToken(request: Request): Promise<string | null> {
  const body: unknown = await request.json().catch(() => null);
  if (typeof body !== "object" || body === null || !("googleIdToken" in body)) return null;
  const { googleIdToken } = body;
  return typeof googleIdToken === "string" && googleIdToken.length > 0 ? googleIdToken : null;
}

/** Google's public keys, which sign its ID tokens. They rotate: fetched at each sign-in, which is rare. */
const GOOGLE_JWKS_URI = "https://www.googleapis.com/oauth2/v3/certs";

/**
 * Checks a Google ID token ("Sign in with Google") meant for `clientId` (the Web client of the Google Cloud
 * project): signature with Google's public keys, issuer, audience and expiry. Returns the verified e-mail address,
 * lower-cased, or null if the token is not valid.
 */
async function verifyGoogleIdToken(idToken: string, clientId: string): Promise<string | null> {
  try {
    const payload = await verifyWithJwks(idToken, {
      jwks_uri: GOOGLE_JWKS_URI,
      allowedAlgorithms: ["RS256"],
      verification: { iss: /^(https:\/\/)?accounts\.google\.com$/, aud: clientId },
    });
    if (payload.email_verified !== true || typeof payload.email !== "string") return null;
    return payload.email.toLowerCase();
  } catch (e) {
    console.warn("Google ID token refused:", e instanceof Error ? e.message : e);
    return null;
  }
}
