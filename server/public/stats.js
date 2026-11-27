// Ride statistics computed in the browser from raw points.
// A point is [timestamp ms, latitude, longitude, accuracy in metres or null].

/** Points less accurate than this are ignored. */
export const MAX_ACCURACY_M = 30;
/** A jump faster than this from the previous kept point is treated as a GPS glitch. */
export const MAX_SPEED_KMH = 80;

const EARTH_RADIUS_M = 6_371_000;

/** Great-circle distance in metres between two points. */
export function haversine([, lat1, lon1], [, lat2, lon2]) {
  const toRad = (deg) => (deg * Math.PI) / 180;
  const dLat = toRad(lat2 - lat1);
  const dLon = toRad(lon2 - lon1);
  const a = Math.sin(dLat / 2) ** 2 + Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLon / 2) ** 2;
  return 2 * EARTH_RADIUS_M * Math.asin(Math.sqrt(a));
}

/** Keeps points that are accurate enough and do not imply an impossible speed. */
export function filterPoints(points) {
  const kept = [];
  for (const p of points) {
    const accuracy = p[3];
    if (accuracy !== null && accuracy > MAX_ACCURACY_M) continue;
    const prev = kept.at(-1);
    if (prev) {
      const hours = (p[0] - prev[0]) / 3_600_000;
      if (hours <= 0) continue;
      if (haversine(prev, p) / 1000 / hours > MAX_SPEED_KMH) continue;
    }
    kept.push(p);
  }
  return kept;
}

/**
 * Computes the stats displayed on the tracking page.
 * Returns distance in metres, average speed in km/h (null when undefined) and first/last point timestamps.
 */
export function computeStats(points) {
  const kept = filterPoints(points);
  let distanceM = 0;
  for (let i = 1; i < kept.length; i++) distanceM += haversine(kept[i - 1], kept[i]);

  const first = kept[0];
  const last = kept.at(-1);
  const hours = first && last ? (last[0] - first[0]) / 3_600_000 : 0;

  return {
    points: kept,
    distanceM,
    avgSpeedKmh: hours > 0 ? distanceM / 1000 / hours : null,
    firstTs: first ? first[0] : null,
    lastTs: last ? last[0] : null,
  };
}
