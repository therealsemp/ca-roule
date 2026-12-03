// Deploys the server to Cloudflare from caroule.properties (written by tools/setup.ts, which runs this script too):
// applies the database migrations, deploys the Worker with the Google client ID, then stores the Worker's address
// in caroule.properties. The first time, there is no database yet: `wrangler deploy` creates it, then the
// migrations create its tables.
//
//   node tools/deploy.ts      (or `npm run deploy` from server/)
import { execFileSync, spawnSync } from "node:child_process";
import { readFileSync, writeFileSync } from "node:fs";
import { join } from "node:path";
import { ROOT, readProperties, updateProperties } from "./caroule-properties.ts";

const SERVER = join(ROOT, "server");
const WRANGLER_CONFIG = join(SERVER, "wrangler.jsonc");
const DATABASE = "caroule";
const wranglerConfig = readFileSync(WRANGLER_CONFIG, "utf8");
/** The Worker's name, the first "name" of wrangler.jsonc: the first part of its workers.dev address. */
const WORKER = /"name"\s*:\s*"([^"]+)"/.exec(wranglerConfig)?.[1];

const properties = readProperties();
if (!properties.googleWebClientId || !properties.cloudflareAccountId) {
  console.error("caroule.properties is missing or incomplete: run `node tools/setup.ts` first.");
  process.exit(1);
}
const env = { ...process.env, CLOUDFLARE_ACCOUNT_ID: properties.cloudflareAccountId };

function wrangler(...args: string[]): void {
  execFileSync("npx", ["wrangler", ...args], { cwd: SERVER, env, stdio: "inherit" });
}

const migrate = () => wrangler("d1", "migrations", "apply", "DB", "--remote", "--force");
const deploy = () => {
  try {
    wrangler("deploy", "--var", `GOOGLE_CLIENT_ID:${properties.googleWebClientId}`);
  } finally {
    // When it creates the database, wrangler writes its ID into wrangler.jsonc (and reformats it): the ID belongs to
    // this instance and must not be committed, and wrangler finds the database by its name anyway.
    writeFileSync(WRANGLER_CONFIG, wranglerConfig);
  }
};

const info = spawnSync("npx", ["wrangler", "d1", "info", DATABASE], { cwd: SERVER, env, encoding: "utf8" });
if (info.status === 0) {
  // Schema first, so that the new code never runs on an old schema.
  migrate();
  deploy();
} else if (/Couldn't find/.test(info.stdout + info.stderr)) {
  console.log(`No database "${DATABASE}" yet: the deployment creates it, then the migrations create its tables.`);
  deploy();
  migrate();
} else {
  console.error(info.stdout + info.stderr);
  console.error("Cannot reach the Cloudflare account: run `node tools/setup.ts`.");
  process.exit(1);
}

/** The Worker's address: https://<worker name>.<the account's workers.dev subdomain>.workers.dev. */
async function workerUrl(): Promise<string> {
  const { token } = JSON.parse(
    execFileSync("npx", ["wrangler", "auth", "token", "--json"], { cwd: SERVER, env, encoding: "utf8" }),
  ) as { token?: string };
  const response = await fetch(
    `https://api.cloudflare.com/client/v4/accounts/${properties.cloudflareAccountId}/workers/subdomain`,
    { headers: { Authorization: `Bearer ${token}` } },
  );
  const { result } = (await response.json()) as { result?: { subdomain?: string } };
  if (!result?.subdomain) throw new Error(`No workers.dev subdomain (HTTP ${response.status})`);
  return `https://${WORKER}.${result.subdomain}.workers.dev`;
}

const serverUrl = await workerUrl();
updateProperties({ serverUrl });
console.log(`\nDeployed: ${serverUrl}`);
