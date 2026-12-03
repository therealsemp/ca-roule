// Deploys this instance from caroule.properties (written by tools/setup.ts): builds
// the release app for the server's address and puts it on the website (/app/caroule.apk, US18), applies the
// database migrations, then deploys the Worker with the Google client ID. One deployment = the site and its app.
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

/** Builds the signed release app for [serverUrl] and puts it in the website's files. */
function buildApp(serverUrl: string): void {
  console.log(`Building the app for ${serverUrl}…`);
  execFileSync("./gradlew", ["-q", `-PserverUrl=${serverUrl}`, "assembleRelease"], { cwd: ANDROID, stdio: "inherit" });
  mkdirSync(join(SERVER, "public", "app"), { recursive: true });
  copyFileSync(
    join(ANDROID, "app", "build", "outputs", "apk", "release", "app-release.apk"),
    join(SERVER, "public", "app", "caroule.apk"),
  );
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
