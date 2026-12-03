// Sets up an instance of Ça roule, from the repository root, in one go: Cloudflare sign-in, Google client ID,
// deployment, local database, map. Explains each step and what to do in the services' dashboards.
// Writes caroule.properties (read by the deployment and the Android build) and server/.dev.vars (read by
// `npm run dev`), both not committed. Can be run again at any time: every step keeps what is already done, and
// Enter keeps the value in brackets.
//
//   node tools/setup.ts
import { execFileSync, spawnSync } from "node:child_process";
import { existsSync, readFileSync, writeFileSync } from "node:fs";
import { homedir } from "node:os";
import { join } from "node:path";
import { createInterface } from "node:readline/promises";
import { ROOT, readProperties, updateProperties } from "./caroule-properties.ts";

const SERVER = join(ROOT, "server");
const DEV_VARS = join(SERVER, ".dev.vars");
const ANDROID_PACKAGE = "app.caroule";

async function ask(question: string, pattern: RegExp, proposed = ""): Promise<string> {
  while (true) {
    // One interface per question: wrangler, run between questions, reads the terminal too.
    const readline = createInterface({ input: process.stdin, output: process.stdout });
    const answer = (await readline.question(`${question}${proposed ? ` [${proposed}]` : ""}: `)).trim() || proposed;
    readline.close();
    if (pattern.test(answer)) return answer;
    console.log("  Invalid value.");
  }
}

function step(title: string, explanation: string): void {
  console.log(`\n=== ${title} ===\n${explanation}\n`);
}

function run(command: string, args: string[], env: NodeJS.ProcessEnv = process.env): void {
  execFileSync(command, args, { cwd: SERVER, env, stdio: "inherit" });
}

/** The Cloudflare accounts wrangler is signed in to, or null if it is not signed in. */
function cloudflareAccounts(): { id: string; name: string }[] | null {
  const whoami = spawnSync("npx", ["wrangler", "whoami", "--json"], { cwd: SERVER, encoding: "utf8" });
  if (whoami.status !== 0) return null;
  return (JSON.parse(whoami.stdout) as { accounts: { id: string; name: string }[] }).accounts;
}

/** SHA-1 of this machine's debug signing key, or null if there is none yet or no keytool. */
function debugKeySha1(): string | null {
  const keystore = join(homedir(), ".android", "debug.keystore");
  if (!existsSync(keystore)) return null;
  const keytool = process.env.JAVA_HOME ? join(process.env.JAVA_HOME, "bin", "keytool") : "keytool";
  const list = spawnSync(keytool, ["-list", "-v", "-keystore", keystore, "-alias", "androiddebugkey", "-storepass", "android"], {
    encoding: "utf8",
  });
  return /SHA1:\s*(\S+)/.exec(list.stdout ?? "")?.[1] ?? null;
}

let properties = readProperties();
console.log("Setup of Ça roule. Run it again at any time: what is done is kept.");

step("1. Server dependencies", "npm packages of server/ (wrangler, the Cloudflare tool used below).");
if (existsSync(join(SERVER, "node_modules"))) console.log("Already installed.");
else run("npm", ["install"]);

step(
  "2. Cloudflare",
  `The server runs on Cloudflare (free plan, no payment card). Create an account at
https://dash.cloudflare.com/sign-up if you have none: nothing else to create in the dashboard,
the deployment below does it all.`,
);
let accounts = cloudflareAccounts();
if (accounts) {
  console.log("Already signed in.");
} else {
  await ask("Press Enter to sign in (opens the browser; if it does not, open the address shown)", /^/);
  run("npx", ["wrangler", "login"]);
  accounts = cloudflareAccounts();
  if (!accounts) throw new Error("Not signed in to Cloudflare.");
}
let account = accounts[0];
if (accounts.length > 1) {
  accounts.forEach((a, index) => console.log(`  ${index + 1}. ${a.name}`));
  const current = accounts.findIndex((a) => a.id === properties.cloudflareAccountId) + 1;
  account = accounts[Number(await ask("Account to deploy to", new RegExp(`^[1-${accounts.length}]$`), current ? String(current) : "")) - 1];
}
if (!account) throw new Error("No Cloudflare account.");
console.log(`Account: ${account.name}`);
properties = updateProperties({ cloudflareAccountId: account.id });

const sha1 = debugKeySha1();
step(
  "3. Google sign-in",
  `The app signs cyclists in with their Google account. This needs a Google Cloud project (free) with two
"OAuth clients"; docs/setup/google-cloud.md shows where to click. You will need:
  - for the Android client: package ${ANDROID_PACKAGE}, and the SHA-1 of the key that signs the app,
    ${sha1 ? `on this machine: ${sha1}` : "unknown yet: build the app once (cd android && ./gradlew assembleDebug), then run this setup again"};
  - the cyclists' Google addresses as "test users".
Then copy here the Client ID of the Web client.`,
);
const googleWebClientId = await ask("Client ID of the Web client", /^[\w-]+\.apps\.googleusercontent\.com$/, properties.googleWebClientId);
properties = updateProperties({ googleWebClientId });
// .dev.vars: only GOOGLE_CLIENT_ID is ours, other lines are kept.
const devVars = existsSync(DEV_VARS) ? readFileSync(DEV_VARS, "utf8").split("\n").filter((l) => l && !l.startsWith("GOOGLE_CLIENT_ID=")) : [];
writeFileSync(DEV_VARS, [...devVars, `GOOGLE_CLIENT_ID=${googleWebClientId}`].join("\n") + "\n");

step("4. Deployment", "Database (created the first time, in the EU), its tables, then the server.");
run("node", [join(ROOT, "tools", "deploy.ts")]);
properties = readProperties();

step("5. Local database", "For `npm run dev`, on this machine (server/.wrangler/).");
run("npx", ["wrangler", "d1", "migrations", "apply", "DB", "--local", "--force"]);

const domain = new URL(properties.serverUrl).host;
step(
  "6. Map",
  `The tracking page draws its map with Stadia Maps (free, no key). On the deployed site, Stadia only
serves authorised domains: create an account at https://client.stadiamaps.com/signup/, a "property",
and under Authentication add the domain:
  ${domain}
(docs/setup/stadia-maps.md). Without it, the trace shows on a grey background.`,
);

console.log(`=== Done ===
Server: ${properties.serverUrl}
Next:
  - declare the cyclists (their Google address, also a test user of the Google project), from server/:
    npm run admin -- create-user <email> <first name> --remote   (deployed server; without --remote: local one)
  - local server: cd server && npm run dev (restart it if it runs)
  - app on the emulator: tools/emulator.sh
  - app for the deployed server: cd android && ./gradlew -PserverUrl=${properties.serverUrl} assembleDebug`);
