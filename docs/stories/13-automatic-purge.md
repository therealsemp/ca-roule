# US13 — Automatic purge

**Role:** Administrator

**Status:** done.

As an administrator, I want a ride's data to be deleted automatically 7 days after it ends.

## Acceptance criteria

- A Cron Trigger, twice a day (3:00 and 15:00 UTC, the same as US10), deletes the rides ended more than 7 days
  ago and their packets: a ride is deleted between 7 days and 7 days and 12 hours after its end. A run makes a
  few SQL queries, far within the D1 free tier.
- The tracking link then shows "Cette sortie n'est plus disponible".
