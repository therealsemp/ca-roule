import type { User } from "../models";

interface UserRow {
  id: number;
  email: string;
  first_name: string;
}

/** Finds the user owning an API token, given the token's SHA-256 hash. */
export async function findUserByTokenHash(db: D1Database, tokenHash: string): Promise<User | null> {
  const row = await db
    .prepare("SELECT u.id, u.email, u.first_name FROM token t JOIN user u ON u.id = t.user_id WHERE t.token_hash = ?")
    .bind(tokenHash)
    .first<UserRow>();
  return row && { id: row.id, email: row.email, firstName: row.first_name };
}

/** Finds a user by e-mail address (stored lower-cased). */
export async function findUserByEmail(db: D1Database, email: string): Promise<User | null> {
  const row = await db.prepare("SELECT id, email, first_name FROM user WHERE email = ?").bind(email).first<UserRow>();
  return row && { id: row.id, email: row.email, firstName: row.first_name };
}
