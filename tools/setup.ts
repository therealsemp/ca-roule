// Sets up the configuration of an instance of Ça roule, from the repository root: Cloudflare sign-in, app signing
// key, Google client ID. Explains each step and what to do in the services' dashboards. Writes caroule.properties
// (read by tools/deploy.ts and the Android build) and server/.dev.vars (read by `npm run dev`), both not committed.
// Deploys nothing: tools/deploy.ts does. Can be run again at any time: every step keeps what is already done, and
// Enter keeps the value in brackets.
//
//   node tools/setup.ts
import { execFileSync, spawnSync } from "node:child_process";
import { existsSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import { randomBytes } from "node:crypto";
import { homedir, tmpdir } from "node:os";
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

const KEYTOOL = process.env.JAVA_HOME ? join(process.env.JAVA_HOME, "bin", "keytool") : "keytool";

/** Runs [use] with a throwaway file path, deleted afterwards. */
function withTemporaryFile<T>(use: (file: string) => T): T {
  const directory = mkdtempSync(join(tmpdir(), "caroule-"));
  try {
    return use(join(directory, "keystore.p12"));
  } finally {
    rmSync(directory, { recursive: true, force: true });
  }
}

/** SHA-1 of a signing key, or null if its keystore does not exist (yet). */
function keySha1(keystore: string, alias: string, password: string): string | null {
  if (!existsSync(keystore)) return null;
  const list = spawnSync(KEYTOOL, ["-list", "-v", "-keystore", keystore, "-alias", alias, "-storepass", password], { encoding: "utf8" });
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

step(
  "3. App signing key",
  `The app offered on the website is signed with a key of yours. Always the same one: an app signed with
another key cannot update the installed app.`,
);
if (properties.androidKeystoreBase64) {
  console.log("Already created.");
} else {
  // The keystore is kept in caroule.properties, base64-encoded: the whole instance is one text file to back up.
  const password = randomBytes(18).toString("base64url");
  const keystoreBase64 = withTemporaryFile((keystore) => {
    execFileSync(KEYTOOL, [
      "-genkeypair", "-keystore", keystore, "-storetype", "PKCS12", "-storepass", password,
      "-alias", "caroule", "-keyalg", "RSA", "-keysize", "2048", "-validity", "10000", "-dname", "CN=Ca roule",
    ], { stdio: "ignore" });
    return readFileSync(keystore).toString("base64");
  });
  properties = updateProperties({ androidKeystoreBase64: keystoreBase64, androidKeystorePassword: password });
  console.log("Created, in caroule.properties.");
}
console.log(`Back up caroule.properties outside the repository (a secure note of a password manager, for example):
it is not committed, and it holds the key.`);

const debugSha1 = keySha1(join(homedir(), ".android", "debug.keystore"), "androiddebugkey", "android");
const releaseSha1 = withTemporaryFile((keystore) => {
  writeFileSync(keystore, Buffer.from(properties.androidKeystoreBase64, "base64"));
  return keySha1(keystore, "caroule", properties.androidKeystorePassword);
});
step(
  "4. Google sign-in",
  `The app signs cyclists in with their Google account. This needs a Google Cloud project (free) with
"OAuth clients"; docs/setup/google-cloud.md shows where to click. You will need:
  - two Android clients (a client takes one SHA-1 only), both with package ${ANDROID_PACKAGE}:
      the public Android app, the one cyclists install: SHA-1 ${releaseSha1}
      the Android app of your development builds: ${debugSha1 ? `SHA-1 ${debugSha1}` : "unknown yet: build the app once (cd android && ./gradlew assembleDebug), then run this setup again"}
  - the cyclists' Google addresses as "test users".
Then copy here the Client ID of the Web client.`,
);
const googleWebClientId = await ask("Client ID of the Web client", /^[\w-]+\.apps\.googleusercontent\.com$/, properties.googleWebClientId);
properties = updateProperties({ googleWebClientId });
// .dev.vars: only GOOGLE_CLIENT_ID is ours, other lines are kept.
const devVars = existsSync(DEV_VARS) ? readFileSync(DEV_VARS, "utf8").split("\n").filter((l) => l && !l.startsWith("GOOGLE_CLIENT_ID=")) : [];
writeFileSync(DEV_VARS, [...devVars, `GOOGLE_CLIENT_ID=${googleWebClientId}`].join("\n") + "\n");

console.log(`
=== Done ===
Configuration written to caroule.properties: back it up (a secure note of a password manager, for example).
Next: node tools/deploy.ts   (builds the app, deploys the server and its database)`);
