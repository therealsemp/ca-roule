import { describe, expect, it } from "vitest";
import {
  CONNECTION_ERROR,
  INTERRUPTED_AFTER_MS,
  PACKET_INTERVAL_MS,
  REFRESH_MARGIN_MS,
  STALE_AFTER_MS,
  describeRide,
  describeStats,
  formatAge,
  formatDuration,
  formatTime,
  nextRefreshDelay,
  ofName,
  ridePhase,
  // @ts-expect-error plain JS module served to the browser, no type declarations
} from "../public/ride-view.js";

const TZ = "Europe/Paris";
const MIN = 60_000;
/** 2026-06-01 09:00 in Paris (UTC+2 in summer). */
const T9H = Date.UTC(2026, 5, 1, 7, 0);

const ride = (overrides = {}) => ({ cyclist: "Julien", type: "cycling", startedAt: T9H, endedAt: null, ...overrides });
const stats = (firstT: number | null, lastT: number | null) => ({
  distanceM: 0,
  avgSpeedKmh: null,
  elevationGainM: null,
  firstT,
  lastT,
});

describe("formatting", () => {
  it("formats a time of day in French", () => {
    expect(formatTime(T9H, TZ)).toBe("09 h 00");
    expect(formatTime(T9H + 162 * MIN, TZ)).toBe("11 h 42");
  });

  it("formats durations", () => {
    expect(formatDuration(0)).toBe("0 min");
    expect(formatDuration(59 * MIN + 59_000)).toBe("59 min");
    expect(formatDuration(60 * MIN)).toBe("1 h 00");
    expect(formatDuration(125 * MIN)).toBe("2 h 05");
  });

  it("formats the age of the last position", () => {
    expect(formatAge(-5000)).toBe("il y a 0 s");
    expect(formatAge(8000)).toBe("il y a 8 s");
    expect(formatAge(59_999)).toBe("il y a 59 s");
    expect(formatAge(12 * MIN)).toBe("il y a 12 min");
    expect(formatAge(65 * MIN)).toBe("il y a 1 h 05");
  });

  it("elides 'de' before a vowel or a mute h", () => {
    expect(ofName("Julien")).toBe("de Julien");
    expect(ofName("Alex")).toBe("d'Alex");
    expect(ofName("Émilie")).toBe("d'Émilie");
    expect(ofName("Hugo")).toBe("d'Hugo");
  });
});

describe("describeStats", () => {
  it("shows dashes before the first point", () => {
    expect(describeStats({ distanceM: 0, avgSpeedKmh: null, elevationGainM: null, firstT: null, lastT: null })).toEqual({
      distance: "0,0 km",
      duration: "–",
      speed: "–",
      elevationGain: "–",
      elevationGainNote: null,
    });
  });

  it("says when the phone does not measure the altitude", () => {
    expect(describeStats({ distanceM: 1000, avgSpeedKmh: 20, elevationGainM: null, firstT: 0, lastT: 3 * MIN })).toMatchObject({
      elevationGain: "–",
      elevationGainNote: "non mesuré par le téléphone",
    });
  });

  it("shows an elevation gain of 0 m", () => {
    expect(describeStats({ distanceM: 1000, avgSpeedKmh: 20, elevationGainM: 0, firstT: 0, lastT: 3 * MIN })).toMatchObject({
      elevationGain: "0 m",
      elevationGainNote: null,
    });
  });

  it("formats distance, duration and speed in French", () => {
    expect(describeStats({ distanceM: 26_800, avgSpeedKmh: 28.43, elevationGainM: 1234.6, firstT: 0, lastT: 72 * MIN })).toEqual({
      distance: "26,8 km",
      duration: "1 h 12",
      speed: "28,4 km/h",
      elevationGain: "1\u202f235 m",
      elevationGainNote: null,
    });
  });
});

describe("ridePhase", () => {
  it("is waiting before the first point", () => {
    expect(ridePhase(ride(), stats(null, null), T9H)).toBe("waiting");
  });

  it("is live while points keep coming", () => {
    expect(ridePhase(ride(), stats(T9H, T9H + 10 * MIN), T9H + 10 * MIN + STALE_AFTER_MS)).toBe("live");
  });

  it("is stale after 5 minutes without a point", () => {
    expect(ridePhase(ride(), stats(T9H, T9H + 10 * MIN), T9H + 10 * MIN + STALE_AFTER_MS + 1)).toBe("stale");
  });

  it("is interrupted after 2 hours without a point", () => {
    expect(ridePhase(ride(), stats(T9H, T9H + 10 * MIN), T9H + 10 * MIN + INTERRUPTED_AFTER_MS)).toBe("stale");
    expect(ridePhase(ride(), stats(T9H, T9H + 10 * MIN), T9H + 10 * MIN + INTERRUPTED_AFTER_MS + 1)).toBe("interrupted");
  });

  it("is ended once stopped, even without news", () => {
    expect(ridePhase(ride({ endedAt: T9H + 60 * MIN }), stats(T9H, T9H), T9H + 600 * MIN)).toBe("ended");
  });
});

describe("describeRide", () => {
  const opts = (now: number, more = {}) => ({ now, timeZone: TZ, ...more });

  it("live ride", () => {
    const view = describeRide(ride(), stats(T9H, T9H + 30 * MIN), opts(T9H + 30 * MIN + 8000));
    expect(view).toMatchObject({
      phase: "live",
      avatar: "J",
      title: "Julien est en sortie",
      badge: { kind: "live", text: "En direct" },
      subtitle: "Sortie à vélo · dernière position : il y a 8 s",
      icon: "bike",
      status: { kind: "ok", icon: "shield", title: "Le suivi fonctionne normalement." },
      mapLabel: { name: "Julien", text: "il y a 8 s" },
    });
  });

  it("waiting for the first point", () => {
    const view = describeRide(ride(), stats(null, null), opts(T9H + MIN));
    expect(view).toMatchObject({
      phase: "waiting",
      badge: { kind: "neutral", text: "En attente" },
      subtitle: "Sortie à vélo démarrée à 09 h 00",
      status: { kind: "neutral", icon: "hourglass" },
      mapLabel: null,
    });
  });

  it("no news for a while", () => {
    const view = describeRide(ride(), stats(T9H, T9H + 28 * MIN), opts(T9H + 38 * MIN));
    expect(view).toMatchObject({
      phase: "stale",
      badge: { kind: "stale", text: "Pas de nouvelles" },
      subtitle: "Sortie à vélo · dernière position : il y a 10 min",
      status: { kind: "warn", icon: "alert", title: "Pas de nouvelles depuis 09 h 28." },
    });
  });

  it("interrupted, told apart from a finished ride", () => {
    const view = describeRide(ride(), stats(T9H, T9H + 162 * MIN), opts(T9H + 300 * MIN));
    expect(view).toMatchObject({
      phase: "interrupted",
      title: "Suivi de Julien interrompu",
      badge: { kind: "stale", text: "Interrompu" },
      subtitle: "Sortie à vélo · dernière position : il y a 2 h 18",
      status: { kind: "warn", icon: "alert", title: "Suivi interrompu, dernière position à 11 h 42." },
      mapLabel: { name: "Julien", text: "il y a 2 h 18" },
    });
  });

  it("ended ride, with the start time of the first point", () => {
    const view = describeRide(
      ride({ cyclist: "Alex", endedAt: T9H + 162 * MIN }),
      stats(T9H + 2 * MIN, T9H + 160 * MIN),
      opts(T9H + 200 * MIN),
    );
    expect(view).toMatchObject({
      phase: "ended",
      avatar: "A",
      title: "Sortie d'Alex terminée",
      badge: { kind: "ended", text: "Terminée" },
      subtitle: "Sortie à vélo démarrée à 09 h 02, terminée à 11 h 42",
      status: { kind: "ended", icon: "check", title: "Sortie terminée à 11 h 42.", text: "Alex a arrêté le suivi." },
      mapLabel: { name: "Alex", text: "arrivée à 11 h 42" },
    });
  });

  it("names the ride and picks the icon after its type, the rest unchanged", () => {
    const running = describeRide(ride({ type: "running" }), stats(null, null), opts(T9H + MIN));
    expect(running).toMatchObject({ title: "Julien est en sortie", subtitle: "Course à pied démarrée à 09 h 00", icon: "run" });

    const walking = describeRide(ride({ type: "walking", endedAt: T9H + 60 * MIN }), stats(T9H, T9H + 60 * MIN), opts(T9H + 90 * MIN));
    expect(walking).toMatchObject({
      title: "Sortie de Julien terminée",
      subtitle: "Marche démarrée à 09 h 00, terminée à 10 h 00",
      icon: "walk",
    });
  });

  it("shows a connection problem while the ride is in progress", () => {
    const view = describeRide(ride(), stats(T9H, T9H), opts(T9H + 1000, { connectionError: true }));
    expect(view.status).toEqual(CONNECTION_ERROR);
    expect(view.badge.kind).toBe("live");
  });

  it("ignores connection problems once the ride has ended", () => {
    const view = describeRide(ride({ endedAt: T9H }), stats(T9H, T9H), opts(T9H, { connectionError: true }));
    expect(view.status.kind).toBe("ended");
  });
});

describe("nextRefreshDelay", () => {
  const S = 1_000;

  it("polls just after the next packet is due: last point + 30 s + margin", () => {
    expect(PACKET_INTERVAL_MS).toBe(30 * S);
    expect(REFRESH_MARGIN_MS).toBe(5 * S);
    // Last point 3 s ago: the next packet is due in 27 s, polled 5 s later.
    expect(nextRefreshDelay(T9H, T9H + 3 * S)).toBe(32 * S);
    // Page opened long after the last point arrived, but before the next one is due.
    expect(nextRefreshDelay(T9H, T9H + 34 * S)).toBe(1 * S);
  });

  it("keeps the phone's step when a packet is late", () => {
    // Due at +35 s, not there yet at +36 s: the next one is due 30 s after the late one.
    expect(nextRefreshDelay(T9H, T9H + 36 * S)).toBe(29 * S);
    expect(nextRefreshDelay(T9H, T9H + 10 * MIN + 5 * S)).toBe(30 * S);
  });

  it("polls every 30 s while no point has arrived", () => {
    expect(nextRefreshDelay(undefined, T9H)).toBe(30 * S);
  });
});
