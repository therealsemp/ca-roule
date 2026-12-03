// Ride statistics computed in the browser from raw points.
// A point is {t: timestamp ms, lat, lon, acc: accuracy in metres or null, alt?: barometric altitude in metres}.

/** Points less accurate than this are ignored. */
export const MAX_ACCURACY_M = 30;

/**
 * A climb counts in the elevation gain once it reaches this height: smaller ups and downs are the noise of the
 * barometer, which would otherwise add up over a long ride.
 */
export const MIN_CLIMB_M = 3;

const EARTH_RADIUS_M = 6_371_000;

/** Great-circle distance in metres between two points. */
export function haversine(a, b) {
  const toRad = (deg) => (deg * Math.PI) / 180;
  const dLat = toRad(b.lat - a.lat);
  const dLon = toRad(b.lon - a.lon);
  const h = Math.sin(dLat / 2) ** 2 + Math.cos(toRad(a.lat)) * Math.cos(toRad(b.lat)) * Math.sin(dLon / 2) ** 2;
  return 2 * EARTH_RADIUS_M * Math.asin(Math.sqrt(h));
}

/** Keeps points that are accurate enough and later than the previous kept point. */
export function filterPoints(points) {
  const kept = [];
  for (const p of points) {
    if (p.acc !== null && p.acc > MAX_ACCURACY_M) continue;
    const prev = kept.at(-1);
    if (prev) {
      if (p.t <= prev.t) continue;
    }
    kept.push(p);
  }
  return kept;
}

/**
 * Positive elevation gain in metres (US15) of the points that have an altitude, or null if none has one.
 * Each rise of at least [MIN_CLIMB_M] above the lowest altitude since the last counted climb is added.
 * The GPS accuracy does not matter (the altitude comes from the barometer); only points later than the previous one
 * count, as for the other stats.
 */
export function elevationGain(points) {
  let gainM = null;
  let reference = null;
  let lastT = null;
  for (const { t, alt } of points) {
    if (typeof alt !== "number" || (lastT !== null && t <= lastT)) continue;
    lastT = t;
    if (reference === null) {
      gainM = 0;
      reference = alt;
    } else if (alt - reference >= MIN_CLIMB_M) {
      gainM += alt - reference;
      reference = alt;
    } else if (alt < reference) {
      reference = alt;
    }
  }
  return gainM;
}

/**
 * Computes the stats displayed on the tracking page.
 * Returns distance in metres, average speed in km/h (null when undefined), elevation gain in metres (null without
 * altitudes) and first/last point times.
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
    elevationGainM: elevationGain(points),
    firstT: first ? first.t : null,
    lastT: last ? last.t : null,
  };
}
