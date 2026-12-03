# Ça roule — Open Questions

Questions set aside while building the first simple version of the server. To be decided one by one.

## Scope and documentation

- [ ] Stories and specifications are up to date (statuses in `docs/stories/README.md`). The description,
  architecture and technical choices still describe e-mail at start (US6 and US7, dropped: the link
  is shared from the app), the 300 m masking at both ends of the track, Room and Retrofit/Ktor (the app uses
  files and OkHttp), and "points every 2 to 5 s".
- [ ] Should a ride be pausable, or is stop detection enough?
- [ ] Forgotten ride (US10): are 2 h without a point ("interrompu") and 12 h after the start (ended by the server)
  the right delays? To tune on real rides.
- [ ] Retention after the end (US13): are 7 days enough?

## API

- [ ] Ride start time is the server time at creation; the page shows the first point's time as "Start". Is that the right choice?
- [ ] Can a cyclist have several rides in progress at the same time? Currently yes (starting a new one does not stop the previous one).
- [ ] Packets are accepted with any timestamps (past, future, outside the ride); no check that they are consistent.
- [ ] No rate limiting and no request size limit other than 1000 points per packet.
- [ ] Error format is `{"error": "<code>", "message"?: "…"}`: good enough for the app?

## Tracking page

- [ ] Average speed is over total time (including stops). Add the moving average?
- [ ] Accuracy threshold (> 30 m) to tune on real rides.
- [ ] Aberrant GPS jumps (a point far off, then back): no filter for now, handle it if real rides show some.
- [ ] Leaflet is loaded from unpkg.com and the Manrope font from Google Fonts. Self-host them?
- [ ] The map follows the cyclist on each refresh, even if the follower has moved/zoomed the map.

## Admin and operations

- [ ] Admin script uses `wrangler d1 execute`; deleting a user is not supported.
- [ ] Deployment: the map uses Stadia Maps "OSM Bright" tiles, free and keyless on localhost only; before deploying, create a free Stadia Maps account and authorise the site's domain (`setup/stadia-maps.md`).
- [ ] No CI yet.
- [ ] Old rides and packets are never deleted (purge story to come).

## Android app

- [ ] Offline queue uses one JSON file per packet instead of Room (simpler, no annotation processing). Keep it?
- [ ] Token is encrypted with an Android Keystore key instead of EncryptedSharedPreferences (deprecated). Update the technical choices doc.
- [ ] Stop without network: the remaining points are lost and the ride stays open on the server. Retry the stop later?
- [ ] If the app is killed and Android does not restart the service, the ride stays open on the server; starting a new ride creates a new one without closing the old one.
- [ ] After the process is killed, the service restarts itself (START_STICKY); Android 14+ may refuse to restart a location service from the background. To check on a real phone.
- [ ] Battery optimisation / Doze may delay uploads with the screen off. Ask to exempt the app from battery optimisation? To check on a real 5-hour ride (US2).
- [ ] GPS: one point every 2 s, high accuracy. Battery impact over a long ride?
- [ ] The ride screen uses 25 to 45 % of a CPU core on the emulator while it is shown (the pulsing ring is an
  endless animation, redrawn at every frame), and 0 % with the screen off or the app in the background. Matters
  only if the screen stays on during a ride (phone on the handlebar): then make the animation sparser (a pulse
  every few seconds).
- [ ] The ride cannot be cancelled while it is starting (button hidden until the server answers).
- [ ] The app is in French only (like the tracking page). An English version would only need `values-en/strings.xml`.
- [ ] Distance, duration and speed shown in the app restart from zero if Android restarts the app during a ride (the server still has every point).
- [ ] minSdk 29 (Android 10): fine for both phones?
- [ ] The app is distributed from the website (US18). Alternative: Play Store closed testing (up to 100 invited
  testers, automatic updates, no warning; one-time 25 $ fee).
- [ ] Updates (US19): a minimum app version required by the server ("Mise à jour requise"), if an API change
  ever breaks older apps; a changelog shown with the update; offering the update more visibly after a ride if
  the discreet line on the home screen goes unnoticed.
- [ ] Google developer verification: Android is rolling out a requirement that apps installed outside the store
  come from a verified developer (wider rollout announced for 2027; a free "limited distribution" account exists
  for small groups). To follow: it may add a step to the install from the website (US18).
- [ ] Testing against a local server from the phone is awkward with WSL: deploy the Worker to Cloudflare first?
