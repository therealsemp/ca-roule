import { Hono } from "hono";
import type { AppEnv } from "./models";
import { rideRoutes } from "./routes/rides";
import { trackingRoutes } from "./routes/tracking";
import { userRoutes } from "./routes/users";

const app = new Hono<AppEnv>();

app.onError((err, c) => {
  console.error(err);
  return c.json({ error: "internal_error" }, 500);
});

app.route("/", trackingRoutes);
app.route("/api/users", userRoutes);
app.route("/api/rides", rideRoutes);

export default app;
