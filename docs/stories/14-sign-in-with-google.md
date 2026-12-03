# US14 — Sign in with Google

**Role:** Cyclist

**Status:** done; sign-in checked on the emulator with the Google Cloud project (`docs/setup/google-cloud.md`).

As a cyclist, I want to sign in once in the app with my Google account, so that I get my API token without having to copy it by hand.

## Acceptance criteria

- The administrator only declares the cyclist's e-mail address on the server; no token to hand over.
- In the app, "Sign in with Google" (Android Credential Manager) returns a Google ID token.
- The app sends it to the server, which checks its signature with Google's public keys and looks up the e-mail in the `user` table.
- If the e-mail is known, the server creates an API token (new row in the `token` table) and returns it; the app stores it and uses it as today.
- If the e-mail is unknown, the app shows a clear error.
- The app is usable only once signed in: without an account on the phone, it opens on the sign-in screen. The
  settings screen (server URL and token, US4) is gone: the server address is fixed at build time
  (`-PserverUrl=…`, default `http://localhost:8787`). No sign-out.
- At launch, with an account on the phone, the home screen shows a spinner instead of the contacts and the start
  button while the server checks the token (`GET /api/users/me`, 10 s at most):
  - accepted: the home screen, with the first name refreshed;
  - refused: the token is forgotten and the sign-in screen shows;
  - server unreachable: the home screen anyway (starting a ride needs the server and will say so);
  - during a ride, nothing is checked.
- A token refused when starting a ride: "Se reconnecter" leads to the sign-in screen. During a ride: "Jeton
  refusé", packets are kept and retried at each send.
- The admin script no longer gives tokens to cyclists: `create-user` only declares the address,
  `revoke-tokens` signs the user out of all their phones; `create-token` remains for the developer's scripts
  (`tools/replay-gpx.ts`).

## Notes

- Requires a Google Cloud project with two OAuth clients (Web for the server, Android for the app):
  `docs/setup/google-cloud.md`.
- The separate `token` table already allows several tokens per user (one per phone); naming them per phone is an
  idea (`docs/ideas.md`).
