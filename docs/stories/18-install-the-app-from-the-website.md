# US18 — Install the app from the website

**Role:** Cyclist

**Status:** done.

As a cyclist, I want to download the app from the website and have it already set up for the right server, so
that I have nothing to configure except signing in (US14). I can also send the download link to a friend.

## Acceptance criteria

- The deployment (`tools/deploy.ts`) builds the release APK with the server address built in, signs it and
  publishes it on the website along with the Worker (`/app/caroule.apk`): one deployment = one site and its app.
- A download page (`/app`) has a button to get the APK. It explains the one-time Android steps: allow the browser to install apps, and the "unknown app" or
  Play Protect warning.
- The installed app talks to its server with nothing to enter (no settings since US14). Development builds still
  point to another server (local server by default, `-PserverUrl=…`).
- Signing in with Google is the only step after installing.

## Notes

- The release APK is always signed with the same key, created by `node tools/setup.ts` and kept with its
  password in `caroule.properties` (the keystore in base64): one text file, not committed, to back up (a password
  manager's secure note): an APK
  signed with another key cannot update the app (uninstall needed, local data lost).
- Google sign-in needs a second Android client in the Google Cloud project, with the SHA-1 of the release key
  (shown by `node tools/setup.ts`).
- The release build is shrunk by R8 (3 MB instead of 31 MB): a Cloudflare static file may weigh at most 25 MiB.
- The version number stays 1 until US19 (update the app).
