# Ça roule

Monorepo: `docs/` (specs), `server/` (Cloudflare Worker), `tools/` (dev scripts). Android app in `android/`.

## Working agreements

- Naming: full, explicit names everywhere in code, SQL and URLs (`TrackPointPacket`, table `track_point_packet`,
  `/track-point-packets`). Only JSON attribute names that repeat per item, in API payloads and stored JSON, are
  minimal to save space (`t`, `lat`, `lon`, `acc`, `alt`, `p`); one-off JSON fields (`startedAt`) stay readable.
- A variable, property or parameter holding an object (a store, a repository, a use case, a port) is named after
  its type: `contactStore: ContactStore`, `smsSender: SmsSender`,
  `notifyContactsAtStartUseCase: NotifyContactsAtStartUseCase`. Not after what it handles (`contacts` reads as a
  list of contacts) nor a bare part of the type that loses what it is about (`notifier`, `useCase`, `sender`, `store`).
- Stories are implemented one at a time with the `story` skill (`/story US17`): uncommitted changes reviewed by
  the developer in difit, committed only when they say so.
- Build the simplest version first. Questions and doubts go to `docs/open-questions.md` instead of being solved upfront.
- Docs, code, comments and commit messages are in English.
- One user story per file in `docs/stories/`; `docs/api.md` is the single reference for the API contract — update it with any API change.
- `docs/specifications.md` lists the product rules (functional and design) that must always hold: check changes
  against it, and add to it any rule the user states.
- API contract between server and app: no shared schema or generated code. Any change to a route or a JSON format
  updates, in the same commit, `docs/api.md`, the server API tests (`server/test/api.test.ts`), the private DTOs of
  app's HTTP adapter of that domain (`HttpRideApi`, `HttpAccountApi`, `HttpAppVersionApi`; never a domain model
  serialized as is) and its test, both tests asserting the exact JSON.

## Server (`server/`)

- Hono on Cloudflare Workers, D1 (SQLite). Run commands from `server/`.
- Layout: `src/index.ts` assembles the app; `src/models.ts` holds the domain types (plain interfaces, no classes);
  `src/routes/` one file per URL resource (`users.ts`, `rides.ts`; `tracking.ts` for the public page, `app.ts` for the app's download page);
  `src/jobs/` the jobs run by the Cron Trigger, one file per job named after what it does (`purge-old-rides.ts`),
  called from `scheduled` in `src/index.ts`;
  `src/middleware/`; `src/repositories/` the SQL, one file per table, mapping snake_case rows to camelCase models;
  `src/lib/` generic helpers only (e.g. crypto). Converting a received JSON body into a domain model is done by
  private functions in the route file that receives it.
- Naming: SQL tables are singular (`user`, `token`, `ride`, `track_point_packet`); URL resources are plural (`/api/rides`),
  except the sign-in actions under `/api/auth/` (`/api/auth/google`, route file `auth.ts`).
- Vocabulary: a **ride** (never "session"); a ride's random id is also its share link. Points are `TrackPoint`
  objects `{t, lat, lon, acc}`, uploaded in **packets** (`TrackPointPacket`, never "batch"); a packet is identified
  by the time of its earliest point.
- `npm test` (Vitest in the Workers runtime), `npm run typecheck`, `npm run dev`.
- Schema changes: nothing is deployed yet, so edit `server/migrations/0001_init.sql` in place (developers reset their
  local database). After the first deploy: new file in `server/migrations/`, never edit an applied one. Run `npm run types` after changing `wrangler.jsonc`.
- The repository is public and reusable: nothing specific to one instance (IDs, addresses, domains) is committed.
  Those values live in `caroule.properties` at the root (not committed), written by `node tools/setup.ts` (the
  single, re-runnable setup of an instance) and read by `tools/deploy.ts` and the Android build;
  `server/.dev.vars` for `npm run dev`. `caroule.properties` also holds the release signing key (its keystore in
  base64). `tools/deploy.ts` builds
  the release APK and its `version.json` into `server/public/app/` (not committed), served by the download page
  `/app` and read by the app to offer updates.
- Design rule: the server stores and serves raw packets, the tracking page (`server/public/`) computes the stats. Stats logic lives in `public/stats.js` and is unit-tested.
- Timestamps are epoch milliseconds everywhere. User tokens are stored as SHA-256 hashes only.
- Admin: `npm run admin -- create-user <email> <first name>|revoke-tokens <email>|create-token <email>|list-users`
  (`--remote` for production). Cyclists get their token by signing in with Google (US14); `create-token` is for
  the developer's scripts.

## Android (`android/`)

- Kotlin, Jetpack Compose, single activity; no DI framework (`CaRouleApp` wires the adapters into the ports).
- Run from `android/`: `./gradlew assembleDebug testDebugUnitTest lintDebug`. No emulator available in this environment (no KVM): test on a real phone.
- Hexagonal, one package per domain (`ride/`, `account/`, `contact/`, `update/`, each with its `model`, `port`,
  `usecase` and `adapter`), plus `shared/` and `ui/`: see `.claude/rules/android-structure.md`. Tracking logic lives
  in the domain (plain Kotlin, unit-tested with fake ports), including when the points are sent
  (`TrackPointSendSchedule`); the inbound adapters only wire Android to it: `RideForegroundService` keeps the app
  alive during a ride and shows its notification, `GpsListener` records the positions.
- Versions in `gradle/libs.versions.toml`.
