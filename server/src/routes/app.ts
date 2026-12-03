// Download page of the app (US18): public, a link to send to a cyclist. The APK it offers, /app/caroule.apk, is a
// static file put in public/app/ by tools/deploy.ts.
import { Hono } from "hono";
import type { AppEnv } from "../models";

export const appRoutes = new Hono<AppEnv>();

appRoutes.get("/", (c) => c.env.ASSETS.fetch(new URL("/app.html", c.req.url)));
