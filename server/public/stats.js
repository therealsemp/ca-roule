// Ride statistics computed in the browser from raw points.
// A point is {t: timestamp ms, lat, lon, acc: accuracy in metres or null}.

/** Points less accurate than this are ignored. */
export const MAX_ACCURACY_M = 30;
/** A jump faster than this from the previous kept point is treated as a GPS glitch. */
export const MAX_SPEED_KMH = 80;

const EARTH_RADIUS_M = 6_371_000;

/** Great-circle distance in metres between two points. */
export function haversine(a, b) {
  const toRad = (deg) => (deg * Math.PI) / 180;
  const dLat = toRad(b.lat - a.lat);
  const dLon = toRad(b.lon - a.lon);
  const h = Math.sin(dLat / 2) ** 2 + Math.cos(toRad(a.lat)) * Math.cos(toRad(b.lat)) * Math.sin(dLon / 2) ** 2;
  return 2 * EARTH_RADIUS_M * Math.asin(Math.sqrt(h));
}

/** Keeps points that are accurate enough and do not imply an impossible speed. */
export function filterPoints(points) {
  const kept = [];
  for (const p of points) {
    if (p.acc !== null && p.acc > MAX_ACCURACY_M) continue;
    const prev = kept.at(-1);
    if (prev) {
      const hours = (p.t - prev.t) / 3_600_000;
      if (hours <= 0) continue;
      if (haversine(prev, p) / 1000 / hours > MAX_SPEED_KMH) continue;
    }
    kept.push(p);
  }
  return kept;
}

/**
 * Computes the stats displayed on the tracking page.
 * Returns distance in metres, average speed in km/h (null when undefined) and first/last point times.
 */
export function computeStats(points) {
  const kept = filterPoints(points);
  let distanceM = 0;
  for (let i = 1; i < kept.length; i++) distanceM += haversine(kept[i - 1], kept[i]);

  const first = kept[0];
  const last = kept.at(-1);
  const hours = first && last ? (last.t - first.t) / 3_600_000 : 0;

  return {
    points: kept,
    distanceM,
    avgSpeedKmh: hours > 0 ? distanceM / 1000 / hours : null,
    firstT: first ? first.t : null,
    lastT: last ? last.t : null,
  };
}
