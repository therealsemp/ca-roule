# US18 — Install the app from the website

**Role:** Cyclist

**Status:** not started.

As a cyclist, I want to download the app from the website and have it already set up for the right server, so
that I have nothing to configure except signing in (US14). I can also send the download link to a friend.

## Acceptance criteria

- The deployment script builds the release APK with the server URL built in, signs it and publishes it on the
  website along with the Worker: one deployment = one site and its app.
- A download page (`/app`) has a button to get the APK and a QR code to open the page from a computer. It
  explains the one-time Android steps: allow the browser to install apps, and the "unknown app" warning.
- The installed app talks to its server with no setting to enter: the server URL field is gone for users.
  Development builds can still point to another server (emulator, local server).
- With US14, signing in with Google is the only step after installing.

## Notes

- The release APK is always signed with the same key, kept and backed up outside the repository: an APK signed
  with another key cannot update the app (uninstall needed, local data lost).
- Until US14 is done, an invitation link created by the admin script (`https://…/connect#<token>`) could open
  the app and store the token (see `docs/open-questions.md`).
