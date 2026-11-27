# LiveTrack Bike

Monorepo: `docs/` (specs), `server/` (Cloudflare Worker), `tools/` (dev scripts). Android app in `android/`.

## Working agreements

- Build the simplest version first. Questions and doubts go to `docs/open-questions.md` instead of being solved upfront.
- Docs, code, comments and commit messages are in English.
- One user story per file in `docs/stories/`; `docs/api.md` is the single reference for the API contract — update it with any API change.

## Server (`server/`)

- Hono on Cloudflare Workers, D1 (SQLite). Run commands from `server/`.
- `npm test` (Vitest in the Workers runtime), `npm run typecheck`, `npm run dev`.
- Schema changes: new file in `server/migrations/`, never edit an applied one. Run `npm run types` after changing `wrangler.jsonc`.
- Design rule: the server stores and serves raw batches, the tracking page (`server/public/`) computes the stats. Stats logic lives in `public/stats.js` and is unit-tested.
- Timestamps are epoch milliseconds everywhere. User tokens are stored as SHA-256 hashes only.
- Admin: `npm run admin -- create-user|rotate-token|list-users` (`--remote` for production).

## Android (`android/`)

- Kotlin, Jetpack Compose, single activity; no DI framework (`LiveTrackApp` holds the shared objects).
- Run from `android/`: `./gradlew assembleDebug testDebugUnitTest lintDebug`. No emulator available in this environment (no KVM): test on a real phone.
- Tracking logic lives in `tracking/TrackingEngine.kt` (plain Kotlin, unit-tested with a fake API); `TrackingService` only wires GPS, timers and the notification.
- Versions in `gradle/libs.versions.toml`.
