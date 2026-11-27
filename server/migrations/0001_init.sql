-- Users: one row per cyclist, created with tools/admin.ts.
CREATE TABLE users (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  name TEXT NOT NULL UNIQUE,
  token_hash TEXT NOT NULL UNIQUE,
  created_at INTEGER NOT NULL
);

-- Sessions: one row per ride. ended_at NULL = in progress.
-- Timestamps are milliseconds since the Unix epoch.
CREATE TABLE sessions (
  id TEXT PRIMARY KEY,
  user_id INTEGER NOT NULL REFERENCES users(id),
  share_token TEXT NOT NULL UNIQUE,
  started_at INTEGER NOT NULL,
  ended_at INTEGER
);

-- Batches: one row per upload from the app, points stored as raw JSON.
CREATE TABLE batches (
  session_id TEXT NOT NULL REFERENCES sessions(id),
  seq INTEGER NOT NULL,
  received_at INTEGER NOT NULL,
  points TEXT NOT NULL,
  PRIMARY KEY (session_id, seq)
);
