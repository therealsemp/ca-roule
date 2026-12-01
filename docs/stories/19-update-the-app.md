# US19 — Update the app

**Role:** Cyclist

**Status:** not started.

As a cyclist, I want the app to tell me when a new version is available and let me install it in one tap,
since it does not come from the Play Store.

## Acceptance criteria

- Each deployment publishes, next to the APK (US18), a version file (e.g. `/app/version.json`) with the version
  number, the version name and the APK URL. The version number always increases (e.g. commit count or
  timestamp), otherwise Android refuses to install over the current app.
- The app checks it at launch, never during a ride. If a newer version exists, it shows "Nouvelle version
  disponible" with a button that downloads the APK and opens the Android installer (the user confirms; no silent
  update outside a store).
- The server can require a minimum app version: an older app shows "Mise à jour requise" with the update button
  instead of failing in the middle of a ride. Otherwise the API stays compatible with the versions in use.

## Notes

- Opening the APK URL in the browser is the simplest first version; downloading and installing from the app
  needs an extra permission (`REQUEST_INSTALL_PACKAGES`).
- No hash needed to check the download: HTTPS protects it and Android checks the update is signed with the same
  key.
