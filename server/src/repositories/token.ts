/** Stores a new API token of a user, given the token's SHA-256 hash. */
export async function insertToken(db: D1Database, tokenHash: string, userId: number, createdAt: number): Promise<void> {
  await db
    .prepare("INSERT INTO token (token_hash, user_id, created_at) VALUES (?, ?, ?)")
    .bind(tokenHash, userId, createdAt)
    .run();
}
