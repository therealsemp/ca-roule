# US15 — Elevation gain

**Role:** Follower

**Status:** built; the barometer is to check on a real phone.

As a follower, I want to see the elevation gain of the ride, to know how hard it is.

## Acceptance criteria

- During a ride, the app adds to each point the altitude measured by the phone's barometer (`alt`, in metres),
  when the phone has one. A phone without a barometer sends its points without altitude, as before.
- `alt` is an optional field of `TrackPoint` (`docs/api.md`): the server stores and returns it as received, and
  accepts points without it (older apps, phones without a barometer).
- The tracking page shows the positive elevation gain (D+) next to the distance, duration and average speed,
  computed from the altitudes of the points as soon as one has an altitude (0 m on a flat ride), whatever their
  GPS accuracy: the altitude comes from the barometer.
- The D+ ignores the small variations of the measure (a climb counts once it reaches 3 m), so that noise does not
  add up over a long ride.
- The D+ is a fourth figure of the stats card ("Dénivelé +", "497 m"), always shown: a dash before the first
  point, and a dash with "non mesuré par le téléphone" when the ride has points but no altitude (phone without a
  barometer). On a phone, the four figures are on two rows of two. The app does not show it (the cyclist has a
  watch).

## Analysis

The D+ is the sum of all the climbs: easy to compute, the hard part is a reliable altitude. Three sources were
considered:

- **GPS altitude**: available everywhere, but vertical GPS error is often 10 to 20 m and the altitude keeps
  wavering; each wave counts as a climb, so the D+ is overestimated, up to twice the real one. Not used.
- **Barometer** (chosen): the phone's pressure sensor gives an altitude precise to about a metre in relative
  terms, which is what watches and bike computers use. No Android permission is needed to read it, and it
  uses very little battery. Not every phone has one (the Honor Magic6 Pro does, according to spec sheets): then
  there is no D+. Weather makes the pressure drift by a few hPa over hours, a few tens of metres spread over the
  whole ride: the climb threshold makes it negligible. The absolute altitude may be off (it assumes a standard
  atmosphere); only its variations matter.
- **Digital elevation model** (asking a relief map for the ground altitude at each point, e.g. the Open-Meteo
  Elevation API): no change to the app, but a grid of about 90 m smooths out the small hills, bridges and
  tunnels give wrong values, and the page would depend on an outside service. Not used.

## Notes

- Changes the scope: "sports analysis (elevation…)" was out of scope (`docs/description.md`,
  `docs/specifications.md`); the elevation gain alone is now in, nothing else (no profile, no slope).
- In line with the architecture: the phone measures, the server stores, the page computes.
