# Ça roule — API

Contract between the Android app and the server. All timestamps are milliseconds since the Unix epoch (UTC).

JSON attribute names that repeat for every item (points, packets) are kept as short as possible to save space: `t`, `lat`, `lon`, `acc`, `alt`, `p`. Fields sent once (`startedAt`, `shareUrl`…) keep readable names. Code, SQL and URLs use full names (`TrackPointPacket`, `track_point_packet`, `/track-point-packets`).

## Authentication

App routes (`/api/users/…`, `/api/rides/…`) require one of the user's API tokens, given to the app when the cyclist
signs in with Google (`POST /api/auth/google`):

```
Authorization: Bearer <token>
```

A missing or unknown token returns `401 {"error": "unauthorized"}`.

Public routes (`/s/…`, `/api/view/…`, `/app`) need no token: the ride id in the URL is random and unguessable (128 bits), it acts as the secret.

## TrackPoint

A GPS fix, as a JSON object:

```json
{ "t": 1764264003000, "lat": 45.0001, "lon": 5.0002, "acc": 4.5, "alt": 212.4 }
```

| Field | Type | Rule |
| --- | --- | --- |
| `t` | integer | Time of the fix, ms since epoch, > 0 |
| `lat` | number | Latitude, -90 to 90 |
| `lon` | number | Longitude, -180 to 180 |
| `acc` | number, null or absent | Horizontal accuracy radius in metres, ≥ 0; null or absent if unknown |
| `alt` | number, null or absent | Altitude in metres from the phone's barometer (US15); only its variations are meaningful. Absent if the phone has no barometer. The server stores it only when it is a number, and returns it only then |

Unknown fields are ignored and not stored, so new optional fields can be added without breaking older servers.

## TrackPointPacket

Points are uploaded in packets (about every 30 s). A packet is identified within its ride by **the time of its earliest point** (`t`):
- resending a packet after a network error is harmless: a packet with the same `t` is already stored, the resend is ignored;
- the tracking page reads "the packets after time X".

The app must send its packets in chronological order, one at a time.

As JSON, a packet is `{"p": [TrackPoint, …]}`: `p` holds its points (JSON names are kept short, see below).

## App routes

### `POST /api/auth/google`

Signs in with Google (US14): exchanges a Google ID token for a new API token. No API token needed. The Google ID
token is the one the app gets from "Sign in with Google" (Credential Manager), issued for the Web client of the
Google Cloud project (the `GOOGLE_CLIENT_ID` variable of the Worker, set from `caroule.properties`, see
`setup/google-cloud.md`).

```json
{ "googleIdToken": "eyJhbGciOiJSUzI1NiIs…" }
```

The server checks the token's signature with Google's public keys, its issuer, audience and expiry, and that its
e-mail is verified, then looks the e-mail up among the users declared by the admin.

| Response | Meaning |
| --- | --- |
| `201 {"token": "…", "user": {"id": 1, "email": "camille@example.com", "firstName": "Camille"}}` | New API token (43 characters), stored as a hash; the user's other tokens still work (one per phone). |
| `400 {"error": "invalid_request", "message": "googleIdToken is required"}` | Body invalid. |
| `401 {"error": "invalid_google_id_token"}` | Not a valid Google ID token for this app. |
| `403 {"error": "unknown_email"}` | The e-mail is not declared (`npm run admin -- create-user`). |

### `GET /api/users/me`

The current user. Used by the app at launch to check its token and refresh the first name.

`200 {"id": 1, "email": "camille@example.com", "firstName": "Camille"}`

### `POST /api/rides`

Starts a ride.

```json
{ "type": "running" }
```

| Field | Type | Rule |
| --- | --- | --- |
| `type` | string | The ride type (US16): `cycling`, `running` or `walking`. Optional: no body, or no `type`, starts a `cycling` ride (apps released before US16 send none) |

`201`
```json
{ "id": "9JC994w0PC47oY8OuLjiMQ", "shareUrl": "https://…/s/9JC994w0PC47oY8OuLjiMQ", "startedAt": 1764264000000 }
```

`shareUrl` is the link to send to followers. Unknown type: `400 {"error": "invalid_ride_type"}`.

### `POST /api/rides/:id/track-point-packets`

Sends a packet of 1 to 1000 points.

```json
{ "p": [{ "t": 1764264003000, "lat": 45.0001, "lon": 5.0002, "acc": 4.5 }, { "t": 1764264006000, "lat": 45.0003, "lon": 5.0004, "acc": null }] }
```

| Response | Meaning |
| --- | --- |
| `204` | Stored, or already stored (resend). |
| `400 {"error": "invalid_track_point_packet", "message": "…"}` | Body invalid. |
| `404 {"error": "ride_not_found"}` | Unknown ride, or ride of another user. |
| `409 {"error": "ride_ended"}` | The ride is already stopped. |

### `POST /api/rides/:id/stop`

Ends the ride. No body. Stopping an already stopped ride is harmless and returns the original end time.

`200 {"id": "…", "endedAt": 1764270000000}` — `404` as above.

## Public routes

### `GET /s/:rideId`

Tracking page (HTML). It polls the route below every 30 s and computes the stats in the browser.

### `GET /app`

Download page of the app (HTML, US18): a button to `/app/caroule.apk`, the release APK built by each deployment
for this server, and the Android install steps.

### `GET /app/version.json`

The version of the app published with the APK (US19), a static file written by each deployment, read by the app
at launch to offer the update. No token. 404 when no app was deployed (local server).

```json
{ "versionCode": 3567120, "versionName": "2026.12.03 (1b96611)", "apkUrl": "/app/caroule.apk" }
```

| Field | Type | Rule |
| --- | --- | --- |
| `versionCode` | integer | Android version code of the APK: minutes since 2020-01-01 at the last commit that changed the app, so it increases with each new version |
| `versionName` | string | Shown to people: build date and commit |
| `apkUrl` | string | Address of the APK, from the server's root |

### `GET /api/view/:rideId?after=<t>`

Ride state and the packets whose `t` is greater than `after` (all packets if omitted), oldest first.

```json
{
  "cyclist": "Camille",
  "type": "cycling",
  "startedAt": 1764264000000,
  "endedAt": null,
  "packets": [{ "t": 1764264003000, "p": [{ "t": 1764264003000, "lat": 45.0001, "lon": 5.0002, "acc": 4.5 }] }]
}
```

`type` is the ride type given at start (`cycling`, `running` or `walking`). `endedAt` is `null` while the ride is
in progress. Unknown ride: `404 {"error": "ride_not_found"}`.
