# US4 — Configure the app

**Role:** Cyclist

**Status:** done. US14 (Google sign-in) and US18 (pre-configured app) will remove these settings for users.

As a cyclist, I want to enter the server URL and my personal token once.

## Acceptance criteria

- The token is stored encrypted on the phone.
- A "Tester" button checks the settings and shows "Connecté en tant que <first name>", or why it failed
  (server unreachable, refused token).
- Saving checks the connection first: invalid settings are not saved. The first name returned by the server is
  kept and shown on the home screen ("Ça roule, Julien ?").
