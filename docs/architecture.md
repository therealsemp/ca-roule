# LiveTrack Bike — Architecture

Guiding principle: the app sends batches of points, the Worker stores them in D1 without any computation, and the tracking page draws the track and computes the stats itself.

```mermaid
flowchart LR
    App["Android app<br/>Kotlin, GPS service<br/>points every 2 to 5 s"]
    Admin["Administrator<br/>profiles and tokens<br/>migrations, secrets"]
    subgraph CF["Cloudflare (free tier)"]
        Worker["Worker (Hono, TS)<br/>API and tracking page<br/>batch storage"]
        D1[("D1 (SQLite)<br/>users, sessions, batches<br/>private binding env.DB")]
    end
    Mail["Resend or Brevo<br/>e-mail at start"]
    Viewer["Follower's browser<br/>Leaflet + stats computation<br/>refreshes every 30 s"]

    App -- HTTPS --> Worker
    Worker -- binding --> D1
    Admin -- wrangler --> D1
    Worker --> Mail
    Mail -- e-mail with link --> Viewer
    Viewer -- polling --> Worker
```

The app pushes its batches to the Worker; every 30 s the follower's browser fetches the batches it does not have yet, then computes the stats; the administrator acts on D1 through the Wrangler CLI.

## Design rules

- **The phone measures, the server stores, the page computes.** The Worker validates, stores and serves batches, with no computation. Adding a stat only touches the page.
- **One row per batch.** Each upload (about 15 points every 30 s) becomes one row of raw JSON. A 4-hour ride is about 480 rows and a few hundred KB.
- **Incremental reads.** The page loads existing batches once, then only those whose sequence number is greater than the last one received.
- **Idempotent uploads.** The app numbers its batches; unique key (session, seq) and `INSERT OR IGNORE`: a batch resent after a network drop does not create a duplicate.
- **Offline-first on the app side.** Each batch is written locally, then deleted once acknowledged by the server.
- **Secrets out of the code.** Tokens hashed in the database, e-mail API key as a Wrangler secret.

## Data model

| Table | Main columns | Notes |
| --- | --- | --- |
| users | id, name, token_hash, recipients (JSON) | Two rows, created by hand |
| sessions | id (UUID), user_id, share_token, started_at, ended_at, end_reason, last_batch_at | Empty ended_at = in progress; end_reason = stopped or timeout (US10); last_batch_at drives the "no news" alert |
| batches | session_id, seq, received_at, points (JSON: [ts, lat, lon, accuracy] per point) | Primary key (session_id, seq); one row per upload |

A daily Cron Trigger closes sessions with no batch for 2 hours and deletes sessions that ended more than 7 days ago, along with their batches.

## API

| Method | Route | Auth | Purpose |
| --- | --- | --- | --- |
| POST | /api/sessions | User token | Creates the session, sends the e-mail, returns the id and tracking URL |
| POST | /api/sessions/:id/batches | User token | Receives a numbered batch of points |
| POST | /api/sessions/:id/stop | User token | Closes the session |
| GET | /api/me | User token | Tests the connection from the app |
| GET | /s/:shareToken | Token in URL | Tracking page for a session |
| GET | /api/view/:shareToken?after=&lt;seq&gt; | Token in URL | Session state and batches with seq greater than after |

## Stats computation

- **Where**: in JavaScript on the tracking page, from the raw points received. The server computes nothing.
- **Start**: timestamp of the first point.
- **Distance**: sum of haversine distances between consecutive points, ignoring points with accuracy worse than 30 m and jumps implying more than 80 km/h.
- **Average speed**: distance divided by elapsed time; optionally, over moving time only (above 3 km/h).
- **Latest news**: time of the last point, with a visible alert after 5 min without a new batch.
- Thresholds are starting values, to be tuned on real rides. 7,200 points are computed instantly in a browser.

## Security

- User token of 32 random bytes, sent as `Authorization: Bearer`, stored as SHA-256.
- Share tokens of 128 random bits; no sequential id is exposed publicly.
- HTTPS enforced by Cloudflare; no CORS, unnecessary for a native app.
- Optional: Cloudflare Access in front of /s/ for e-mail login.
- Privacy: hide the first and last 300 m of each ride on the public page, so as not to reveal home location.
