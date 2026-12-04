# Ça roule — User Stories

Each story gives its status under its role. Three roles: the cyclist (one of the two users), the follower (who follows the ride, without an account) and the administrator (who creates profiles).

## Next, in order

Everything that touches the infrastructure is tested before the first deployment.

1. [US17 — First position sent at once](17-first-position-sent-at-once.md) — done
2. [US20 — Notify my contacts by SMS at start](20-notify-my-contacts-by-sms.md) — done
3. [US10 — Forgotten or interrupted ride](10-forgotten-or-interrupted-ride.md) and
   [US13 — Automatic purge](13-automatic-purge.md) (same Cron Trigger) — done
4. [US14 — Sign in with Google](14-sign-in-with-google.md) — done
5. First deployment to Cloudflare — done; [US18 — Install the app from the website](18-install-the-app-from-the-website.md) — done
6. [US15 — Elevation gain](15-elevation-gain.md) — done
7. Technical work: [GPS out of the tracking service](#gps-out-of-the-tracking-service) (done), then
   [one package per domain](#one-package-per-domain) (done)
8. [US2 — Be tracked continuously](02-be-tracked-continuously.md): check on a real 5-hour ride
9. [US24 — Prepare the phone](24-prepare-the-phone.md)
10. [US22 — Resume after a crash](22-resume-after-a-crash.md) (place to confirm)
11. [US19 — Update the app](19-update-the-app.md) — done
12. [US21 — SMS at the end of the ride](21-sms-at-the-end-of-the-ride.md)
13. [US23 — Server unreachable at launch](23-server-unreachable-at-launch.md) — done
14. [US16 — Ride type](16-ride-type.md)

## Technical work

Changes to the code that are not user stories: nothing changes for the user, all tests still pass.

### GPS out of the tracking service

**Status:** done.

`TrackingService` (an inbound adapter) held the GPS code, the send timer and the decision to send the first
accurate point at once, next to the Android service and the notification. Now:

- `GpsListener` (inbound adapter), like `BarometerAltitudeProvider`, listens to `RideStarted`/`RideEnded` to
  subscribe to and unsubscribe from the positions, and calls `RecordTrackPointUseCase` for each one. The GPS stays
  an inbound adapter that pushes the points: it gives the ride its rhythm, so no provider polled by the domain.
- `TrackPointSendSchedule` (domain) decides when to send: the first accurate point at once (US17), then every 30 s.
- `RideForegroundService` (inbound adapter, formerly `TrackingService`) keeps the app alive during the ride and
  shows its notification, with no logic of its own; it quits when the ride is over.

### One package per domain

**Status:** done.

`domain/` mixed several subjects. Split the app into one package per domain, each with its own `model`, `port`,
`usecase` and `adapter`, the UI calling what it needs:

- `ride/`: the ride (track points, packets, status, events, stats; start, resume, record, send, stop);
- `account/`: Google sign-in, the account and its token;
- `contact/`: the contacts and the SMS at start;
- `update/`: the published version of the app.

`CaRouleApi` was split into one port per domain (`RideApi`, `AccountApi`, `AppVersionApi`). The token stays in
`account/`: one OkHttp client, created in `CaRouleApp`, adds it to each request through an interceptor reading the
`AccountStore`, and is shared by the HTTP adapters; none of them knows where the token comes from. A small shared
part keeps what every domain needs: the refused token error (`TokenRejectedException`) and the common HTTP code
(URL, 401, JSON errors), in `shared/`. `account/` reads the ride status (no server call during a ride, a refused
token cleared on signing in again); the other domains depend on `shared/` only. The layout is described in
`.claude/rules/android-structure.md`.

## Cyclist

- [US1 — Start a ride](01-start-a-ride.md) — done
- [US2 — Be tracked continuously](02-be-tracked-continuously.md) — built, to check on a 5-hour ride
- [US3 — Stop a ride](03-stop-a-ride.md) — done
- [US4 — Configure the app](04-configure-the-app.md) — done, replaced by US14
- [US5 — Share the link on the fly](05-share-the-link-on-the-fly.md) — done
- [US20 — Notify my contacts by SMS at start](20-notify-my-contacts-by-sms.md) — done
- [US10 — Forgotten or interrupted ride](10-forgotten-or-interrupted-ride.md) — done
- [US17 — First position sent at once](17-first-position-sent-at-once.md) — done
- [US22 — Resume after a crash](22-resume-after-a-crash.md) — not started
- [US14 — Sign in with Google](14-sign-in-with-google.md) — done
- [US18 — Install the app from the website](18-install-the-app-from-the-website.md) — done
- [US19 — Update the app](19-update-the-app.md) — done
- [US23 — Server unreachable at launch](23-server-unreachable-at-launch.md) — done
- [US24 — Prepare the phone](24-prepare-the-phone.md) — not started

## Follower

- [US8 — Follow live](08-follow-live.md) — done
- [US9 — Know the ride is over](09-know-the-ride-is-over.md) — done
- [US15 — Elevation gain](15-elevation-gain.md) — done

## Administrator

- [US11 — Create a profile](11-create-a-profile.md) — done
- [US12 — Revoke a token](12-revoke-a-token.md) — done
- [US13 — Automatic purge](13-automatic-purge.md) — done

## Later (epics)

- [US16 — Ride type](16-ride-type.md) — not started
- [US21 — SMS at the end of the ride](21-sms-at-the-end-of-the-ride.md) — not started

Ideas not yet turned into stories: [../ideas.md](../ideas.md).
