# US14 — Sign in with Google

**Role:** Cyclist

**Status:** not started.

As a cyclist, I want to sign in once in the app with my Google account, so that I get my API token without having to copy it by hand.

## Acceptance criteria

- The administrator only declares the cyclist's e-mail address on the server; no token to hand over.
- In the app, "Sign in with Google" (Android Credential Manager) returns a Google ID token.
- The app sends it to the server, which checks its signature with Google's public keys and looks up the e-mail in the `user` table.
- If the e-mail is known, the server creates an API token (new row in the `token` table) and returns it; the app stores it and uses it as today.
- If the e-mail is unknown, the app shows a clear error.

## Notes

- Requires a Google Cloud project with an OAuth client ID for the Android app.
- The separate `token` table already allows several tokens per user (one per phone).
