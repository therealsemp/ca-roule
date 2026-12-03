// Users API used by the Android app, authenticated with the user's API token.
import { Hono } from "hono";
import { requireUser } from "../middleware/auth";
import type { AppEnv } from "../models";

export const userRoutes = new Hono<AppEnv>();

userRoutes.use("*", requireUser);

/** The current user. Used by the app at launch to check its token and refresh the first name. */
userRoutes.get("/me", (c) => c.json(c.get("user")));
