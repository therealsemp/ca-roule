// The version of the app (US19), shared by tools/deploy.ts and tools/publish-local-app.ts. The number must increase
// for Android to install an update: minutes since 2020-01-01. The name says when and from which commit:
// "2026.12.03 (1b96611)".
import { execFileSync } from "node:child_process";
import { ROOT } from "./caroule-properties.ts";

export interface AppVersion {
  versionCode: number;
  versionName: string;
}

/**
 * The version of a deployed app: dated by the last commit that changed `android/`, so that a deployment without any
 * change to the app keeps its version, and the installed apps offer no update. The committer date, not the author
 * date: an amended or rebased commit gets a newer one, never an older one.
 */
export function deployedAppVersion(): AppVersion {
  const [commit, seconds] = execFileSync("git", ["log", "-1", "--format=%h %ct", "--", "android/"], { cwd: ROOT, encoding: "utf8" })
    .trim()
    .split(" ");
  return appVersionAt(new Date(Number(seconds) * 1000), commit!);
}

/** The version of an app built now from the working tree (local tests): a newer one at each build. */
export function localAppVersion(): AppVersion {
  const commit = execFileSync("git", ["rev-parse", "--short", "HEAD"], { cwd: ROOT, encoding: "utf8" }).trim();
  return appVersionAt(new Date(), commit);
}

function appVersionAt(date: Date, commit: string): AppVersion {
  const day = [date.getFullYear(), date.getMonth() + 1, date.getDate()].map((n) => String(n).padStart(2, "0")).join(".");
  return { versionCode: Math.floor((date.getTime() - Date.UTC(2020, 0, 1)) / 60_000), versionName: `${day} (${commit})` };
}

/** The content of /app/version.json for [version] (docs/api.md), read by the installed apps to offer the update. */
export function versionJson({ versionCode, versionName }: AppVersion): string {
  return JSON.stringify({ versionCode, versionName, apkUrl: "/app/caroule.apk" }) + "\n";
}
