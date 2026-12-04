# US16 — Ride type

**Role:** Cyclist

**Status:** done.

As a cyclist, I want to choose the type of my ride (cycling, running or walking), so that tracking uses settings
that suit it and my followers see what I am doing.

**Priority:** later, after the core stories.

## Acceptance criteria

- Three types: "Vélo", "Course à pied", "Marche".
- The type is chosen on the home screen, above the start button, as chips; the last type used is preselected, so
  that starting the usual ride takes no extra tap (gloves). "Vélo" the first time.
- The type sets how often the GPS measures a position, always in high accuracy:

  | Type | Measurement | Typical speed | Distance between points |
  | --- | --- | --- | --- |
  | Vélo | every 2 s (as today) | 25 km/h | ~14 m |
  | Course à pied | every 3 s | 11 km/h | ~9 m |
  | Marche | every 5 s | 5 km/h | ~7 m |

- Everything else is the same for every type: a packet sent every 30 s, the first accurate point sent at once
  (US17), the tracking page refreshed in step with the packets, and the same thresholds (accuracy 30 m, climb
  3 m, "pas de nouvelles" after 5 min, interrupted after 2 h).
- The type is sent to the server when the ride starts (API change in `docs/api.md`) and returned by the view API.
- The app and the tracking page show the same figures for every type (distance, duration, average speed in km/h,
  elevation gain); only the texts and icons change with the type:
  - app: the icon in the ride's ring; the share and SMS texts ("Suis ma sortie à vélo / ma course / ma marche en
    direct : …");
  - tracking page: the title is unchanged ("Camille est en sortie"); the subtitle names the type with its icon
    ("Sortie à vélo / Course à pied / Marche démarrée à …"), and the rider's icon on the map follows it.
- An app released before US16 sends no type: its rides are bike rides.
- Server unreachable at launch (US23): the home screen shows only the red card and its large "Réessayer" button,
  in place of the contacts, the types and the start button (the screen was too busy with all of them).

## Why these measurement intervals

- GPS noise: a phone is accurate to 3–5 m at best. With points closer than that, the track zigzags and, as there is
  no speed or minimum-distance filter, the zigzags add up and inflate the distance. Walking every 2 s gives
  2.8 m between points, below the noise: slower types need points further apart.
- Corners: points too far apart cut the corners and underestimate the distance. Cycling every 5 s (35 m) starts
  to round off hairpins; 1 s would add little on a tracking map.
- Battery: the gain is small below 10 s in high accuracy, the GPS chip stays on anyway; only the processor
  wake-ups and the data shrink. A real saving would need 10–30 s or a less accurate mode, unsuitable for a track.
- Data: a packet holds 15 points at 2 s, 10 at 3 s, 6 at 5 s; the server keeps one row per packet anyway.

## Not included

- A battery-saving type: to decide after a real 5-hour ride (US2).
- Pace (min/km) for running or walking: the same figures everywhere.
- Settings per type chosen by the cyclist: the type sets them.
