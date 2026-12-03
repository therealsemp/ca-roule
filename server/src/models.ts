// Domain types shared by the routes and repositories. All timestamps are epoch milliseconds.

export interface User {
  id: number;
  /** Identifies the user (admin commands, Google sign-in); stored lower-cased. */
  email: string;
  /** Shown to followers. */
  firstName: string;
}

export interface Ride {
  /** Random, unguessable id; also used in the public share link. */
  id: string;
  userId: number;
  startedAt: number;
  endedAt: number | null;
}

/**
 * A GPS fix. `acc` is the horizontal accuracy radius in metres, null when unknown. `alt` is the altitude in metres
 * measured by the phone's barometer, absent when the phone has none (US15).
 */
export interface TrackPoint {
  t: number;
  lat: number;
  lon: number;
  acc: number | null;
  alt?: number;
}

/** A group of points uploaded together, identified within its ride by the time of its first point. */
export interface TrackPointPacket {
  t: number;
  points: TrackPoint[];
}

/** Hono environment: Worker bindings and per-request variables. */
export interface AppEnv {
  Bindings: Env;
  Variables: { user: User };
}
