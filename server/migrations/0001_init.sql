-- Timestamps are milliseconds since the Unix epoch.

-- Cyclists, created with scripts/admin.ts. The e-mail identifies the user (future Google sign-in);
-- the first name is what followers see.
CREATE TABLE user (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  email TEXT NOT NULL UNIQUE,
  first_name TEXT NOT NULL,
  created_at INTEGER NOT NULL
);

-- API tokens used by the app, stored as SHA-256 hashes. A user may have several.
CREATE TABLE token (
  token_hash TEXT PRIMARY KEY,
  user_id INTEGER NOT NULL REFERENCES user(id),
  created_at INTEGER NOT NULL
);

-- Rides: the id is random and unguessable, it is also the public share link.
-- ended_at NULL = in progress.
CREATE TABLE ride (
  id TEXT PRIMARY KEY,
  user_id INTEGER NOT NULL REFERENCES user(id),
  started_at INTEGER NOT NULL,
  ended_at INTEGER
);

-- One row per track point packet uploaded by the app, identified within its ride by the time of its earliest point.
-- Deleted with its ride.
CREATE TABLE track_point_packet (
  ride_id TEXT NOT NULL REFERENCES ride(id) ON DELETE CASCADE,
  t INTEGER NOT NULL,
  received_at INTEGER NOT NULL,
  points TEXT NOT NULL,
  PRIMARY KEY (ride_id, t)
);
