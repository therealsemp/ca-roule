# US13 — Automatic purge

**Role:** Administrator

**Status:** not started; the tracking page already shows "Cette sortie n'est plus disponible" for an
unknown ride.

As an administrator, I want a ride's data to be deleted automatically 7 days after it ends.

## Acceptance criteria

- A daily Cron Trigger deletes the ride and its packets.
- The tracking link then shows "This ride is no longer available".
