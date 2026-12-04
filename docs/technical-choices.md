# Ça roule — Technical Choices

Chosen stack: Cloudflare Workers + D1 on the server, Leaflet on the tracking page, Kotlin on Android. Everything fits within free tiers.

| Component | Choice | Why | Alternative |
| --- | --- | --- | --- |
| Backend | Cloudflare Workers (TypeScript) | Free up to 100,000 requests/day, no server or sleep mode, one-command deployment | Hono on a small VM (Oracle Always Free, Google e2-micro) |
| HTTP routing | Hono | Lightweight framework built for Workers, also runs on Node | Hand-rolled routing |
| Database | Cloudflare D1 (SQLite) | Bound to the Worker, not exposed to the Internet; 500 MB per database on the free tier | SQLite on a VM, Supabase |
| Tracking page | HTML + vanilla JS + Leaflet, served by the Worker | Single page, no build step; Stadia Maps "OSM Bright" tiles, free with the site's domain authorised | Svelte if the UI grows |
| Refresh | Polling every 30 s, in step with the phone's packets (5 s after the next one is due) | Consistent with the upload frequency, no server-side state; the position shown is 5 to 35 s old instead of 0 to 60 s | Server-Sent Events |
| Android app | Kotlin, Jetpack Compose | Current standard, a single activity is enough | — |
| Location | FusedLocationProviderClient in a foreground service of type location | Only reliable way to track in the background on Android 14+ (a PWA cannot) | — |
| Offline queue | One JSON file per packet | Persists unsent packets, survives an app restart; no annotation processing | Room |
| Android networking | OkHttp, kotlinx.serialization | Small, enough for a handful of routes | Retrofit or Ktor client |
| Sign-in | Sign in with Google (Credential Manager), checked by the Worker | No password; only the addresses declared by the admin | — |
| Token storage | SharedPreferences, encrypted with an Android Keystore key | Token encrypted at rest; EncryptedSharedPreferences is deprecated | — |
| Notifying contacts | SMS sent by the phone at start (US20), Android share sheet (US5) | No e-mail service, works without mobile data | E-mail from the Worker |
| Distribution | APK on the website (`/app`), updates offered by the app (US18, US19) | No store account or review | Play Store closed testing |
| Scheduled tasks | Cloudflare Cron Trigger, twice a day | Ending forgotten rides (12 h) and purging after 7 days; a few queries per run | — |
| Tooling | Wrangler (local dev, D1 migrations, secrets, deployment), Vitest | Full local dev with a local D1 | — |

## Cloudflare free tier limits (to double-check at project start)

- Workers: 100,000 requests/day, 10 ms CPU per request (network and D1 wait time does not count), 50 subrequests per request.
- D1: 500 MB per database, 5 GB per account, 5 million rows read and 100,000 rows written per day, 50 queries per invocation (a `db.batch()` counts as one).
- Sources: [Workers limits](https://developers.cloudflare.com/workers/platform/limits/), [D1 limits](https://developers.cloudflare.com/d1/platform/limits/), [D1 pricing](https://developers.cloudflare.com/d1/platform/pricing/).

## Repository layout

A single Git repository (monorepo): one developer, one product, and the API is the contract between the app and the Worker. A format change happens in a single commit, and Claude Code sees both sides.

```
ca-roule/
├── README.md
├── docs/
│   ├── description.md
│   ├── architecture.md
│   ├── technical-choices.md
│   ├── open-questions.md    ← questions set aside, to decide one by one
│   ├── stories/             ← one user story per file (index in README.md)
│   └── api.md               ← packet format, routes, error codes
├── server/                  ← Cloudflare Worker (TypeScript, Hono)
│   ├── src/
│   ├── public/              ← tracking page (HTML, JS, Leaflet)
│   ├── migrations/          ← D1 schema
│   ├── wrangler.jsonc
│   └── package.json
├── android/                 ← full Gradle project
│   ├── app/
│   ├── build.gradle.kts
│   └── settings.gradle.kts
└── tools/                   ← setup.ts and deploy.ts (an instance), GPX replays (to the Worker, on the emulator)
```

- Android Studio opens the `android/` folder directly as a project.
- One `.gitignore` per folder: `node_modules` and `.wrangler` on the server side; `build`, `.gradle` and `local.properties` on the Android side. Never commit tokens or API keys.
- `docs/api.md` is the single source of truth for the API; no shared schema or generated code, each side tests the
  exact JSON.
