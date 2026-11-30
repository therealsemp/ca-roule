// Tracking page: polls the public view API every 30 s and draws the ride on a Leaflet map.
import { computeStats } from "./stats.js";

const REFRESH_MS = 30_000;
/** How often the "il y a 8 s" texts and the stale state are recomputed between two polls. */
const CLOCK_MS = 5_000;
const STALE_AFTER_MS = 5 * 60_000;

const rideId = location.pathname.split("/").pop();
const $ = (id) => document.getElementById(id);
const cssVar = (name) => getComputedStyle(document.documentElement).getPropertyValue(name).trim();

// --- Formatting (French) ---------------------------------------------------------------------

const number1 = new Intl.NumberFormat("fr-FR", { minimumFractionDigits: 1, maximumFractionDigits: 1 });
const timeFormat = new Intl.DateTimeFormat("fr-FR", { hour: "2-digit", minute: "2-digit" });
/** "11 h 42" */
const formatTime = (t) => timeFormat.format(t).replace(":", " h ");

/** "12 min", "1 h 05" */
function formatDuration(ms) {
  const minutes = Math.floor(ms / 60_000);
  if (minutes < 60) return `${minutes} min`;
  return `${Math.floor(minutes / 60)} h ${String(minutes % 60).padStart(2, "0")}`;
}

/** "il y a 8 s", "il y a 12 min", "il y a 1 h 05" */
function formatAge(ms) {
  const seconds = Math.max(0, Math.floor(ms / 1000));
  if (seconds < 60) return `il y a ${seconds} s`;
  return `il y a ${formatDuration(ms)}`;
}

/** "de Julien", "d'Alex" */
const ofName = (name) => (/^[aeiouyhàâéèêëîïôöûü]/i.test(name) ? `d'${name}` : `de ${name}`);

const escapeHtml = (text) => text.replace(/[&<>"']/g, (c) => `&#${c.charCodeAt(0)};`);

// --- Map -------------------------------------------------------------------------------------

// Base map: Stadia Maps "OSM Bright". No API key on localhost; once deployed, the site's domain
// must be authorised in a (free) Stadia Maps account.
const map = L.map("map").setView([46.6, 2.5], 5);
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
const rider = L.marker([0, 0], {
  icon: L.divIcon({ className: "", html: `<div class="rider live">${icon("bike")}</div>`, iconSize: [40, 40] }),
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
let lastBatchT = 0;
let ride = null;
let stats = null;
let fitted = false;
let connectionError = false;

/** One of: waiting, live, stale, ended. */
function phase() {
  if (ride.endedAt !== null) return "ended";
  if (stats.lastT === null) return "waiting";
  return Date.now() - stats.lastT > STALE_AFTER_MS ? "stale" : "live";
}

// --- Rendering -------------------------------------------------------------------------------

function setBadge(kind, text) {
  const badge = $("badge");
  badge.hidden = false;
  badge.dataset.kind = kind;
  badge.textContent = text;
}

function setStatus(kind, iconName, title, text = "") {
  $("status").dataset.kind = kind;
  $("status-icon").setAttribute("href", `#i-${iconName}`);
  $("status-title").textContent = title;
  $("status-text").textContent = text;
}

/** Everything that depends on the current time ("il y a 8 s", stale state). Runs every few seconds. */
function renderClock() {
  if (!ride) return;
  const p = phase();
  const name = ride.cyclist;
  const startedAt = stats.firstT ?? ride.startedAt;
  const age = stats.lastT === null ? "" : formatAge(Date.now() - stats.lastT);

  $("avatar").textContent = name.charAt(0).toUpperCase();
  $("title").textContent = p === "ended" ? `Sortie ${ofName(name)} terminée` : `${name} est en sortie`;
  document.title = `${$("title").textContent} · Ça roule`;

  if (p === "ended") {
    setBadge("ended", "Terminée");
    $("subtitle").textContent = `Sortie démarrée à ${formatTime(startedAt)}, terminée à ${formatTime(ride.endedAt)}`;
    setStatus("ended", "check", `Sortie terminée à ${formatTime(ride.endedAt)}.`, `${name} a arrêté le suivi.`);
    finish.setTooltipContent(`<strong>${escapeHtml(name)}</strong><span>arrivée à ${formatTime(ride.endedAt)}</span>`);
    return;
  }

  if (p === "waiting") {
    setBadge("neutral", "En attente");
    $("subtitle").textContent = `Sortie démarrée à ${formatTime(startedAt)}`;
    setStatus("neutral", "hourglass", "En attente de la première position…", "La carte s'affichera dès qu'elle arrivera.");
  } else {
    $("subtitle").textContent = `Dernière position : ${age}`;
    rider.setTooltipContent(`<strong>${escapeHtml(name)}</strong><span>${age}</span>`);
    if (p === "live") {
      setBadge("live", "En direct");
      setStatus("ok", "shield", "Le suivi fonctionne normalement.", "La dernière position a bien été reçue.");
    } else {
      setBadge("stale", "Pas de nouvelles");
      setStatus(
        "warn",
        "alert",
        `Pas de nouvelles depuis ${formatTime(stats.lastT)}.`,
        "Le téléphone a peut-être perdu le réseau. La carte se mettra à jour dès son retour.",
      );
    }
  }

  if (connectionError) setStatus("error", "offline", "Problème de connexion.", "Nouvel essai dans quelques secondes…");
}

/** Stats and map, after new data has arrived. */
function render() {
  stats = computeStats(rawPoints);
  const ended = ride.endedAt !== null;

  $("distance").textContent = `${number1.format(stats.distanceM / 1000)} km`;
  $("duration").textContent = stats.firstT === null ? "–" : formatDuration(stats.lastT - stats.firstT);
  $("speed").textContent = stats.avgSpeedKmh === null ? "–" : `${number1.format(stats.avgSpeedKmh)} km/h`;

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
  $("title").textContent = "Cette sortie n'est plus disponible";
  $("badge").hidden = true;
  $("subtitle").textContent = "Le lien est peut-être incorrect, ou la sortie a été supprimée.";
  setStatus("neutral", "alert", "Sortie introuvable.");
}

// --- Polling ---------------------------------------------------------------------------------

let pollTimer = null;
let clockTimer = null;

async function refresh() {
  try {
    const res = await fetch(`/api/view/${encodeURIComponent(rideId)}?after=${lastBatchT}`);
    if (res.status === 404) {
      stopTimers();
      renderUnavailable();
      return;
    }
    if (!res.ok) throw new Error(`HTTP ${res.status}`);

    const data = await res.json();
    connectionError = false;
    ride = data;
    for (const batch of data.batches) {
      rawPoints.push(...batch.points);
      lastBatchT = Math.max(lastBatchT, batch.t);
    }
    // Keep points sorted by time, whatever the order batches arrived in.
    rawPoints.sort((a, b) => a.t - b.t);
    render();
    if (data.endedAt !== null) stopTimers();
  } catch (err) {
    console.error(err);
    connectionError = true;
    if (ride) renderClock();
    else setStatus("error", "offline", "Impossible de charger la sortie.", "Nouvel essai dans quelques secondes…");
  }
}

function stopTimers() {
  clearInterval(pollTimer);
  clearInterval(clockTimer);
}

// Polling stops once the ride has ended or is unknown (see stopTimers()).
pollTimer = setInterval(refresh, REFRESH_MS);
clockTimer = setInterval(renderClock, CLOCK_MS);
refresh();
