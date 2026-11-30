import type { User } from "../models";

/** Finds the user owning an API token, given the token's SHA-256 hash. */
export async function findUserByTokenHash(db: D1Database, tokenHash: string): Promise<User | null> {
  return db
    .prepare("SELECT u.id, u.name FROM tokens t JOIN users u ON u.id = t.user_id WHERE t.token_hash = ?")
    .bind(tokenHash)
    .first<User>();
}
