import { Hono } from "hono";
import type { AppEnv } from "./models";
import { appRoutes } from "./routes/app";
import { viewRoutes } from "./routes/view";

const app = new Hono<AppEnv>();

app.onError((err, c) => {
  console.error(err);
  return c.json({ error: "internal_error" }, 500);
});

// Public routes first: the app routes' auth middleware applies to everything under /api.
app.route("/", viewRoutes);
app.route("/api", appRoutes);

export default app;
