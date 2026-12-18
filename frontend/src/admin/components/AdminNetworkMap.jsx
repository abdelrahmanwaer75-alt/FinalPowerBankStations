import { useEffect, useRef, useState } from "react";
import L from "leaflet";
import "leaflet/dist/leaflet.css";
import { useI18n } from "../../shared/i18n/index.jsx";
import {
  areaFor,
  pathLatLngs,
  planToStations,
  uniformCostSearch,
} from "../../shared/routing/streetGraph.js";

/**
 * The admin network map, plus the same route search the customer page uses:
 * click a point, pick a mode, and the search names the best station and draws
 * the streets it would take.
 */
export default function AdminNetworkMap({ stations }) {
  const { t } = useI18n();
  const containerRef = useRef(null);
  const mapRef = useRef(null);
  const originRef = useRef(null);
  const routeRef = useRef(null);
  const [mode, setMode] = useState("WALKING");
  const [origin, setOrigin] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [plan, setPlan] = useState(null);

  useEffect(() => {
    if (!containerRef.current) return undefined;
    const first = stations[0];
    const center = first
      ? [first.latitude, first.longitude]
      : [30.0444, 31.2357];
    const map = L.map(containerRef.current).setView(center, 12);
    mapRef.current = map;
    L.tileLayer("https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png", {
      attribution: "&copy; OpenStreetMap",
    }).addTo(map);

    stations.forEach((station) => {
      const color = station.status === "ACTIVE" ? "#16a34a" : "#dc2626";
      const marker = L.circleMarker([station.latitude, station.longitude], {
        radius: 9,
        color,
        fillColor: color,
        fillOpacity: 0.85,
      }).addTo(map);
      marker.bindPopup(
        `<div style="min-width:210px;line-height:1.45">` +
          `<strong style="font-size:14px">${station.name}</strong><br/>` +
          `<span style="opacity:.8">${station.address || "—"}, ${station.city || "—"}</span><hr style="margin:6px 0;opacity:.2"/>` +
          `<b>${t("Status")}:</b> ${station.status === "ACTIVE" ? t("Open") : t("Closed")}<br/>` +
          `<b>${t("PowerBanks")}:</b> ${station.availableCount ?? 0} / ${station.totalCapacity ?? 0}<br/>` +
          `<b>${t("Free slots")}:</b> ${Math.max(0, Number(station.totalCapacity || 0) - Number(station.availableCount || 0))}<br/>` +
          `<b>${t("Hours")}:</b> ${station.openingHours || "24/7"}<br/>` +
          (station.contactPhone ? `<b>${t("Phone")}:</b> ${station.contactPhone}<br/>` : "") +
          (station.description ? `<b>${t("Notes")}:</b> ${station.description}<br/>` : "") +
          `<small style="opacity:.7">(${Number(station.latitude).toFixed(4)}, ${Number(station.longitude).toFixed(4)})</small>` +
          `</div>`,
      );
    });

    map.on("click", (event) => {
      setOrigin({ lat: event.latlng.lat, lng: event.latlng.lng });
      setPlan(null);
      setError("");
      if (originRef.current) map.removeLayer(originRef.current);
      // A circle marker needs no icon files, so nothing can 404 here.
      originRef.current = L.circleMarker([event.latlng.lat, event.latlng.lng], {
        radius: 9,
        color: "#dc2626",
        fillColor: "#f87171",
        fillOpacity: 0.9,
        weight: 2,
      })
        .addTo(map)
        .bindPopup(t("Starting point"));
      if (routeRef.current) {
        map.removeLayer(routeRef.current);
        routeRef.current = null;
      }
    });

    const timer = window.setTimeout(() => map.invalidateSize(), 150);
    return () => {
      window.clearTimeout(timer);
      map.remove();
      mapRef.current = null;
    };
  }, [stations, t]);

  async function planRoute() {
    if (!origin || !mapRef.current) {
      setError(t("Click a point on the map first."));
      return;
    }
    setBusy(true);
    setError("");
    try {
      const area = await areaFor(origin.lat, origin.lng);
      if (!area) {
        throw new Error(t("This point is outside the areas the site plans routes for right now."));
      }
      const graph = area.graph;
      const candidates = stations.filter((row) => {
        const lat = Number(row.latitude);
        const lng = Number(row.longitude);
        const { minLat, maxLat, minLon, maxLon } = graph.bounds;
        return lat >= minLat && lat <= maxLat && lng >= minLon && lng <= maxLon;
      });
      const result = planToStations(graph, origin.lat, origin.lng, candidates, mode, "A_STAR");
      if (!result) {
        throw new Error(t("No street route was found from this point."));
      }
      const best = result.best;
      const comparison = uniformCostSearch(graph, result.origin.node, best.snapped.node, mode);
      const points = pathLatLngs(graph, best.result.path);
      if (routeRef.current) mapRef.current.removeLayer(routeRef.current);
      routeRef.current = L.polyline(points, { color: "#1f6feb", weight: 5 }).addTo(mapRef.current);
      mapRef.current.fitBounds(L.latLngBounds(points).pad(0.12));
      setPlan({
        station: best.station,
        minutes: Math.max(1, Math.round(best.result.cost / 60)),
        expanded: best.result.expanded,
        ucs: comparison.expanded,
        sameCost: Math.abs((comparison.cost ?? -1) - best.result.cost) < 0.5,
        compared: result.runs.length,
      });
    } catch (cause) {
      setError(cause.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <div>
      <div className="admin-network-map" ref={containerRef} />
      <div className="admin-filter" style={{ marginTop: "12px" }}>
        <label>
          {t("Travel mode")}
          <select value={mode} onChange={(event) => setMode(event.target.value)}>
            <option value="WALKING">{t("Walking")}</option>
            <option value="DRIVING">{t("Driving")}</option>
          </select>
        </label>
        <button type="button" onClick={planRoute} disabled={busy}>
          {busy ? t("Planning…") : t("Find the best station")}
        </button>
        <span className="muted small">{t("Click a point on the map to start.")}</span>
      </div>
      {error ? (
        <p className="muted small" role="alert">{error}</p>
      ) : null}
      {plan ? (
        <p className="muted small">
          {t("Best station: {station} · {minutes} min", {
            station: `${plan.station.id} · ${plan.station.name}`,
            minutes: plan.minutes,
          })}
          {" "}
          {t("A* checked {expanded} nodes; UCS checked {ucs} for the same cost.", {
            expanded: plan.expanded,
            ucs: plan.ucs,
          })}
        </p>
      ) : null}
    </div>
  );
}
