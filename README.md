# LiveTrack Bike

Live tracking of a bike ride for family and friends: an Android app sends GPS positions to a Cloudflare Worker, and followers watch the ride on a map through a share link.

- Documentation: [docs/](docs/) — [description](docs/description.md), [user stories](docs/stories/README.md), [architecture](docs/architecture.md), [API](docs/api.md), [open questions](docs/open-questions.md)
- Server: [server/](server/) — Cloudflare Worker (TypeScript, Hono, D1)
- Tools: [tools/](tools/) — GPX replay to test without a phone

## Run the server locally

Requires Node.js 24+.

```sh
cd server
npm install
npm run db:migrate                 # create the local D1 database (stored in server/.wrangler/)
npm run admin -- create-user julien@example.com Julien   # prints the user's token once
npm run dev                        # http://localhost:8787
```

Replay a ride (from the repository root, in another terminal):

```sh
CAROULE_TOKEN=<token> node tools/replay-gpx.ts tools/sample.gpx --speed 20
```

The script prints the tracking page URL. `--speed 20` sends batches 20 times faster than real time.
Ctrl+C stops the ride early; `--no-stop` leaves the ride open (at the end or on Ctrl+C) to simulate a phone that
loses the network.

## Tests

```sh
cd server
npm test          # Vitest, runs in the Workers runtime with a local D1
npm run typecheck
```
