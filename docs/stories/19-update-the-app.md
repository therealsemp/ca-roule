# US19 — Update the app

**Role:** Cyclist

**Status:** done.

As a cyclist, I want the app to tell me when a new version is available and let me install it in one tap,
since it does not come from the Play Store.

## Acceptance criteria

- Each deployment (`tools/deploy.ts`) numbers the app after the last commit that changed `android/`: the minutes
  since 2020-01-01 at that commit (`versionCode`), so a new version always has a higher number, otherwise Android
  refuses to install over the current app. The version name is the date and the commit: `2026.12.03 (1b96611)`.
  A deployment without any change to the app keeps its version: the installed apps offer no update.
  Development builds keep version 1.
- The deployment refuses to run with uncommitted changes, so that the commit in the version name is the code
  deployed.
- Each deployment publishes, next to the APK (US18), `/app/version.json`: the version number, the version name
  and the APK address.
- Once per launch, the app reads it in the background, without delaying the home screen. If the
  published version is newer, the home screen shows a discreet line below the start button, "Nouvelle version
  disponible · Mettre à jour": no dialog, nothing moves the start button. Without network, or without the file
  (local server), nothing is shown.
- "Mettre à jour" opens the APK address in the browser, which downloads it; the cyclist opens it as for the first
  install (US18). Android installs it over the app, keeping its data, since it is signed with the same key.

## Notes

- Opening the APK in the browser is the simplest version: the browser may already install apps since the first
  install. Downloading and installing from the app would need an extra permission (`REQUEST_INSTALL_PACKAGES`).
- No hash needed to check the download: HTTPS protects it and Android checks the update is signed with the same
  key.
- Set aside (`docs/open-questions.md`): a minimum version required by the server, a changelog shown in the app,
  showing the update more visibly after a ride. No git tags or GitHub releases: the repository is shared by
  instances that each deploy when they want, and the app is distributed from `/app`.
