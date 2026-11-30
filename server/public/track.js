// Tracking page: polls the public view API and draws the ride on a Leaflet map.
import { computeStats } from "./stats.js";

const REFRESH_MS = 30_000;
const STALE_AFTER_MS = 5 * 60_000;

const rideId = location.pathname.split("/").pop();
const el = (id) => document.getElementById(id);

const map = L.map("map");
L.tileLayer("https://tile.openstreetmap.org/{z}/{x}/{y}.png", {
  maxZoom: 19,
  attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>',
}).addTo(map);
map.setView([46.6, 2.5], 5);

const track = L.polyline([], { color: getComputedStyle(document.documentElement).getPropertyValue("--track"), weight: 4 }).addTo(map);
const marker = L.circleMarker([0, 0], { radius: 8, weight: 3, fillOpacity: 1 });

let rawPoints = [];
let lastBatchT = 0;
let session = null;
let fitted = false;
let timer = null;

const formatTime = (ts) => new Date(ts).toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" });

function formatAge(ms) {
  const minutes = Math.floor(ms / 60_000);
  if (minutes < 1) return "just now";
  if (minutes < 60) return `${minutes} min ago`;
  return `${Math.floor(minutes / 60)} h ${minutes % 60} min ago`;
}

function setStatus(text, kind = "") {
  el("status").textContent = text;
  el("status").className = kind;
}

function render() {
  const stats = computeStats(rawPoints);
  el("title").textContent = `${session.cyclist}'s ride`;
  el("start").textContent = formatTime(stats.firstT ?? session.startedAt);
  el("distance").textContent = `${(stats.distanceM / 1000).toFixed(1)} km`;
  el("speed").textContent = stats.avgSpeedKmh === null ? "–" : `${stats.avgSpeedKmh.toFixed(1)} km/h`;
  el("last").textContent = stats.lastT === null ? "–" : formatAge(Date.now() - stats.lastT);

  const latLngs = stats.points.map((p) => [p.lat, p.lon]);
  track.setLatLngs(latLngs);
  if (latLngs.length > 0) {
    marker.setLatLng(latLngs.at(-1)).addTo(map);
    if (!fitted) {
      map.fitBounds(track.getBounds(), { padding: [24, 24], maxZoom: 15 });
      fitted = true;
    } else if (session.endedAt === null) {
      map.panTo(latLngs.at(-1));
    }
  }

  if (session.endedAt !== null) {
    setStatus(`Ride finished at ${formatTime(session.endedAt)}`, "done");
  } else if (stats.lastT === null) {
    setStatus("Waiting for the first position…");
  } else if (Date.now() - stats.lastT > STALE_AFTER_MS) {
    setStatus(`No news since ${formatTime(stats.lastT)}`, "warn");
  } else {
    setStatus("");
  }
}

async function refresh() {
  try {
    const res = await fetch(`/api/view/${encodeURIComponent(rideId)}?after=${lastBatchT}`);
    if (res.status === 404) {
      el("title").textContent = "This ride is not available";
      setStatus("");
      return stop();
    }
    if (!res.ok) throw new Error(`HTTP ${res.status}`);

    const data = await res.json();
    session = data;
    for (const batch of data.batches) {
      rawPoints.push(...batch.points);
      lastBatchT = Math.max(lastBatchT, batch.t);
    }
    // Batches can arrive out of order after a network drop: keep points sorted by time.
    rawPoints.sort((a, b) => a.t - b.t);
    render();
    if (data.endedAt !== null) stop();
  } catch (err) {
    console.error(err);
    if (session) setStatus("Connection problem, retrying…", "warn");
  }
}

function stop() {
  clearInterval(timer);
  timer = null;
}

// Polling stops once the ride has ended or is unknown (see stop()).
timer = setInterval(refresh, REFRESH_MS);
refresh();
