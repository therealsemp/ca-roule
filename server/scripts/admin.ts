// Admin commands for users and their API tokens.
//
//   npm run admin -- create-user <email> <first name> [--remote]
//   npm run admin -- rotate-token <email> [--remote]
//   npm run admin -- list-users [--remote]
//
// Without --remote, commands act on the local D1 database used by `wrangler dev`.
// A token is printed once and only its SHA-256 hash is stored.
// rotate-token revokes all the user's tokens and issues a new one (e.g. after losing a phone).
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
  console.error("       npm run admin -- rotate-token <email> [--remote]");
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

/** Generates a token, returning it with the SQL that stores its hash for the user `userIdSql` (an SQL expression). */
async function newToken(userIdSql: string): Promise<{ token: string; insert: string }> {
  const token = randomToken(32);
  return {
    token,
    insert: `INSERT INTO token (token_hash, user_id, created_at) VALUES (${sql(await sha256Hex(token))}, ${userIdSql}, ${Date.now()})`,
  };
}

function printNewToken(email: string, token: string): void {
  console.log(`Token for ${email} (shown only once, enter it in the app):\n\n  ${token}\n`);
}

const findUserId = (email: string) => execute(`SELECT id FROM user WHERE email = ${sql(email)}`).results[0]?.id;

switch (command) {
  case "create-user": {
    const email = requireEmail();
    const firstName = params.slice(1).join(" ").trim();
    if (!firstName) usage();
    if (findUserId(email) !== undefined) fail(`User ${email} already exists. Use rotate-token to issue a new token.`);

    const { token, insert } = await newToken(`(SELECT id FROM user WHERE email = ${sql(email)})`);
    execute(
      `INSERT INTO user (email, first_name, created_at) VALUES (${sql(email)}, ${sql(firstName)}, ${Date.now()}); ${insert};`,
    );
    printNewToken(email, token);
    break;
  }
  case "rotate-token": {
    const email = requireEmail();
    const userId = findUserId(email);
    if (userId === undefined) fail(`User ${email} not found.`);

    const { token, insert } = await newToken(String(Number(userId)));
    execute(`DELETE FROM token WHERE user_id = ${Number(userId)}; ${insert};`);
    console.log("The previous tokens no longer work.");
    printNewToken(email, token);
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
