# Ça roule

Live tracking of a bike ride for family and friends: an Android app sends GPS positions to a Cloudflare Worker, and followers watch the ride on a map through a share link.

- Documentation: [docs/](docs/) — [description](docs/description.md), [user stories](docs/stories/README.md), [architecture](docs/architecture.md), [API](docs/api.md), [open questions](docs/open-questions.md)
- Server: [server/](server/) — Cloudflare Worker (TypeScript, Hono, D1)
- Android app: [android/](android/) — Kotlin, Jetpack Compose
- Tools: [tools/](tools/) — GPX replay to test without a phone

## Run the server locally

Requires Node.js 24+.

```sh
cd server
npm install
npm run db:migrate                 # create the local D1 database (stored in server/.wrangler/)
npm run admin -- create-user camille@example.com Camille   # declares the cyclist's Google address
npm run dev                        # http://localhost:8787
```

Replay a ride (from the repository root, in another terminal):

```sh
npm run admin -- create-token camille@example.com   # in server/, prints a token once
CAROULE_TOKEN=<token> node tools/replay-gpx.ts tools/sample.gpx --speed 20
```

The script prints the tracking page URL. `--speed 20` sends packets 20 times faster than real time.
Ctrl+C stops the ride early; `--no-stop` leaves the ride open (at the end or on Ctrl+C) to simulate a phone that
loses the network.

## Tests

```sh
cd server
npm test          # Vitest, runs in the Workers runtime with a local D1
npm run typecheck
```

## Android app

Requires a JDK (17+) and the Android SDK (`~/Android/Sdk`, path set in `android/local.properties`, which is not committed:
`sdk.dir=/home/<you>/Android/Sdk`).

```sh
cd android
./gradlew assembleDebug        # APK in app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # unit tests (JVM)
./gradlew lintDebug
```

Install on a phone: copy `app-debug.apk` to the phone and open it (allow installs from unknown sources), or
`adb install app/build/outputs/apk/debug/app-debug.apk` with USB debugging enabled.

Sign-in with Google needs a Google Cloud project and its client IDs in `server/wrangler.jsonc` and
`android/gradle.properties`: see [docs/google-cloud-setup.md](docs/google-cloud-setup.md). In the app, "Se connecter
avec Google" with an address declared by `npm run admin -- create-user`.

The server address is fixed at build time: `http://localhost:8787` by default (the emulator reaches the local
server through `adb reverse`, set by `tools/emulator.sh`), or `./gradlew -PserverUrl=https://… assembleDebug`
(debug builds allow plain HTTP).
