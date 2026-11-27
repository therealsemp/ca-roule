# LiveTrack Bike — API

Contract between the Android app and the server. All timestamps are milliseconds since the Unix epoch (UTC).

## Authentication

App routes require the user's personal token, created with the admin script (`npm run admin`):

```
Authorization: Bearer <token>
```

A missing or unknown token returns `401 {"error": "unauthorized"}`.

Public routes (`/s/…`, `/api/view/…`) are authenticated by the share token in the URL.

## Point format

A point is a JSON array of four values:

```
[timestamp, latitude, longitude, accuracy]
```

| Field | Type | Rule |
| --- | --- | --- |
| timestamp | integer | ms since epoch, > 0 |
| latitude | number | -90 to 90 |
| longitude | number | -180 to 180 |
| accuracy | number or null | metres, ≥ 0; null if unknown |

## App routes

### `GET /api/me`

Checks the token ("Test connection" button).

`200 {"id": 1, "name": "Julien"}`

### `POST /api/sessions`

Starts a ride. No body.

`201`
```json
{ "id": "3f2c…-uuid", "shareUrl": "https://…/s/9JC994w0PC47oY8OuLjiMQ", "startedAt": 1764264000000 }
```

`shareUrl` is the link to send to followers.

### `POST /api/sessions/:id/batches`

Sends a batch of points. The app numbers its batches from 0 (`seq`).

```json
{ "seq": 0, "points": [[1764264003000, 45.0001, 5.0002, 4.5], [1764264006000, 45.0003, 5.0004, null]] }
```

| Response | Meaning |
| --- | --- |
| `204` | Stored. Resending a batch with an already stored `seq` also returns `204` and keeps the first version, so the app can safely retry. |
| `400 {"error": "invalid_batch", "message": "…"}` | Body invalid (1 to 1000 points per batch). |
| `404 {"error": "session_not_found"}` | Unknown session, or session of another user. |
| `409 {"error": "session_ended"}` | The session is already stopped. |

### `POST /api/sessions/:id/stop`

Ends the ride. No body. Stopping an already stopped session is harmless and returns the original end time.

`200 {"id": "…", "endedAt": 1764270000000}` — `404` as above.

## Public routes

### `GET /s/:shareToken`

Tracking page (HTML). It polls the route below every 30 s and computes the stats in the browser.

### `GET /api/view/:shareToken?after=<seq>`

Session state and the batches with `seq` greater than `after` (all batches if omitted).

```json
{
  "cyclist": "Julien",
  "startedAt": 1764264000000,
  "endedAt": null,
  "batches": [{ "seq": 0, "points": [[1764264003000, 45.0001, 5.0002, 4.5]] }]
}
```

`endedAt` is `null` while the ride is in progress. Unknown share token: `404 {"error": "session_not_found"}`.
