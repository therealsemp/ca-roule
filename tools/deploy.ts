// Deploys this instance from caroule.properties (written by tools/setup.ts): builds
// the release app for the server's address and puts it on the website (/app/caroule.apk, US18) with its version
// (/app/version.json, US19), applies the database migrations, then deploys the Worker with the Google client ID.
// One deployment = the site and its app. Refuses to run with uncommitted changes: the app's version names the commit.
// The first time, there is no database yet: `wrangler deploy` creates it, then the migrations create its tables.
//
//   node tools/deploy.ts      (or `npm run deploy` from server/)
import { execFileSync, spawnSync } from "node:child_process";
import { copyFileSync, mkdirSync, readFileSync, writeFileSync } from "node:fs";
import { join } from "node:path";
import { ROOT, readProperties, updateProperties } from "./caroule-properties.ts";

const SERVER = join(ROOT, "server");
const ANDROID = join(ROOT, "android");
const WRANGLER_CONFIG = join(SERVER, "wrangler.jsonc");
const DATABASE = "caroule";
const wranglerConfig = readFileSync(WRANGLER_CONFIG, "utf8");
/** The Worker's name, the first "name" of wrangler.jsonc: the first part of its workers.dev address. */
const WORKER = /"name"\s*:\s*"([^"]+)"/.exec(wranglerConfig)?.[1];

const properties = readProperties();
if (!properties.googleWebClientId || !properties.cloudflareAccountId || !properties.androidKeystoreBase64) {
  console.error("caroule.properties is missing or incomplete: run `node tools/setup.ts` first.");
  process.exit(1);
}
if (execFileSync("git", ["status", "--porcelain"], { cwd: ROOT, encoding: "utf8" }).trim()) {
  console.error("Uncommitted changes: commit them first, the app's version names the commit it is built from.");
  process.exit(1);
}
const env = { ...process.env, CLOUDFLARE_ACCOUNT_ID: properties.cloudflareAccountId };

function wrangler(...args: string[]): void {
  execFileSync("npx", ["wrangler", ...args], { cwd: SERVER, env, stdio: "inherit" });
}

const migrate = () => wrangler("d1", "migrations", "apply", "DB", "--remote", "--force");
const deployWorker = () => {
  try {
    wrangler("deploy", "--var", `GOOGLE_CLIENT_ID:${properties.googleWebClientId}`);
  } finally {
    // When it creates the database, wrangler writes its ID into wrangler.jsonc (and reformats it): the ID belongs to
    // this instance and must not be committed, and wrangler finds the database by its name anyway.
    writeFileSync(WRANGLER_CONFIG, wranglerConfig);
  }
};

/**
 * The Worker's address, https://<worker name>.<the account's workers.dev subdomain>.workers.dev, or null if the
 * account has no workers.dev subdomain yet (the first `wrangler deploy` of a new account registers it).
 */
async function workerUrl(): Promise<string | null> {
  const { token } = JSON.parse(
    execFileSync("npx", ["wrangler", "auth", "token", "--json"], { cwd: SERVER, env, encoding: "utf8" }),
  ) as { token?: string };
  const response = await fetch(
    `https://api.cloudflare.com/client/v4/accounts/${properties.cloudflareAccountId}/workers/subdomain`,
    { headers: { Authorization: `Bearer ${token}` } },
  );
  const { result } = (await response.json()) as { result?: { subdomain?: string } };
  return result?.subdomain ? `https://${WORKER}.${result.subdomain}.workers.dev` : null;
}

/**
 * The version of the app built now (US19). The number always increases, as Android requires for an update: the
 * minutes since 2020-01-01. The name says when and from which commit: "2026.12.03 (1b96611)".
 */
function appVersion(): { versionCode: number; versionName: string } {
  const now = new Date();
  const commit = execFileSync("git", ["rev-parse", "--short", "HEAD"], { cwd: ROOT, encoding: "utf8" }).trim();
  const date = [now.getFullYear(), now.getMonth() + 1, now.getDate()].map((n) => String(n).padStart(2, "0")).join(".");
  return { versionCode: Math.floor((now.getTime() - Date.UTC(2020, 0, 1)) / 60_000), versionName: `${date} (${commit})` };
}

/** Builds the signed release app for [serverUrl] and puts it in the website's files, with its version. */
function buildApp(serverUrl: string): void {
  const { versionCode, versionName } = appVersion();
  console.log(`Building the app ${versionName} for ${serverUrl}…`);
  execFileSync(
    "./gradlew",
    ["-q", `-PserverUrl=${serverUrl}`, `-PversionCode=${versionCode}`, `-PversionName=${versionName}`, "assembleRelease"],
    { cwd: ANDROID, stdio: "inherit" },
  );
  const appDirectory = join(SERVER, "public", "app");
  mkdirSync(appDirectory, { recursive: true });
  copyFileSync(join(ANDROID, "app", "build", "outputs", "apk", "release", "app-release.apk"), join(appDirectory, "caroule.apk"));
  // Read by the installed apps at launch, to offer the update (docs/api.md).
  writeFileSync(join(appDirectory, "version.json"), JSON.stringify({ versionCode, versionName, apkUrl: "/app/caroule.apk" }) + "\n");
}

let serverUrl = await workerUrl();
if (!serverUrl) {
  // A new account: this first deployment (without the app) registers the workers.dev subdomain.
  deployWorker();
  serverUrl = await workerUrl();
  if (!serverUrl) throw new Error("No workers.dev subdomain on the Cloudflare account.");
}
updateProperties({ serverUrl });
buildApp(serverUrl);

const info = spawnSync("npx", ["wrangler", "d1", "info", DATABASE], { cwd: SERVER, env, encoding: "utf8" });
if (info.status === 0) {
  // Schema first, so that the new code never runs on an old schema.
  migrate();
  deployWorker();
} else if (/Couldn't find/.test(info.stdout + info.stderr)) {
  console.log(`No database "${DATABASE}" yet: the deployment creates it, then the migrations create its tables.`);
  deployWorker();
  migrate();
} else {
  console.error(info.stdout + info.stderr);
  console.error("Cannot reach the Cloudflare account: run `node tools/setup.ts`.");
  process.exit(1);
}

console.log(`
=== Deployed ===
Server: ${serverUrl}
App to install, a page to send to the cyclists: ${serverUrl}/app
Map: the tracking page draws it with Stadia Maps (free, no key), which serves only authorised domains. Once, create
an account at https://client.stadiamaps.com/signup/, a "property", and under Authentication add the domain
  ${new URL(serverUrl).host}
(docs/setup/stadia-maps.md). Without it, the trace shows on a grey background.
Declare the cyclists (their Google address, also a test user of the Google project), from server/:
  npm run admin -- create-user <email> <first name> --remote`);
