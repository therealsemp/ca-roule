// The version of the app built now (US19), shared by tools/deploy.ts and tools/publish-local-app.ts. The number
// always increases, as Android requires for an update: the minutes since 2020-01-01. The name says when and from
// which commit: "2026.12.03 (1b96611)".
import { execFileSync } from "node:child_process";
import { ROOT } from "./caroule-properties.ts";

export interface AppVersion {
  versionCode: number;
  versionName: string;
}

export function appVersion(): AppVersion {
  const now = new Date();
  const commit = execFileSync("git", ["rev-parse", "--short", "HEAD"], { cwd: ROOT, encoding: "utf8" }).trim();
  const date = [now.getFullYear(), now.getMonth() + 1, now.getDate()].map((n) => String(n).padStart(2, "0")).join(".");
  return { versionCode: Math.floor((now.getTime() - Date.UTC(2020, 0, 1)) / 60_000), versionName: `${date} (${commit})` };
}

/** The content of /app/version.json for [version] (docs/api.md), read by the installed apps to offer the update. */
export function versionJson({ versionCode, versionName }: AppVersion): string {
  return JSON.stringify({ versionCode, versionName, apkUrl: "/app/caroule.apk" }) + "\n";
}
