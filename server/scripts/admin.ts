// Admin commands for users and their API tokens.
//
//   npm run admin -- create-user <email> <first name> [--remote]
//   npm run admin -- revoke-tokens <email> [--remote]
//   npm run admin -- create-token <email> [--remote]
//   npm run admin -- list-users [--remote]
//
// Without --remote, commands act on the local D1 database used by `wrangler dev`.
// create-user only declares the cyclist's Google address: the app gets its token by signing in with Google (US14).
// revoke-tokens signs the user out of all their phones (e.g. after losing one): they sign in with Google again.
// create-token prints a new token once (only its SHA-256 hash is stored), for the developer's scripts
// (tools/replay-gpx.ts); the app never needs one.
import { execFileSync } from "node:child_process";
import { randomToken, sha256Hex } from "../src/lib/crypto.ts";

const args = process.argv.slice(2);
const remote = args.includes("--remote");
const [command, ...params] = args.filter((a) => !a.startsWith("--"));

function sql(value: string): string {
  return `'${value.replaceAll("'", "''")}'`;
}

interface D1Result {
  results: Record<string, unknown>[];
}

/** Runs SQL through wrangler and returns the result of the first statement. */
function execute(query: string): D1Result {
  const out = execFileSync(
    "npx",
    ["wrangler", "d1", "execute", "DB", remote ? "--remote" : "--local", "--json", "--command", query],
    { encoding: "utf8", stdio: ["ignore", "pipe", "inherit"] },
  );
  const [result] = JSON.parse(out) as D1Result[];
  if (!result) throw new Error("No result from wrangler");
  return result;
}

function usage(): never {
  console.error("Usage: npm run admin -- create-user <email> <first name> [--remote]");
  console.error("       npm run admin -- revoke-tokens <email> [--remote]");
  console.error("       npm run admin -- create-token <email> [--remote]");
  console.error("       npm run admin -- list-users [--remote]");
  process.exit(1);
}

function fail(message: string): never {
  console.error(message);
  process.exit(1);
}

function requireEmail(): string {
  const email = params[0]?.trim().toLowerCase() ?? "";
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) usage();
  return email;
}

const findUserId = (email: string) => execute(`SELECT id FROM user WHERE email = ${sql(email)}`).results[0]?.id;

switch (command) {
  case "create-user": {
    const email = requireEmail();
    const firstName = params.slice(1).join(" ").trim();
    if (!firstName) usage();
    if (findUserId(email) !== undefined) fail(`User ${email} already exists.`);

    execute(`INSERT INTO user (email, first_name, created_at) VALUES (${sql(email)}, ${sql(firstName)}, ${Date.now()})`);
    console.log(`User ${email} created. They sign in to the app with this Google account.`);
    break;
  }
  case "revoke-tokens": {
    const email = requireEmail();
    const userId = findUserId(email);
    if (userId === undefined) fail(`User ${email} not found.`);

    execute(`DELETE FROM token WHERE user_id = ${Number(userId)}`);
    console.log(`The tokens of ${email} no longer work: the app asks to sign in with Google again.`);
    break;
  }
  case "create-token": {
    const email = requireEmail();
    const userId = findUserId(email);
    if (userId === undefined) fail(`User ${email} not found.`);

    const token = randomToken(32);
    execute(
      `INSERT INTO token (token_hash, user_id, created_at) VALUES (${sql(await sha256Hex(token))}, ${Number(userId)}, ${Date.now()})`,
    );
    console.log(`Token for ${email} (shown only once):\n\n  ${token}\n`);
    break;
  }
  case "list-users": {
    const { results } = execute(
      `SELECT u.id, u.email, u.first_name, u.created_at, COUNT(t.token_hash) AS tokens
       FROM user u LEFT JOIN token t ON t.user_id = u.id GROUP BY u.id ORDER BY u.id`,
    );
    for (const u of results) {
      const created = new Date(u.created_at as number).toISOString();
      console.log(`${u.id}\t${u.email}\t${u.first_name}\t${created}\t${u.tokens} token(s)`);
    }
    break;
  }
  default:
    usage();
}
