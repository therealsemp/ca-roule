# US3 — Stop a ride

**Role:** Cyclist

**Status:** done.

As a cyclist, I want to stop the ride from the app or from the notification.

## Acceptance criteria

- The last points are sent before the ride is closed.
- Without network at stop, the phone forgets the ride anyway: the unsent points are lost and the ride stays open
  on the server, which ends it 12 h after its start (US10).
- The tracking page shows "Ride finished" with the final stats.
