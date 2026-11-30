# Ça roule — Open Questions

Questions set aside while building the first simple version of the server. To be decided one by one.

## Scope and documentation

- [ ] The docs (description, architecture, technical choices, US7, US10, US13, roadmap) still describe e-mail at start, the cron, forgotten rides, automatic purge and the 300 m masking, which are not built. Notification will be sent by the Android app (SMS). Update the docs story by story.
- [ ] US6 (recipients per cyclist): still needed now that the notification is sent by the app? The `recipients` column was not created.
- [ ] Roadmap stages no longer match what was built (profiles and tokens are already done).

## API

- [ ] Ride start time is the server time at creation; the page shows the first point's time as "Start". Is that the right choice?
- [ ] Can a cyclist have several rides in progress at the same time? Currently yes (starting a new one does not stop the previous one).
- [ ] Batches are accepted with any timestamps (past, future, outside the ride); no check that they are consistent.
- [ ] No rate limiting and no request size limit other than 1000 points per batch.
- [ ] Error format is `{"error": "<code>", "message"?: "…"}`: good enough for the app?

## Tracking page

- [ ] Average speed is over total time (including stops). Add the moving average?
- [ ] Filtering thresholds (accuracy > 30 m, jumps > 80 km/h) to tune on real rides.
- [ ] Leaflet is loaded from unpkg.com and the Manrope font from Google Fonts. Self-host them?
- [ ] The map follows the cyclist on each refresh, even if the follower has moved/zoomed the map.

## Admin and operations

- [ ] Admin script uses `wrangler d1 execute`; deleting a user is not supported.
- [ ] Deployment: the map uses Stadia Maps "OSM Bright" tiles, free and keyless on localhost only; before deploying, create a free Stadia Maps account and authorise the site's domain.
- [ ] Deployment: the D1 `database_id` in `wrangler.jsonc` is a placeholder; create the remote database and fill it in before the first deploy.
- [ ] No CI yet.
- [ ] Old rides and batches are never deleted (purge story to come).
