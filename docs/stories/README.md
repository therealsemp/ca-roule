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
7. [US2 — Be tracked continuously](02-be-tracked-continuously.md): check on a real 5-hour ride
8. [US22 — Resume after a crash](22-resume-after-a-crash.md) (place to confirm)
9. [US19 — Update the app](19-update-the-app.md) — built, to check on a deployed instance
10. [US21 — SMS at the end of the ride](21-sms-at-the-end-of-the-ride.md)
11. [US23 — Server unreachable at launch](23-server-unreachable-at-launch.md)
12. [US16 — Ride type](16-ride-type.md)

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
- [US19 — Update the app](19-update-the-app.md) — built, to check on a deployed instance
- [US23 — Server unreachable at launch](23-server-unreachable-at-launch.md) — not started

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
