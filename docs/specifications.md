# Ça roule — Specifications

The rules the product must respect at all times, whatever the story being built. Stories describe what to
build; this file is what must stay true. Check every change against it, and add a rule here when a new one is
decided.

## Scope

- Simple tracking to reassure loved ones, not a sports platform: no ride history, no sports analysis (the
  elevation gain is the only exception), no group view, no permanent link per cyclist, no iOS app.
- A small, closed group of cyclists: no open sign-up; the administrator creates the users.
- Everything runs on free tiers (Cloudflare Workers + D1).
- Everything shown to users is in French (app and tracking page); docs, code and commits are in English.

## Architecture

- The phone measures, the server stores, the tracking page computes: the server validates and stores the packets
  as received, never filters or changes points, and computes no stats.
- Points are sent in packets; a packet is identified by the time of its earliest point, so resending it is
  harmless (stored once). The app sends its packets in chronological order, one at a time.
- One API contract between the app and the server, `docs/api.md`, with no shared code: both sides test the exact
  JSON.
- Timestamps are epoch milliseconds everywhere.

## Accounts and security

- A user has an e-mail, a first name and one or more API tokens (one per phone); tokens are random, sent as
  `Authorization: Bearer`, and stored as SHA-256 hashes only.
- Regenerating a user's token revokes the old ones at once.
- A ride's id is 128 random bits; it is the share link and the only secret of the public tracking page.

## Tracking

- A ride exists only on the server: if the server cannot be reached or refuses the token at start, no ride is
  started and the app says why. Without a GPS fix, the ride starts anyway and waits for the first position.
- Three ride types (US16): "Vélo", "Course à pied", "Marche", chosen on the home screen before starting, the last
  one used preselected ("Vélo" the first time). The type only sets how often the position is measured, always in
  high accuracy: every 2 s by bike, 3 s running, 5 s walking. Everything else (sending, thresholds, figures) is
  the same for every type; only the texts and icons change (the ride's icon, the share and SMS texts, the tracking
  page's subtitle and the rider's icon on its map).
- Points are sent in packets every 30 s; the tracking page refreshes every 30 s too, in step with the phone: 5 s
  after the next packet is due (last point + 30 s), recomputed after each refresh, never more often. The first accurate point of a
  ride (accuracy of 30 m or better) is sent at once, with the points measured before it.
- Unsent packets are kept on the phone and resent in order; network and server errors are retried at each send.
  Packets refused for good (invalid packet, unknown or ended ride) are dropped.
- Stats (distance, duration, average speed) are computed from the raw points, with the same rules on the
  tracking page and in the app:
  - points with an accuracy worse than 30 m are ignored;
  - a point not later than the previous kept point is ignored;
  - no speed filter.
- The altitude comes only from the phone's barometer, never from the GPS (too noisy); without a barometer, points
  have no altitude. The tracking page computes the elevation gain (neither the app nor the server) as soon as a
  point has an altitude, even if it is 0 m: from every point with an altitude, whatever its GPS accuracy, ignoring
  only a point not later than the previous one. A climb counts once it reaches 3 m above the lowest altitude since
  the last counted climb (barometer noise).
- Stopping sends the remaining points, then ends the ride; the phone forgets the ride even if the server cannot
  be reached.
- A ride still in progress 12 h after its start is ended by the server (forgotten ride), at the time of its last
  packet; when the server says a ride is ended, the app stops tracking as after a normal stop.
- A ride and its packets are deleted 7 days after its end (checked twice a day).
- Scheduled server tasks run at most twice a day, to stay far within the D1 free tier.

## Tracking page

- Public, no account: the link is enough.
- Shows the track, the current position, start time, distance, duration, average speed and how long ago the last
  position was received; the start time shown is the first point's. Also the elevation gain, always: a dash
  without altitude, with "non mesuré par le téléphone" once the ride has points (two rows of two figures on a
  phone).
- States, each with its own banner: waiting for the first position, live, no news (no new point for more than
  5 min), interrupted (no new point for more than 2 h, never shown as finished), finished (with its end time and
  the full track), connection problem, ride unavailable (unknown or deleted).
- Loads all packets once, then only the newer ones; stops refreshing once the ride is finished.
- Readable on a phone. The map credits (OpenStreetMap…) always stay visible.

## Android app

- While a ride is tracked, its notification shows as an icon in the status bar and as a card in the notification
  shade (tapping it opens the app): no sound, no vibration, no pop-up, no dot or badge on the launcher icon. It
  has a "stop" action.
- The ride notification shows the start time and how long ago the position was last sent successfully
  ("Départ à 14 h 05 · position envoyée il y a 12 s"), kept current every 10 s, then the problem if any (packets
  waiting for the network, refused token).
- The tracking link is shared with the Android share sheet (SMS, messaging apps…); the server sends no e-mail.
- Starting a ride takes as few taps as possible, with big targets: the cyclist may wear gloves. The contacts to
  notify by SMS at start (US20) are never preselected, except the one just added; the start button names who
  will be notified.
- All the permissions are offered at once right after signing in, on "Préparer ton téléphone" (US24), each with
  what it is for; nothing is blocking. While one is missing, a discreet line "Autorisations incomplètes" below the
  start button (in the warning yellow, with the alert icon) opens that screen again, and starting a ride still asks for what it needs. The app still works
  without the optional ones: the contacts permission only shows the photos of the contacts to notify (refused:
  their initial). A permission Android no longer asks for (refused for good, or the SMS blocked as "restricted
  settings") leads to the app's settings, with the steps for the SMS.
- The SMS at start are sent by the phone, once the server has created the ride, with the text of the manual
  share. The ride screen shows the result once, in a temporary bubble that never covers the stop and share
  buttons; a failure (with the reason) stays longer and points to the manual share. No retry. The contacts
  stay on the phone: the server knows nothing of them.
- The app is installed from the website's download page (`/app`), built by each deployment for its server; it
  is always signed with the same key, so that a new version installs over the old one.
- Each deployment is made from committed code only. The app's version is that of the last commit that changed
  `android/` (its date gives the number, its hash the name): a deployment without any change to the app publishes
  no new version. Once per launch, in the background, the app checks the published version; a newer one
  is offered by a discreet line below the start button, never a dialog, never in the way of a ride. Updating opens
  the APK in the browser.
- The token is stored encrypted on the phone.
- The app is usable only once signed in with Google (US14): without an account on the phone, it opens on the
  sign-in screen, and no ride can be started. There are no settings: the server address is fixed when the app is
  built, and there is no sign-out.
- Only the e-mail addresses declared by the admin can sign in; another address gets a clear error naming it.
- At launch, with an account on the phone, the home screen waits behind a spinner (same background, logo and
  greeting) while the server checks the token, which also refreshes the first name. A refused token leads to the
  sign-in screen. If the server cannot be reached (within 10 s), no ride can start until a check reaches it
  (US23): the home screen shows only a red card that says it is unreachable, with a large "Réessayer" button, in
  place of the contacts, the ride types and the start button. During a ride, the token is
  not checked.
- A token refused by the server (HTTP 401) is never shown as a network problem: "Jeton refusé". At start (no ride
  is started), with a "Se reconnecter" button to the sign-in screen; during a ride (also in the notification),
  without a button: packets stay on the phone and are retried at each send, like without network.
- While an action waits for the server, its buttons are locked and the wait is shown where the result will
  appear (e.g. "Démarrage…" on the start button).
- Problems are reported by the tracking logic as types; the screens turn them into texts.

## Design

- Brand colours: violet `#7557DC`, graphite `#292735`, light grey `#F2F1F7`, white. Light and dark themes
  follow the phone. Font: Manrope. The app and the tracking page share the same look.
- Logo: the heart-shaped GPS trace (`docs/design/icon.svg`), never the former trace with a pin, on every
  screen that shows a logo, including the splash screen.
- Launcher icon: the heart, centred in the launcher's shape, with no border of its own.
- "Se connecter avec Google" button: the app's violet button, with Google's four-colour G in a white disc on
  the left (not Google's official white or dark button).
- Home screen title: "Ça roule," in the main text colour (white in dark mode), then the cyclist's first name
  and "?" in violet, a little smaller; "Ça roule ?" alone if the first name is unknown.
- Home screen illustration: a light rising between two mountains, and a fine, realistic cyclist silhouette
  climbing the front slope in the middle (as in the brand mockup), not a cartoon.
