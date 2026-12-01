import { describe, expect, it } from "vitest";
// @ts-expect-error plain JS module served to the browser, no type declarations
import { computeStats, filterPoints, haversine } from "../public/stats.js";

type TrackPoint = { t: number; lat: number; lon: number; acc: number | null };
const MIN = 60_000;

// Roughly 1.11 km per 0.01° of latitude.
const p = (minutes: number, lat: number, acc: number | null = 5): TrackPoint => ({ t: minutes * MIN, lat, lon: 5, acc });

describe("haversine", () => {
  it("measures one degree of latitude as about 111 km", () => {
    expect(haversine(p(0, 45), p(0, 46)) / 1000).toBeCloseTo(111.2, 0);
  });
});

describe("filterPoints", () => {
  it("drops inaccurate points", () => {
    expect(filterPoints([p(0, 45), p(1, 45.001, 50), p(2, 45.002)])).toEqual([p(0, 45), p(2, 45.002)]);
  });

  it("keeps points with unknown accuracy", () => {
    expect(filterPoints([p(0, 45, null), p(1, 45.001, null)])).toHaveLength(2);
  });

  it("drops jumps faster than 80 km/h", () => {
    // 0.1° in one minute is about 667 km/h.
    expect(filterPoints([p(0, 45), p(1, 45.1), p(2, 45.004)])).toEqual([p(0, 45), p(2, 45.004)]);
  });

  it("drops points with the same or an earlier timestamp", () => {
    expect(filterPoints([p(1, 45), p(1, 45.001), p(0, 45.002)])).toEqual([p(1, 45)]);
  });
});

describe("computeStats", () => {
  it("returns empty stats for no points", () => {
    expect(computeStats([])).toEqual({ points: [], distanceM: 0, avgSpeedKmh: null, firstT: null, lastT: null });
  });

  it("computes distance, average speed and time bounds", () => {
    // 0.09° of latitude (about 10 km) in 30 minutes: about 20 km/h.
    const stats = computeStats([p(0, 45), p(15, 45.045), p(30, 45.09)]);
    expect(stats.distanceM / 1000).toBeCloseTo(10.0, 0);
    expect(stats.avgSpeedKmh).toBeCloseTo(20.0, 0);
    expect(stats.firstT).toBe(0);
    expect(stats.lastT).toBe(30 * MIN);
  });

  it("has no average speed with a single point", () => {
    expect(computeStats([p(0, 45)]).avgSpeedKmh).toBeNull();
  });
});
