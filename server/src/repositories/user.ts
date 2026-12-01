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
