/** Typed access to the D1 tables. All timestamps are epoch milliseconds. */

export interface User {
  id: number;
  name: string;
}

export interface Session {
  id: string;
  user_id: number;
  share_token: string;
  started_at: number;
  ended_at: number | null;
}

/** A GPS point: [timestamp ms, latitude, longitude, accuracy in metres or null]. */
export type Point = [number, number, number, number | null];

export interface Batch {
  seq: number;
  points: Point[];
}

export async function findUserByTokenHash(db: D1Database, tokenHash: string): Promise<User | null> {
  return db.prepare("SELECT id, name FROM users WHERE token_hash = ?").bind(tokenHash).first<User>();
}

export async function insertSession(db: D1Database, session: Session): Promise<void> {
  await db
    .prepare("INSERT INTO sessions (id, user_id, share_token, started_at, ended_at) VALUES (?, ?, ?, ?, NULL)")
    .bind(session.id, session.user_id, session.share_token, session.started_at)
    .run();
}

export async function findSession(db: D1Database, id: string): Promise<Session | null> {
  return db.prepare("SELECT * FROM sessions WHERE id = ?").bind(id).first<Session>();
}

export async function findSessionByShareToken(
  db: D1Database,
  shareToken: string,
): Promise<(Session & { user_name: string }) | null> {
  return db
    .prepare(
      `SELECT s.*, u.name AS user_name
       FROM sessions s JOIN users u ON u.id = s.user_id
       WHERE s.share_token = ?`,
    )
    .bind(shareToken)
    .first();
}

/** Stores a batch. A batch already stored with the same seq is left untouched (idempotent resend). */
export async function insertBatch(db: D1Database, sessionId: string, batch: Batch, receivedAt: number): Promise<void> {
  await db
    .prepare("INSERT OR IGNORE INTO batches (session_id, seq, received_at, points) VALUES (?, ?, ?, ?)")
    .bind(sessionId, batch.seq, receivedAt, JSON.stringify(batch.points))
    .run();
}

export async function listBatchesAfter(db: D1Database, sessionId: string, afterSeq: number): Promise<Batch[]> {
  const { results } = await db
    .prepare("SELECT seq, points FROM batches WHERE session_id = ? AND seq > ? ORDER BY seq")
    .bind(sessionId, afterSeq)
    .all<{ seq: number; points: string }>();
  return results.map((row) => ({ seq: row.seq, points: JSON.parse(row.points) as Point[] }));
}

export async function endSession(db: D1Database, id: string, endedAt: number): Promise<void> {
  await db.prepare("UPDATE sessions SET ended_at = ? WHERE id = ? AND ended_at IS NULL").bind(endedAt, id).run();
}
