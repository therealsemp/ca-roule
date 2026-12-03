# Stadia Maps setup

The tracking page draws its map with the "OSM Bright" tiles of Stadia Maps (`server/public/track.js`). They are
free and need no API key: on `localhost` they work without an account; on a deployed site, Stadia only serves
domains authorised in a Stadia Maps account. Without it, the page shows the trace on a grey background.

1. Sign up at <https://client.stadiamaps.com/signup/>. The free plan covers non-commercial use, far above what a
   few followers need.
2. In the dashboard, create a **property** (for example `Ça roule`).
3. In the property, under **Authentication**, add the site's domain, shown by `node tools/setup.ts` at its last
   step (`caroule.<your subdomain>.workers.dev`). No key to copy: Stadia recognises the domain the page
   is served from.
4. Check: open a ride's tracking page on the deployed site; the map shows. If not, the browser console shows the
   tile requests refused (401).

Menu names are those of the Stadia Maps dashboard in 2026; they may move.
