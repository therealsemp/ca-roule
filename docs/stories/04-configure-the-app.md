# US4 — Configure the app

**Role:** Cyclist

As a cyclist, I want to enter the server URL and my personal token once.

## Acceptance criteria

- The token is stored encrypted on the phone.
- A "Test connection" button confirms that the token is valid.
- Saving checks the connection first: invalid settings are not saved. The first name returned by the server is
  kept and shown on the home screen ("Ça roule, Julien ?").
