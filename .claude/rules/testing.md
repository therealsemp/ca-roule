# Testing without touching the developer's data

- Automated tests (`npm test`) run in an isolated D1 database with the migrations applied; prefer adding a test
  over checking something by hand.
- Never create, modify or delete data in the developer's local database (`server/.wrangler/state`), and never
  use the dev server they are running (port 8787), even if you clean up afterwards.
- For a manual or visual check, start your own server with a throwaway state directory, for example
  `npx wrangler dev --port 8788 --persist-to <scratch dir>`, apply the migrations with
  `npx wrangler d1 migrations apply caroule --local --persist-to <scratch dir>`, seed what you need there,
  then stop that server by its PID and delete the directory.
