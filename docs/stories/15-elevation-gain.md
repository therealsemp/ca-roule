# US15 — Elevation gain (epic, much later)

**Role:** Follower

**Status:** not started.

As a follower, I want to see the elevation gain of the ride, to know how hard it is.

**Priority:** epic for the very end, after all the other stories.

## Ideas to explore

- Add an optional altitude field to `TrackPoint` (e.g. `alt`, in metres); the object format allows it without breaking older clients.
- Phone GPS altitude is noisy: smoothing or a threshold is needed, otherwise the gain is heavily overestimated. The barometer of some phones, or a digital elevation model on the server, may give better results.
- Display the positive elevation gain (D+) next to the distance on the tracking page.
- Conflicts with "Out of scope: sports analysis (elevation…)" in the project description: update it when this epic starts.
