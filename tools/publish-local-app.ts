// Publishes a debug build of the app on the local server (`npm run dev`), as a deployment does on the real one
// (US19): builds it with a version number dated now, newer at each publication (tools/app-version.ts), then puts
// it in server/public/app/ (not committed) with its version.json. The app installed on the emulator then offers this
// update at its next launch, if it is older.
//
//   node tools/publish-local-app.ts             publish: the installed app offers the update
//   node tools/publish-local-app.ts --install   also install it on the emulator (the version to update from later)
//
// The debug builds talk to http://localhost:8787 and are signed with the debug key of this machine: the update
// installs over the app installed by tools/emulator.sh or by this script.
import { execFileSync } from "node:child_process";
import { copyFileSync, mkdirSync, writeFileSync } from "node:fs";
import { join } from "node:path";
import { parseArgs } from "node:util";
import { adb, adbPath } from "./adb.ts";
import { localAppVersion, versionJson } from "./app-version.ts";
import { ROOT } from "./caroule-properties.ts";

const { values } = parseArgs({ options: { install: { type: "boolean", default: false } } });

const version = localAppVersion();
console.log(`Building the app ${version.versionName} (version ${version.versionCode})…`);
execFileSync(
  "./gradlew",
  // Minified, as a deployed app: the local server, like Cloudflare, refuses files over 25 MiB.
  ["-q", "-Pminify", `-PversionCode=${version.versionCode}`, `-PversionName=${version.versionName}`, "assembleDebug"],
  { cwd: join(ROOT, "android"), stdio: "inherit" },
);
const apk = join(ROOT, "android", "app", "build", "outputs", "apk", "debug", "app-debug.apk");

const appDirectory = join(ROOT, "server", "public", "app");
mkdirSync(appDirectory, { recursive: true });
copyFileSync(apk, join(appDirectory, "caroule.apk"));
writeFileSync(join(appDirectory, "version.json"), versionJson(version));
console.log("Published on the local server: http://localhost:8787/app/version.json");

if (values.install) {
  // -d: a build may be older than the one installed (another branch); the debug app accepts going back.
  adb("install", "-r", "-d", adbPath(apk));
  // The app and the emulator's browser reach the local server through localhost:8787 (as tools/emulator.sh).
  adb("reverse", "tcp:8787", "tcp:8787");
  console.log("Installed on the emulator. Publish again later (without --install): the app offers that update.");
} else {
  console.log("Close and reopen the app on the emulator: it offers this version if the installed one is older.");
}
