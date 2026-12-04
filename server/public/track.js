// Tracking page: polls the public view API every 30 s, in step with the phone's packets, and draws the ride on a
// Leaflet map.
// The texts and states shown are computed in ride-view.js; this file only does DOM, map and polling.
import { LOAD_ERROR, UNAVAILABLE, describeRide, describeStats, nextRefreshDelay } from "./ride-view.js";
import { computeStats } from "./stats.js";

/** How often the "il y a 8 s" texts and the stale state are recomputed between two polls. */
const CLOCK_MS = 5_000;

const rideId = location.pathname.split("/").pop();
const $ = (id) => document.getElementById(id);
const cssVar = (name) => getComputedStyle(document.documentElement).getPropertyValue(name).trim();

const escapeHtml = (text) => text.replace(/[&<>"']/g, (c) => `&#${c.charCodeAt(0)};`);

// --- Map -------------------------------------------------------------------------------------

// Base map: Stadia Maps "OSM Bright". No API key on localhost; once deployed, the site's domain
// must be authorised in a (free) Stadia Maps account.
const map = L.map("map").setView([46.6, 2.5], 5);
// Drop Leaflet's own "Leaflet" link (optional). The map data credits below are required by their licences.
map.attributionControl.setPrefix(false);
L.tileLayer("https://tiles.stadiamaps.com/tiles/osm_bright/{z}/{x}/{y}{r}.png", {
  maxZoom: 20,
  attribution:
    '&copy; <a href="https://stadiamaps.com/">Stadia Maps</a> &copy; <a href="https://openmaptiles.org/">OpenMapTiles</a> &copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>',
}).addTo(map);

// The track is drawn twice: a wide casing underneath for contrast, and the violet line on top.
const casing = L.polyline([], { weight: 9, opacity: 0.9, lineJoin: "round" }).addTo(map);
const track = L.polyline([], { weight: 5, lineJoin: "round" }).addTo(map);
const start = L.circleMarker([0, 0], { radius: 6, weight: 3, fillOpacity: 1 });

const icon = (name) => `<svg class="icon"><use href="#i-${name}" /></svg>`;
const labelOptions = { permanent: true, direction: "right", className: "rider-label" };
const riderIcon = (name) => L.divIcon({ className: "", html: `<div class="rider live">${icon(name)}</div>`, iconSize: [40, 40] });
const rider = L.marker([0, 0], {
  icon: riderIcon("bike"),
  keyboard: false,
}).bindTooltip("", { ...labelOptions, offset: [24, 0] });
const finish = L.marker([0, 0], {
  icon: L.divIcon({ className: "", html: `<div class="finish">${icon("flag")}</div>`, iconSize: [34, 34] }),
  keyboard: false,
}).bindTooltip("", { ...labelOptions, offset: [20, 0] });

// Leaflet draws the track in SVG with inline colours: re-read them from the CSS when the theme changes.
function applyMapTheme() {
  casing.setStyle({ color: cssVar("--track-casing") });
  track.setStyle({ color: cssVar("--track") });
  start.setStyle({ color: cssVar("--track-casing"), fillColor: cssVar("--track") });
}
applyMapTheme();
matchMedia("(prefers-color-scheme: dark)").addEventListener("change", applyMapTheme);

// --- State -----------------------------------------------------------------------------------

const rawPoints = [];
let lastTrackPointPacketT = 0;
let ride = null;
let stats = null;
let fitted = false;
let connectionError = false;

// --- Rendering -------------------------------------------------------------------------------

function setStatus({ kind, icon, title, text }) {
  $("status").dataset.kind = kind;
  $("status-icon").setAttribute("href", `#i-${icon}`);
  $("status-title").textContent = title;
  $("status-text").textContent = text;
}

/** The ride type's icon before the subtitle and on the rider's marker, set once its type is known. */
let rideTypeIcon = null;
function setRideTypeIcon(name) {
  if (name === rideTypeIcon) return;
  rideTypeIcon = name;
  $("subtitle-icon-use").setAttribute("href", `#i-${name}`);
  $("subtitle-icon").removeAttribute("hidden");
  rider.setIcon(riderIcon(name));
}

const labelHtml = ({ name, text }) => `<strong>${escapeHtml(name)}</strong><span>${escapeHtml(text)}</span>`;

/** Everything that depends on the current time ("il y a 8 s", stale state). Runs every few seconds. */
function renderClock() {
  if (!ride) return;
  const view = describeRide(ride, stats, { now: Date.now(), connectionError });

  $("avatar").textContent = view.avatar;
  $("title").textContent = view.title;
  document.title = `${view.title} · Ça roule`;
  $("badge").hidden = false;
  $("badge").dataset.kind = view.badge.kind;
  $("badge").textContent = view.badge.text;
  $("subtitle").textContent = view.subtitle;
  setRideTypeIcon(view.icon);
  setStatus(view.status);
  if (view.mapLabel) (view.phase === "ended" ? finish : rider).setTooltipContent(labelHtml(view.mapLabel));
}

/** Stats and map, after new data has arrived. */
function render() {
  stats = computeStats(rawPoints);
  const ended = ride.endedAt !== null;

  const figures = describeStats(stats);
  $("distance").textContent = figures.distance;
  $("duration").textContent = figures.duration;
  $("speed").textContent = figures.speed;
  $("elevation-gain").textContent = figures.elevationGain;
  $("elevation-gain-note").hidden = figures.elevationGainNote === null;
  $("elevation-gain-note").textContent = figures.elevationGainNote ?? "";

  const latLngs = stats.points.map((p) => [p.lat, p.lon]);
  casing.setLatLngs(latLngs);
  track.setLatLngs(latLngs);
  if (latLngs.length > 0) {
    const last = latLngs.at(-1);
    start.setLatLng(latLngs[0]).addTo(map);
    if (ended) {
      rider.remove();
      finish.setLatLng(last).addTo(map);
    } else {
      rider.setLatLng(last).addTo(map);
    }
    // Fit the whole track on first load and at the end; otherwise follow the rider.
    if (!fitted || ended) {
      map.fitBounds(track.getBounds(), { padding: [48, 48], maxZoom: 15 });
      fitted = true;
    } else {
      map.panTo(last);
    }
  }
  renderClock();
}

function renderUnavailable() {
  $("title").textContent = UNAVAILABLE.title;
  $("badge").hidden = true;
  $("subtitle").textContent = UNAVAILABLE.subtitle;
  setStatus(UNAVAILABLE.status);
}

// --- Polling ---------------------------------------------------------------------------------

let pollTimer = null;
let clockTimer = null;
let stopped = false;

async function refresh() {
  try {
    const res = await fetch(`/api/view/${encodeURIComponent(rideId)}?after=${lastTrackPointPacketT}`);
    if (res.status === 404) {
      stopTimers();
      renderUnavailable();
      return;
    }
    if (!res.ok) throw new Error(`HTTP ${res.status}`);

    const data = await res.json();
    connectionError = false;
    ride = data;
    for (const packet of data.packets) {
      rawPoints.push(...packet.p);
      lastTrackPointPacketT = Math.max(lastTrackPointPacketT, packet.t);
    }
    // Keep points sorted by time, whatever the order packets arrived in.
    rawPoints.sort((a, b) => a.t - b.t);
    render();
    if (data.endedAt !== null) stopTimers();
  } catch (err) {
    console.error(err);
    connectionError = true;
    if (ride) renderClock();
    else setStatus(LOAD_ERROR);
  }
  if (!stopped) pollTimer = setTimeout(refresh, nextRefreshDelay(rawPoints.at(-1)?.t, Date.now()));
}

function stopTimers() {
  stopped = true;
  clearTimeout(pollTimer);
  clearInterval(clockTimer);
}

// Each poll schedules the next one; polling stops once the ride has ended or is unknown (see stopTimers()).
clockTimer = setInterval(renderClock, CLOCK_MS);
refresh();
