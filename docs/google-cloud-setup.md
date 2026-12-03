# Google Cloud setup for "Sign in with Google" (US14)

The app signs the cyclist in with Google (Android Credential Manager) and sends the Google ID token to the
server, which checks it and returns an API token. This needs a Google Cloud project with two OAuth clients. It is
free; no billing account is needed.

Client IDs are not secrets: they are written in the app and in `server/wrangler.jsonc`, and committed.

Menu names below are those of the Google Cloud console in 2026 ("Google Auth Platform"); they may move.

## 1. Create the project

1. Open <https://console.cloud.google.com/> with the Google account that will own the project.
2. Project picker (top bar) → **New project**. Name: `ca-roule`. No organisation. **Create**, then select it.

## 2. Configure the sign-in screen

1. Menu → **Google Auth Platform** → **Get started**.
2. **App information**: app name `Ça roule`, user support e-mail: yours.
3. **Audience**: **External** (the cyclists use personal Google accounts).
4. **Contact information**: your e-mail. Accept the policy, **Create**.
5. **Audience** page: leave the publishing status on **Testing** and, under **Test users**, add the Google
   address of each cyclist. In Testing, only these accounts can sign in (up to 100), which suits a closed group;
   no Google verification is needed because the app only asks for the name and e-mail (`openid`, `email`,
   `profile`).

The server keeps its own list anyway: an address must also be declared with
`npm run admin -- create-user <email> <first name>`.

## 3. Create the Web client (used by the server)

The app asks Google for an ID token *for the server*: the token's audience is this client.

1. **Google Auth Platform** → **Clients** → **Create client**.
2. Type **Web application**, name `Ça roule server`. Leave the JavaScript origins and redirect URIs empty.
3. **Create**, then copy the **Client ID** (`….apps.googleusercontent.com`).
4. Put it in:
   - `server/wrangler.jsonc`, `vars.GOOGLE_CLIENT_ID` (then `npm run types`);
   - `android/gradle.properties`, `googleWebClientId`.

## 4. Create the Android client (identifies the app)

Google only answers an app whose package name and signing certificate are registered.

1. **Clients** → **Create client**, type **Android**, name `Ça roule (debug)`.
2. Package name: `app.caroule`.
3. SHA-1 of the signing certificate. For debug builds, the debug keystore of the machine that builds the APK
   (here WSL):

   ```bash
   keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android | grep SHA1
   ```

   Each machine has its own debug keystore: a build from another machine needs its own Android client (or the
   same keystore copied over).
4. **Create**. Nothing to copy: this client is not used in the code.

The release key (US18) will need a second Android client with its own SHA-1.

## 5. Check

- On the emulator, a Google account must be signed in (Settings → Accounts), and it must be one of the test users.
- In the app, "Se connecter avec Google" shows the account picker; after choosing, the home screen greets the
  cyclist by their first name.
- Common errors:
  - no account picker, "No credentials available": no Google account on the phone, or the account is not a test
    user;
  - error 10 / "developer console is not set up correctly": wrong package name or SHA-1 in the Android client,
    or the Web client ID was used where the Android one is expected (the app must use the **Web** client ID);
  - the server answers "unknown e-mail": the address was not declared with `create-user`.

## Contributing without your own project

A developer who only works on the code can use the committed client IDs as they are. The owner of the Google
Cloud project adds, in that project:

- a second Android client (section 4) with the package `app.caroule` and the SHA-1 of the contributor's debug
  keystore;
- the contributor's Google address as a test user (section 2).

The contributor then declares that address on their own local server (`npm run admin -- create-user`) and signs
in as usual. Without these two steps, Google refuses to sign in their builds: their APK is signed with their own
debug key, which the project does not know.

## Reusing this repository

The client IDs committed here belong to the original project: running your own instance needs your own Google
Cloud project, with your own test users, your own server and an Android client for your own signing key. The
package `app.caroule` can stay: Google only refuses the same package and SHA-1 in two projects. To run your
own instance, replace:

- the Web client ID of your project (sections 1 to 4), in `server/wrangler.jsonc` (`vars.GOOGLE_CLIENT_ID`, then
  `npm run types`) and in `android/gradle.properties` (`googleWebClientId`). The Android build can also take it
  without editing the repository: `-PgoogleWebClientId=…` or your own `~/.gradle/gradle.properties`;
- in `server/wrangler.jsonc`, the Worker `name` and the D1 `database_id` of your Cloudflare account;
- the server address of the app, at build time: `-PserverUrl=https://…` (default `http://localhost:8787`);
- optionally the Android package `app.caroule` (`applicationId` in `android/app/build.gradle.kts`), so that your
  app and the original one can be installed side by side; the Android client must then use the new package name;
- for the tracking page once deployed, your own Stadia Maps account with your domain authorised (see
  `server/public/track.js`).
