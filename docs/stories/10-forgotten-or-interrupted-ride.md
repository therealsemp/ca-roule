# US10 — Forgotten or interrupted ride

**Role:** Cyclist

**Status:** done.

As a cyclist, if I forget to stop the ride or if my phone shuts down, I want it to close on its own, without making people think I am back home.

## Acceptance criteria

- Interrupted (phone off or out of network): after 2 hours without any point, the tracking page shows "Suivi de
  Camille interrompu" and "Suivi interrompu, dernière position à 11 h 42", distinct from a finished ride. It is
  computed by the page, nothing is stored: if points come back, the ride is live again and no point is lost.
- Forgotten (the phone keeps sending from home): a ride still in progress 12 hours after its start is ended by
  the server, at the time its last packet was received (its start if none), and shown as a normal finished ride.
  A Cron Trigger checks twice a day (3:00 and 15:00 UTC), so the ride ends between 12 and 24 hours after its start.
- When the server answers that the ride is ended (or no longer exists), the app stops tracking and goes back to
  the home screen, as after a normal stop.

## Notes

- If the app or the phone crashes during a ride, see US22.
