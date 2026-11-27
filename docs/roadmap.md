# LiveTrack Bike — Roadmap and Open Questions

Four stages, each usable on its own. The backend comes first because it can be tested without a phone, by replaying a GPX file from the watch.

1. **Minimal backend**: sessions, batch reception and storage, map page with stats computation (US1 to US3 server side, US8, US9). Tested with a script that replays a GPX.
2. **Profiles and security**: users table, hashed tokens, admin commands (US11, US12), automatic purge (US13).
3. **Android app**: configuration, tracking service, batch uploads, offline queue, stop from the notification (US1 to US5).
4. **Comfort**: e-mail at start (US6, US7), closing forgotten sessions (US10).

## Open questions

- [ ] Average speed: over total time or moving time? Should both be shown?
- [ ] Forgotten session: is 2 hours without a batch the right delay before automatic closing?
- [ ] Retention after the end: are 7 days enough?
- [ ] Should a session be pausable, or is stop detection enough?
