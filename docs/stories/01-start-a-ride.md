# US1 — Start a ride

**Role:** Cyclist

**Status:** done.

As a cyclist, I want to start a ride with a single button so that my loved ones can follow me.

## Acceptance criteria

- The server creates the ride and returns its id and its share link.
- GPS tracking starts and a persistent notification shows it. Without a GPS fix (e.g. indoors), the ride starts
  anyway and waits for the first position; the tracking page shows "En attente de la première position…".
- The app asks for the location and notification permissions if needed; without the location, it explains why
  and starts nothing.
- If the server cannot be reached at start, no ride is started and the app says so; the cyclist tries again. A ride
  is not started offline: without network there is no link to share anyway. A
  refused token is shown as such, with a button to sign in again (US14).
