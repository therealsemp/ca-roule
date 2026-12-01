# US8 — Follow live

**Role:** Follower

**Status:** done.

As a follower, I want to see the track and current position on a map, without creating an account.

## Acceptance criteria

- Info panel with start time, distance (km), duration, average speed (km/h) and age of the last point.
- Automatic refresh roughly every 30 s.
- Visual alert if no point has been received for more than 5 min ("Pas de nouvelles depuis 11 h 42").
- Before the first point: "En attente de la première position…"; if the server cannot be reached: "Problème de
  connexion", the page keeps the last known state.
- Page readable on mobile.
