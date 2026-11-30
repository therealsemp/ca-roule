// Admin commands for user profiles and tokens.
//
//   npm run admin -- create-user <name> [--remote]
//   npm run admin -- rotate-token <name> [--remote]
//   npm run admin -- list-users [--remote]
//
// Without --remote, commands act on the local D1 database used by `wrangler dev`.
// The token is printed once and only its SHA-256 hash is stored.
// rotate-token revokes all the user's tokens and issues a new one (e.g. after losing a phone).
import { execFileSync } from "node:child_process";
import { randomToken, sha256Hex } from "../src/lib/crypto.ts";

const args = process.argv.slice(2);
const remote = args.includes("--remote");
const [command, name] = args.filter((a) => !a.startsWith("--"));

function sql(value: string): string {
  return `'${value.replaceAll("'", "''")}'`;
}

interface D1Result {
  results: Record<string, unknown>[];
}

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

function requireName(): string {
  if (!name?.trim()) usage();
  return name!.trim();
}

function usage(): never {
  console.error("Usage: npm run admin -- <create-user|rotate-token> <name> [--remote]");
  console.error("       npm run admin -- list-users [--remote]");
  process.exit(1);
}

function printNewToken(userName: string, token: string): void {
  console.log(`Token for ${userName} (shown only once, enter it in the app):\n\n  ${token}\n`);
}

/** Generates a token, returning it with the SQL that stores its hash for the user `userIdSql` (an SQL expression). */
async function newToken(userIdSql: string): Promise<{ token: string; insert: string }> {
  const token = randomToken(32);
  const hash = await sha256Hex(token);
  return {
    token,
    insert: `INSERT INTO tokens (token_hash, user_id, created_at) VALUES (${sql(hash)}, ${userIdSql}, ${Date.now()})`,
  };
}

switch (command) {
  case "create-user": {
    const userName = requireName();
    const existing = execute(`SELECT id FROM users WHERE name = ${sql(userName)}`);
    if (existing.results.length > 0) {
      console.error(`User "${userName}" already exists. Use rotate-token to issue a new token.`);
      process.exit(1);
    }
    const { token, insert } = await newToken(`(SELECT id FROM users WHERE name = ${sql(userName)})`);
    execute(`INSERT INTO users (name, created_at) VALUES (${sql(userName)}, ${Date.now()}); ${insert};`);
    printNewToken(userName, token);
    break;
  }
  case "rotate-token": {
    const userName = requireName();
    const user = execute(`SELECT id FROM users WHERE name = ${sql(userName)}`).results[0];
    if (!user) {
      console.error(`User "${userName}" not found.`);
      process.exit(1);
    }
    const userId = Number(user.id);
    const { token, insert } = await newToken(String(userId));
    execute(`DELETE FROM tokens WHERE user_id = ${userId}; ${insert};`);
    console.log("The previous tokens no longer work.");
    printNewToken(userName, token);
    break;
  }
  case "list-users": {
    const { results } = execute(
      `SELECT u.id, u.name, u.created_at, COUNT(t.token_hash) AS tokens
       FROM users u LEFT JOIN tokens t ON t.user_id = u.id GROUP BY u.id ORDER BY u.id`,
    );
    for (const u of results) {
      console.log(`${u.id}\t${u.name}\t${new Date(u.created_at as number).toISOString()}\t${u.tokens} token(s)`);
    }
    break;
  }
  default:
    usage();
}
