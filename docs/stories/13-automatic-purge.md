# US13 — Automatic purge

**Role:** Administrator

As an administrator, I want a ride's data to be deleted automatically 7 days after it ends.

## Acceptance criteria

- A daily Cron Trigger deletes the session and its batches.
- The tracking link then shows "This ride is no longer available".
