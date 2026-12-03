import { Hono } from "hono";
import { endForgottenRides } from "./jobs/end-forgotten-rides";
import { purgeOldRides } from "./jobs/purge-old-rides";
import type { AppEnv } from "./models";
import { appRoutes } from "./routes/app";
import { authRoutes } from "./routes/auth";
import { rideRoutes } from "./routes/rides";
import { trackingRoutes } from "./routes/tracking";
import { userRoutes } from "./routes/users";

const app = new Hono<AppEnv>();

app.onError((err, c) => {
  console.error(err);
  return c.json({ error: "internal_error" }, 500);
});

app.route("/", trackingRoutes);
app.route("/app", appRoutes);
app.route("/api/auth", authRoutes);
app.route("/api/users", userRoutes);
app.route("/api/rides", rideRoutes);

export default {
  fetch: app.fetch,
  // Called by the Cron Trigger of wrangler.jsonc ("triggers.crons"), twice a day. The name `scheduled` is imposed
  // by the Workers runtime, as `fetch` is for HTTP requests; the cron cannot name a function itself. A few queries
  // per run, far within the D1 free tier.
  async scheduled(controller, env) {
    const now = controller.scheduledTime;
    const ended = await endForgottenRides(env.DB, now);
    const deleted = await purgeOldRides(env.DB, now);
    console.log(`Scheduled jobs: ${ended} forgotten ride(s) ended, ${deleted} old ride(s) deleted`);
  },
} satisfies ExportedHandler<Env>;
