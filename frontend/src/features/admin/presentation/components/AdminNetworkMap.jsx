import { useEffect, useRef, useState } from "react";
import L from "leaflet";
import "leaflet/dist/leaflet.css";
import { useI18n } from "../../../../shared/i18n/index.jsx";
import { formatOpeningHours } from "../../../../shared/utils/locale.js";
import { planRoute as planRouteOverStreets } from "../../../station/domain/streetGraph.js";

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
    // A station without coordinates must not take the whole map down with it.
    const placed = stations.filter(
      (station) =>
        Number.isFinite(Number(station.latitude)) &&
        Number.isFinite(Number(station.longitude)),
    );
    const first = placed[0];
    const center = first
      ? [Number(first.latitude), Number(first.longitude)]
      : [30.0444, 31.2357];
    const map = L.map(containerRef.current).setView(center, 12);
    mapRef.current = map;
    L.tileLayer("https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png", {
      attribution: "&copy; OpenStreetMap",
    }).addTo(map);

    placed.forEach((station) => {
      const color = station.status === "ACTIVE" ? "#16a34a" : "#dc2626";
      const marker = L.circleMarker([Number(station.latitude), Number(station.longitude)], {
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
          `<b>${t("Hours")}:</b> ${formatOpeningHours(station.openingHours)}<br/>` +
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
      // The admin map inspects the whole network, so it routes to the nearest station
      // whatever its stock level; only the customer page filters by availability.
      const plan = await planRouteOverStreets({ origin, stations, mode, requireAvailable: false });
      if (plan.status === "OUTSIDE_AREA") {
        throw new Error(t("This point is outside the areas the site plans routes for right now."));
      }
      if (plan.status === "NO_ROUTE" || !plan.station) {
        throw new Error(t("No street route was found from this point."));
      }
      if (routeRef.current) mapRef.current.removeLayer(routeRef.current);
      routeRef.current = L.polyline(plan.points, { color: "#1f6feb", weight: 5 }).addTo(mapRef.current);
      mapRef.current.fitBounds(L.latLngBounds(plan.points).pad(0.12));
      setPlan({
        station: plan.station,
        minutes: Math.max(1, Math.round(plan.durationSeconds / 60)),
        expanded: plan.expanded,
        ucs: plan.ucsExpanded,
        sameCost: plan.sameCost,
        compared: plan.candidates,
        source: plan.source,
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
          {" "}
          {plan.source === "service"
            ? t("Computed by the Python routing service.")
            : t("Computed in your browser.")}
        </p>
      ) : null}
    </div>
  );
}
