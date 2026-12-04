# Ça roule — Architecture

Guiding principle: the app sends packets of points, the Worker stores them in D1 without any computation, and the tracking page draws the track and computes the stats itself.

```mermaid
flowchart LR
    App["Android app<br/>Kotlin, GPS service<br/>a point every 2 to 5 s"]
    Admin["Administrator<br/>profiles and tokens<br/>migrations, secrets"]
    subgraph CF["Cloudflare (free tier)"]
        Worker["Worker (Hono, TS)<br/>API and tracking page<br/>packet storage"]
        D1[("D1 (SQLite)<br/>user, token, ride, track_point_packet<br/>private binding env.DB")]
    end
    Contacts["Contacts' phones<br/>SMS with the link"]
    Viewer["Follower's browser<br/>Leaflet + stats computation<br/>refreshes every 30 s"]

    App -- HTTPS --> Worker
    Worker -- binding --> D1
    Admin -- wrangler --> D1
    App -- SMS at start --> Contacts
    Contacts -- tracking link --> Viewer
    Viewer -- polling --> Worker
```

The app pushes its packets to the Worker and texts the tracking link to the chosen contacts (or the cyclist shares it by hand); every 30 s the follower's browser fetches the packets it does not have yet, then computes the stats; the administrator acts on D1 through the Wrangler CLI.

## Design rules

- **The phone measures, the server stores, the page computes.** The Worker validates, stores and serves packets, with no computation. Adding a stat only touches the page.
- **One row per packet.** Each upload (about 15 points every 30 s) becomes one row of raw JSON. A 4-hour ride is about 480 rows and a few hundred KB.
- **Incremental reads.** The page loads existing packets once, then only those more recent than the last one received.
- **Idempotent uploads.** A packet is identified by the time of its first point; unique key (ride, time) and `INSERT OR IGNORE`: a packet resent after a network drop does not create a duplicate.
- **Offline-first on the app side.** Each packet is written locally, then deleted once acknowledged by the server.
- **Secrets out of the code.** Tokens hashed in the database; instance-specific values (Google client ID, server
  address, signing key) in `caroule.properties`, never committed.

## Data model

| Table | Main columns | Notes |
| --- | --- | --- |
| user | id, email, first_name, created_at | Created with the admin script; email identifies the user, first_name is shown to followers |
| token | token_hash, user_id, created_at | API tokens (SHA-256 hashes); several per user allowed |
| ride | id, user_id, type, started_at, ended_at | id = 128 random bits, also the share link; type = cycling, running or walking (US16); empty ended_at = in progress |
| track_point_packet | ride_id, t, received_at, points (JSON: `{t, lat, lon, acc, alt}` per point, `alt` only when measured) | Primary key (ride_id, t), t = time of the first point; one row per upload |

Scheduled jobs (`server/src/jobs/`), run by a Cron Trigger twice a day: `end-forgotten-rides` ends the rides
still in progress 12 h after their start (US10), `purge-old-rides` deletes the rides ended more than 7 days ago,
their packets with them by `ON DELETE CASCADE` (US13).

## API

Reference: [api.md](api.md).

| Method | Route | Auth | Purpose |
| --- | --- | --- | --- |
| POST | /api/auth/google | Google ID token | Sign in with Google: returns a new API token |
| GET | /api/users/me | API token | Current user; checked by the app at launch |
| POST | /api/rides | API token | Starts a ride, returns its id and tracking URL |
| POST | /api/rides/:id/track-point-packets | API token | Receives a packet of points |
| POST | /api/rides/:id/stop | API token | Ends the ride |
| GET | /s/:rideId | Ride id in URL | Tracking page |
| GET | /app | None | Download page of the app; the APK is `/app/caroule.apk`, its version `/app/version.json` |
| GET | /api/view/:rideId?after=&lt;t&gt; | Ride id in URL | Ride state and packets more recent than after |

## Stats computation

- **Where**: in JavaScript on the tracking page, from the raw points received. The server computes nothing.
- **Start**: timestamp of the first point.
- **Distance**: sum of haversine distances between consecutive points, ignoring points with accuracy worse than 30 m; no speed filter.
- **Average speed**: distance divided by elapsed time (stops included).
- **Elevation gain** (US15): from the barometric altitudes of all the points, whatever their GPS accuracy, a
  climb counting once it reaches 3 m; a dash when the ride has no altitude.
- **Latest news**: time of the last point, with a visible alert after 5 min without a new packet.
- Thresholds are starting values, to be tuned on real rides. 7,200 points are computed instantly in a browser.

## Security

- User token of 32 random bytes, sent as `Authorization: Bearer`, stored as SHA-256.
- Ride ids of 128 random bits, used as share links; no sequential id is exposed publicly.
- HTTPS enforced by Cloudflare; no CORS, unnecessary for a native app.
- Only the e-mail addresses declared by the administrator can sign in (Google sign-in, US14).
