// What the tracking page shows, computed from the ride and its stats. Pure functions, no DOM:
// track.js renders the result, and test/ride-view.test.ts checks it.

/** A ride with no new point for longer than this is shown as "Pas de nouvelles". */
export const STALE_AFTER_MS = 5 * 60_000;

/**
 * A ride with no new point for longer than this is shown as interrupted (US10): the phone is probably off or out
 * of network. It becomes live again if points come back. The server ends rides still open 12 h after their start.
 */
export const INTERRUPTED_AFTER_MS = 2 * 60 * 60_000;

// --- Refresh ---------------------------------------------------------------------------------

/** The phone sends a packet every 30 s (docs/specifications.md); the page polls as often. */
export const PACKET_INTERVAL_MS = 30_000;

/**
 * How long after a packet is due the page polls: the phone sends it at most 2 s after its last point, plus the
 * network and the gap between the phone's clock and the browser's.
 */
export const REFRESH_MARGIN_MS = 5_000;

/**
 * Delay until the next poll, in step with the phone: just after its next packet is due (last point + 30 s +
 * margin), so that a packet shows soon after it arrives, with no more polls than every 30 s. Recomputed after each
 * poll, so the page follows the phone's actual rhythm. A packet late (no network) keeps the same step, 30 s later;
 * without any point yet, in 30 s.
 */
export function nextRefreshDelay(lastPointT, now) {
  if (lastPointT === undefined) return PACKET_INTERVAL_MS;
  const due = lastPointT + PACKET_INTERVAL_MS + REFRESH_MARGIN_MS;
  if (due > now) return due - now;
  return PACKET_INTERVAL_MS - ((now - due) % PACKET_INTERVAL_MS);
}

// --- Formatting (French) ---------------------------------------------------------------------

const number1 = new Intl.NumberFormat("fr-FR", { minimumFractionDigits: 1, maximumFractionDigits: 1 });
const number0 = new Intl.NumberFormat("fr-FR", { maximumFractionDigits: 0 });

/** "11 h 42". `timeZone` defaults to the browser's; tests pass one explicitly. */
export function formatTime(t, timeZone) {
  return new Intl.DateTimeFormat("fr-FR", { hour: "2-digit", minute: "2-digit", timeZone }).format(t).replace(":", " h ");
}

/** "12 min", "1 h 05" */
export function formatDuration(ms) {
  const minutes = Math.floor(ms / 60_000);
  if (minutes < 60) return `${minutes} min`;
  return `${Math.floor(minutes / 60)} h ${String(minutes % 60).padStart(2, "0")}`;
}

/** "il y a 8 s", "il y a 12 min", "il y a 1 h 05" */
export function formatAge(ms) {
  const seconds = Math.max(0, Math.floor(ms / 1000));
  if (seconds < 60) return `il y a ${seconds} s`;
  return `il y a ${formatDuration(ms)}`;
}

/** "de Julien", "d'Alex" */
export function ofName(name) {
  return /^[aeiouyhàâéèêëîïôöûü]/i.test(name) ? `d'${name}` : `de ${name}`;
}

// --- Ride state ------------------------------------------------------------------------------

/**
 * @typedef {{ cyclist: string, type: "cycling" | "running" | "walking", startedAt: number, endedAt: number | null }} Ride
 * @typedef {{ distanceM: number, avgSpeedKmh: number | null, elevationGainM: number | null, firstT: number | null, lastT: number | null }} Stats
 */

/**
 * One of "ended", "waiting" (no point yet), "interrupted" (no news for hours), "stale" (no news for a while),
 * "live".
 */
export function ridePhase(ride, stats, now) {
  if (ride.endedAt !== null) return "ended";
  if (stats.lastT === null) return "waiting";
  const silence = now - stats.lastT;
  if (silence > INTERRUPTED_AFTER_MS) return "interrupted";
  return silence > STALE_AFTER_MS ? "stale" : "live";
}

/**
 * The figures of the stats card. Without altitude, the elevation gain is a dash; once the ride has points, a note
 * says the phone does not measure it (no barometer).
 */
export function describeStats(stats) {
  const noAltitude = stats.elevationGainM === null;
  return {
    distance: `${number1.format(stats.distanceM / 1000)} km`,
    duration: stats.firstT === null ? "–" : formatDuration(stats.lastT - stats.firstT),
    speed: stats.avgSpeedKmh === null ? "–" : `${number1.format(stats.avgSpeedKmh)} km/h`,
    elevationGain: noAltitude ? "–" : `${number0.format(stats.elevationGainM)} m`,
    elevationGainNote: noAltitude && stats.lastT !== null ? "non mesuré par le téléphone" : null,
  };
}

/**
 * What changes with the ride type (US16): the name of the ride in the subtitle and the rider's icon on the map.
 * The figures are the same for every type.
 */
export const RIDE_TYPES = {
  cycling: { name: "Sortie à vélo", icon: "bike" },
  running: { name: "Course à pied", icon: "run" },
  walking: { name: "Marche", icon: "walk" },
};

/**
 * Texts of the page for a ride: header card, status banner and the label next to the rider on the map.
 * @param {Ride} ride
 * @param {Stats} stats
 * @param {{ now: number, connectionError?: boolean, timeZone?: string }} options
 */
export function describeRide(ride, stats, { now, connectionError = false, timeZone }) {
  const time = (t) => formatTime(t, timeZone);
  const name = ride.cyclist;
  const phase = ridePhase(ride, stats, now);
  const startedAt = stats.firstT ?? ride.startedAt;
  const age = stats.lastT === null ? "" : formatAge(now - stats.lastT);
  const rideType = RIDE_TYPES[ride.type];
  const titles = { ended: `Sortie ${ofName(name)} terminée`, interrupted: `Suivi ${ofName(name)} interrompu` };

  const view = {
    phase,
    avatar: name.charAt(0).toUpperCase(),
    title: titles[phase] ?? `${name} est en sortie`,
    badge: null,
    subtitle: "",
    /** Icon of the ride type, before the subtitle and on the rider's marker. */
    icon: rideType.icon,
    status: null,
    /** Label next to the rider (or the finish flag) on the map; null when nothing is on the map. */
    mapLabel: null,
  };

  if (phase === "ended") {
    view.badge = { kind: "ended", text: "Terminée" };
    view.subtitle = `${rideType.name} démarrée à ${time(startedAt)}, terminée à ${time(ride.endedAt)}`;
    view.status = {
      kind: "ended",
      icon: "check",
      title: `Sortie terminée à ${time(ride.endedAt)}.`,
      text: `${name} a arrêté le suivi.`,
    };
    view.mapLabel = stats.lastT === null ? null : { name, text: `arrivée à ${time(ride.endedAt)}` };
    return view;
  }

  if (phase === "waiting") {
    view.badge = { kind: "neutral", text: "En attente" };
    view.subtitle = `${rideType.name} démarrée à ${time(startedAt)}`;
    view.status = {
      kind: "neutral",
      icon: "hourglass",
      title: "En attente de la première position…",
      text: "La carte s'affichera dès qu'elle arrivera.",
    };
  } else {
    view.subtitle = `${rideType.name} · dernière position : ${age}`;
    view.mapLabel = { name, text: age };
    if (phase === "live") {
      view.badge = { kind: "live", text: "En direct" };
      view.status = {
        kind: "ok",
        icon: "shield",
        title: "Le suivi fonctionne normalement.",
        text: "La dernière position a bien été reçue.",
      };
    } else if (phase === "interrupted") {
      // Not "finished": the cyclist may still be riding, with the phone off or out of network.
      view.badge = { kind: "stale", text: "Interrompu" };
      view.status = {
        kind: "warn",
        icon: "alert",
        title: `Suivi interrompu, dernière position à ${time(stats.lastT)}.`,
        text: "Le téléphone ne donne plus de nouvelles : il est peut-être éteint ou sans réseau.",
      };
    } else {
      view.badge = { kind: "stale", text: "Pas de nouvelles" };
      view.status = {
        kind: "warn",
        icon: "alert",
        title: `Pas de nouvelles depuis ${time(stats.lastT)}.`,
        text: "Le téléphone a peut-être perdu le réseau. La carte se mettra à jour dès son retour.",
      };
    }
  }

  if (connectionError) view.status = CONNECTION_ERROR;
  return view;
}

/** Banner while the server cannot be reached (the ride keeps its last known state). */
export const CONNECTION_ERROR = {
  kind: "error",
  icon: "offline",
  title: "Problème de connexion.",
  text: "Nouvel essai dans quelques secondes…",
};

/** Page for an unknown or deleted ride. */
export const UNAVAILABLE = {
  title: "Cette sortie n'est plus disponible",
  subtitle: "Le lien est peut-être incorrect, ou la sortie a été supprimée.",
  status: { kind: "neutral", icon: "alert", title: "Sortie introuvable.", text: "" },
};

/** Banner when the very first load fails. */
export const LOAD_ERROR = {
  kind: "error",
  icon: "offline",
  title: "Impossible de charger la sortie.",
  text: "Nouvel essai dans quelques secondes…",
};
