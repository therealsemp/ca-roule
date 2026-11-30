-- Timestamps are milliseconds since the Unix epoch.

-- Users: one row per cyclist, created with scripts/admin.ts.
CREATE TABLE users (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  name TEXT NOT NULL UNIQUE,
  created_at INTEGER NOT NULL
);

-- Tokens: API tokens used by the app, stored as SHA-256 hashes. A user may have several.
CREATE TABLE tokens (
  token_hash TEXT PRIMARY KEY,
  user_id INTEGER NOT NULL REFERENCES users(id),
  created_at INTEGER NOT NULL
);

-- Rides: the id is random and unguessable, it is also the public share link.
-- ended_at NULL = in progress.
CREATE TABLE rides (
  id TEXT PRIMARY KEY,
  user_id INTEGER NOT NULL REFERENCES users(id),
  started_at INTEGER NOT NULL,
  ended_at INTEGER
);

-- Batches: one row per upload from the app, identified by the time of its first point.
CREATE TABLE batches (
  ride_id TEXT NOT NULL REFERENCES rides(id),
  t INTEGER NOT NULL,
  received_at INTEGER NOT NULL,
  points TEXT NOT NULL,
  PRIMARY KEY (ride_id, t)
);
