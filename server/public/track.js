// Tracking page: polls the public view API and draws the ride on a Leaflet map.
import { computeStats } from "./stats.js";

const REFRESH_MS = 30_000;
const STALE_AFTER_MS = 5 * 60_000;

const shareToken = location.pathname.split("/").pop();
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
let lastSeq = -1;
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
  el("start").textContent = formatTime(stats.firstTs ?? session.startedAt);
  el("distance").textContent = `${(stats.distanceM / 1000).toFixed(1)} km`;
  el("speed").textContent = stats.avgSpeedKmh === null ? "–" : `${stats.avgSpeedKmh.toFixed(1)} km/h`;
  el("last").textContent = stats.lastTs === null ? "–" : formatAge(Date.now() - stats.lastTs);

  const latLngs = stats.points.map(([, lat, lon]) => [lat, lon]);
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
  } else if (stats.lastTs === null) {
    setStatus("Waiting for the first position…");
  } else if (Date.now() - stats.lastTs > STALE_AFTER_MS) {
    setStatus(`No news since ${formatTime(stats.lastTs)}`, "warn");
  } else {
    setStatus("");
  }
}

async function refresh() {
  try {
    const res = await fetch(`/api/view/${encodeURIComponent(shareToken)}?after=${lastSeq}`);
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
      lastSeq = Math.max(lastSeq, batch.seq);
    }
    // Batches can arrive out of order after a network drop: keep points sorted by time.
    rawPoints.sort((a, b) => a[0] - b[0]);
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
