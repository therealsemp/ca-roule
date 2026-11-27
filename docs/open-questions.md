# LiveTrack Bike — Open Questions

Questions set aside while building the first simple version of the server. To be decided one by one.

## Scope and documentation

- [ ] The docs (description, architecture, technical choices, US7, US10, US13, roadmap) still describe e-mail at start, the cron, forgotten sessions, automatic purge and the 300 m masking, which are not built. Notification will be sent by the Android app (SMS). Update the docs story by story.
- [ ] US6 (recipients per cyclist): still needed now that the notification is sent by the app? The `recipients` column was not created.
- [ ] Roadmap stages no longer match what was built (profiles and tokens are already done).

## API

- [ ] Session start time is the server time at creation; the page shows the first point's time as "Start". Is that the right choice?
- [ ] Can a cyclist have several sessions in progress at the same time? Currently yes (starting a new one does not stop the previous one).
- [ ] Batches are accepted with any timestamps (past, future, outside the session); no check that they are consistent.
- [ ] No rate limiting and no request size limit other than 1000 points per batch.
- [ ] Error format is `{"error": "<code>", "message"?: "…"}`: good enough for the app?

## Tracking page

- [ ] Page language: currently English ("Ride finished", "No news since…"). Should it be French for followers?
- [ ] Average speed is over total time (including stops). Add the moving average?
- [ ] Filtering thresholds (accuracy > 30 m, jumps > 80 km/h) to tune on real rides.
- [ ] Leaflet is loaded from unpkg.com; OpenStreetMap tiles are used directly (their usage policy allows light use). Self-host Leaflet?
- [ ] The map follows the cyclist on each refresh, even if the follower has moved/zoomed the map.
- [ ] No favicon or page title with the cyclist's name.

## Admin and operations

- [ ] Admin script uses `wrangler d1 execute`; deleting a user is not supported.
- [ ] Deployment: the D1 `database_id` in `wrangler.jsonc` is a placeholder; create the remote database and fill it in before the first deploy.
- [ ] No CI yet.
- [ ] Old sessions and batches are never deleted (purge story to come).
