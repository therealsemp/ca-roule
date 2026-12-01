# Ça roule — Specifications

The rules the product must respect at all times, whatever the story being built. Stories describe what to
build; this file is what must stay true. Check every change against it, and add a rule here when a new one is
decided.

## Tracking

- Position measured every 2 s, high accuracy (values to revisit with US16, ride type).
- Points are sent in packets every 30 s; the tracking page refreshes every 30 s.
- The server stores the packets as received: it never filters or changes points.
- Stats (distance, duration, average speed) are computed from the raw points, with the same rules on the
  tracking page and in the app:
  - points with an accuracy worse than 30 m are ignored;
  - a point not later than the previous kept point is ignored;
  - no speed filter.
- The share link of a ride is its random id.

## Android app

- The app is in French only.
- While a ride is tracked, its notification is in the status bar and the notification shade only: no dot or
  badge on the launcher icon.
- Settings are saved only after a successful connection check with the server; the cyclist's first name
  returned by the server is kept for the home screen.
- While an action waits for the server, its buttons are locked and the wait is shown where the result will
  appear (e.g. "Vérification en cours…" in the box that then shows "Connecté en tant que …").

## Design

- Brand colours: violet `#7557DC`, graphite `#292735`, light grey `#F2F1F7`, white. Light and dark themes
  follow the phone. Font: Manrope.
- Logo: the heart-shaped GPS trace (`docs/design/icon.svg`), never the former trace with a pin, on every
  screen that shows a logo, including the splash screen.
- Launcher icon: the heart, centred in the launcher's shape, with no border of its own.
- Home screen title: "Ça roule," in the main text colour (white in dark mode), then the cyclist's first name
  and "?" in violet, a little smaller; "Ça roule ?" alone if the first name is unknown.
- Home screen illustration: a light rising between two mountains, and a fine, realistic cyclist silhouette
  climbing the front slope in the middle (as in the brand mockup), not a cartoon.
- Tracking page map: the OpenStreetMap credits always stay visible.
