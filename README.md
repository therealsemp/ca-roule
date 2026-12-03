# Ça roule

Live tracking of a bike ride for family and friends: the cyclist starts a ride in an Android app, the app sends
the GPS positions to a server, and followers watch the ride on a map through a share link, with no account and
nothing to install.

## How it works

| Part | What it does | Where |
| --- | --- | --- |
| Android app | Signs the cyclist in with Google, starts and stops rides, records the GPS positions and sends them in packets, texts the share link to chosen contacts | [android/](android/) — Kotlin, Jetpack Compose |
| Server | A Cloudflare Worker: the API used by the app, the public tracking page, and scheduled jobs (end forgotten rides, purge old ones) | [server/](server/) — TypeScript, Hono |
| Database | Users, API tokens, rides and their packets of points | Cloudflare D1 (SQLite) |
| Tracking page | Map, trace and figures of the ride, computed in the browser from the raw packets | [server/public/](server/public/) |
| Tools | GPX replay to test without a phone, emulator install script | [tools/](tools/) |

Outside services, all with a free plan:

- **Cloudflare**: hosts the Worker and the D1 database.
- **Google Cloud**: "Sign in with Google" for the app (an OAuth project with two clients); the server checks the
  Google ID token and gives the app its own API token.
- **Stadia Maps**: the map tiles of the tracking page. No API key: free and keyless on `localhost`; once deployed,
  the site's domain must be authorised in a Stadia Maps account.

More in [docs/](docs/): [description](docs/description.md), [user stories](docs/stories/README.md),
[specifications](docs/specifications.md), [architecture](docs/architecture.md), [API](docs/api.md),
[open questions](docs/open-questions.md), [ideas](docs/ideas.md).

## Set up your instance

You need free accounts at Cloudflare, Google Cloud and Stadia Maps, and Node.js 24+. Then, from the repository
root:

```sh
node tools/setup.ts
```

It walks you through everything, step by step: signs in to Cloudflare, asks for the Google client ID (explaining
what to create in the Google console), deploys the server and its database, prepares the local database, and tells
you which domain to authorise at Stadia Maps. Run it again at any time (to change a value…): what is done is kept.

Then declare who may sign in (their Google address, also a test user of the Google project), from `server/`:
`npm run admin -- create-user camille@example.com Camille --remote`.

It writes this instance's values to `caroule.properties` at the root (not committed: nothing in the repository is
specific to one instance). Details on the dashboards: [Google Cloud](docs/setup/google-cloud.md),
[Stadia Maps](docs/setup/stadia-maps.md).

To deploy new code later: `node tools/deploy.ts` (migrations, then the server). The server's logs:
`cd server && npx wrangler tail`.

## Local development

Requirements: Node.js 24+ for the server; a JDK 17+ and the Android SDK for the app (`android/local.properties`, not
committed: `sdk.dir=/home/<you>/Android/Sdk`). Signing in from the app needs the Google client ID, set by
`node tools/setup.ts` (see [Google guide](docs/setup/google-cloud.md), "Contributing without your own project", to
use someone else's).

### Server

After `node tools/setup.ts` (which installs and creates the local database):

```sh
cd server
npm run admin -- create-user camille@example.com Camille   # declares the cyclist locally
npm run dev                        # http://localhost:8787
```

The same by hand, without a deployed instance:

```sh
cd server
npm install
npm run db:migrate                 # creates the local database (in server/.wrangler/)
npm run admin -- create-user camille@example.com Camille   # declares the cyclist's Google address
echo "GOOGLE_CLIENT_ID=<Web client ID>" > .dev.vars
npm run dev
```

Admin commands (`--remote` for production): `create-user <email> <first name>`, `revoke-tokens <email>` (signs the
user out of all their phones), `create-token <email>` (a token for the scripts below), `list-users`.

The scheduled jobs do not run with `npm run dev`. To run them by hand, start the server with
`npx wrangler dev --test-scheduled`, then `curl "http://localhost:8787/__scheduled"`.

Tests:

```sh
npm test          # Vitest, runs in the Workers runtime with a local D1
npm run typecheck
```

### Replay a ride without a phone

From the repository root, in another terminal:

```sh
(cd server && npm run admin -- create-token camille@example.com)   # prints a token once
CAROULE_TOKEN=<token> node tools/replay-gpx.ts tools/sample.gpx --speed 20
```

The script prints the tracking page URL. `--speed 20` sends packets 20 times faster than real time.
Ctrl+C stops the ride early; `--no-stop` leaves the ride open (at the end or on Ctrl+C) to simulate a phone that
loses the network.

### Android app

```sh
cd android
./gradlew assembleDebug        # APK in app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # unit tests (JVM)
./gradlew lintDebug
```

The server address is fixed at build time: `http://localhost:8787` by default, or
`./gradlew -PserverUrl=https://… assembleDebug` (debug builds allow plain HTTP).

- Emulator: `tools/emulator.sh` builds, installs and starts the app, and forwards the emulator's `localhost:8787`
  to the local server (`adb reverse`). From WSL it uses the Windows `adb.exe`.
- Phone: `adb install app/build/outputs/apk/debug/app-debug.apk` with USB debugging enabled, or copy the APK to the
  phone and open it (allow installs from unknown sources). The phone must reach the server: a deployed Worker, or
  `wrangler dev --ip 0.0.0.0` on the local network.

In the app, "Se connecter avec Google" with an address declared by `npm run admin -- create-user`.
