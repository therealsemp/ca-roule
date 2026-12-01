---
paths:
  - "server/public/**"
  - "server/test/**"
---

# Tracking page JavaScript (`server/public/`)

- Keep the logic out of the DOM code. Anything computed — stats, ride state, texts, formatting — goes in a pure
  ES module with no DOM, no Leaflet and no globals (`stats.js`, `ride-view.js`). `track.js` only reads the API,
  renders what those modules return, draws the map and runs the timers.
- Pure functions take what they depend on as arguments: the current time (`now`), the time zone, the data.
  Never call `Date.now()` or read the browser's settings inside them, so tests are deterministic.
- Every pure module has a Vitest file in `server/test/` (`<module>.test.ts`). A change to the page's behaviour or
  texts comes with a test change. Tests pin the time zone (`Europe/Paris`) and use fixed timestamps.
- User-facing texts are in French; code, comments and test names in English.
