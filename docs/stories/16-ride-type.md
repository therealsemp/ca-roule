# US16 — Ride type (later)

**Role:** Cyclist

**Status:** not started.

As a cyclist, I want to choose the type of my ride (cycling only at first), so that tracking uses settings that suit it.

**Priority:** later, after the core stories.

## Ideas to explore

- A ride type sets the tracking parameters, instead of raw settings in the configuration screen. Watches work
  this way (Garmin activity profiles, some of which use a battery-saving GPS mode).
- Start with a single type, "Cycling", with today's values: one position every 2 s, packets sent every 30 s.
- When this story starts, revisit these values and decide whether they should be configurable:
  - measurement interval (e.g. 1, 2, 5, 10 s): quality of the track; 1 s is the usual standard (GPS chips,
    Garmin "every second" recording, Strava);
  - send interval (e.g. 30 s, 1 min, 5 min): freshness of the position seen by the follower, which is the main
    purpose of the app; a long interval saves a little battery and data but shows an old position;
  - the tracking page refresh (30 s) must stay consistent with the send interval.
- Possible later types: walking/hiking (fewer points), battery saving.
- Should the type be sent to the server and shown on the tracking page?
