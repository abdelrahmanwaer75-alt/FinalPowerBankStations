import { useEffect, useRef, useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import L from "leaflet";
import "leaflet/dist/leaflet.css";
import "../styles/details.css";
import "../styles/workflow.css";
import { api } from "../../shared/services/api.js";
import { observeLeafletSize } from "../../shared/utils/observeLeafletSize.js";
import { useI18n } from "../../shared/i18n/index.jsx";
import {
  aStarSearch,
  areaFor,
  pathLatLngs,
  planToStations,
  uniformCostSearch,
} from "../../shared/routing/streetGraph.js";

/** Metres per second the search assumes for each mode. */
const SPEED = { WALKING: 1.4, DRIVING: 8.3 };

function polylineMetres(points) {
  let total = 0;
  for (let index = 1; index < points.length; index += 1) {
    const [aLat, aLng] = points[index - 1];
    const [bLat, bLng] = points[index];
    const p = Math.PI / 180;
    const dLat = (bLat - aLat) * p;
    const dLng = (bLng - aLng) * p;
    const h =
      Math.sin(dLat / 2) ** 2 +
      Math.cos(aLat * p) * Math.cos(bLat * p) * Math.sin(dLng / 2) ** 2;
    total += 2 * 6371000 * Math.asin(Math.sqrt(h));
  }
  return total;
}

/**
 * Route planning with the site's own A* and UCS on a real street graph.
 * The customer picks a point; the search picks the station and the streets.
 */
export default function RoutePage() {
  const { t } = useI18n();
  const [searchParams] = useSearchParams();
  const stationId = Number(searchParams.get("station"));

  const [stations, setStations] = useState([]);
  const [loading, setLoading] = useState(true);
  const [originText, setOriginText] = useState("");
  const [origin, setOrigin] = useState(null);
  const [mode, setMode] = useState("WALKING");
  const [route, setRoute] = useState(null);
  const [busy, setBusy] = useState("");
  const [error, setError] = useState("");
  const [note, setNote] = useState(
    t("Pick a starting point on the map, or use your location, and the search finds the closest station along the streets."),
  );

  const mapElRef = useRef(null);
  const mapRef = useRef(null);
  const routeRef = useRef(null);
  const originMarkerRef = useRef(null);
  const stationLayerRef = useRef(null);
  const abortRef = useRef(null);

  useEffect(() => {
    let cancelled = false;
    api.stations
      .list()
      .then((data) => {
        if (cancelled) return;
        const rows = Array.isArray(data) ? data : data?.content || [];
        setStations(rows.filter((row) => Number.isFinite(Number(row.latitude))));
      })
      .catch((cause) => {
        if (!cancelled) setError(cause.message);
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, []);

  const chosen = stationId
    ? stations.find((row) => Number(row.id) === stationId) || null
    : null;

  useEffect(() => {
    const mapEl = mapElRef.current;
    if (!mapEl || mapRef.current) return undefined;
    const centre = chosen
      ? [Number(chosen.latitude), Number(chosen.longitude)]
      : [31.2, 29.95];
    const map = L.map(mapEl).setView(centre, chosen ? 14 : 12);
    mapRef.current = map;
    L.tileLayer("https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png", {
      maxZoom: 19,
      attribution: `&copy; <a href="https://www.openstreetmap.org/copyright">${t("OpenStreetMap")}</a> contributors`,
    }).addTo(map);
    map.on("click", (event) => {
      setOrigin({ lat: event.latlng.lat, lng: event.latlng.lng });
      setOriginText(t("Point chosen on the map"));
      setError("");
    });
    const stopObserving = observeLeafletSize(map, mapEl);
    return () => {
      stopObserving();
      map.remove();
      mapRef.current = null;
      routeRef.current = null;
      originMarkerRef.current = null;
      stationLayerRef.current = null;
    };
    // The map element only exists once the stations have loaded, so the effect
    // has to run again when that flips.
  }, [chosen, loading, t]);

  useEffect(() => () => abortRef.current?.abort(), []);

  function useLocation() {
    if (!navigator.geolocation) {
      setError(t("Your browser does not support location access."));
      return;
    }
    navigator.geolocation.getCurrentPosition(
      ({ coords }) => {
        setOrigin({ lat: coords.latitude, lng: coords.longitude });
        setOriginText(t("Current location"));
        setError("");
      },
      () =>
        setError(
          t("Location permission was not granted. You can pick a point on the map instead."),
        ),
      { enableHighAccuracy: true, timeout: 10000, maximumAge: 60000 },
    );
  }

  async function resolveOrigin() {
    if (origin) return origin;
    if (!originText.trim()) {
      throw new Error(t("Pick a point on the map or use your location."));
    }
    const response = await fetch(
      `https://nominatim.openstreetmap.org/search?format=jsonv2&limit=1&countrycodes=eg&q=${encodeURIComponent(originText.trim())}`,
      { headers: { Accept: "application/json" } },
    );
    const found = await response.json();
    if (!response.ok || !found.length) {
      throw new Error(
        t("No matching starting location was found. Try a more specific address."),
      );
    }
    const point = { lat: Number(found[0].lat), lng: Number(found[0].lon) };
    setOrigin(point);
    return point;
  }

  async function planRoute() {
    const map = mapRef.current;
    if (!map) return;
    setBusy(t("Planning…"));
    setError("");
    try {
      const start = await resolveOrigin();
      const area = await areaFor(start.lat, start.lng);
      if (!area) {
        throw new Error(
          t("This point is outside the areas the site plans routes for right now."),
        );
      }
      const graph = area.graph;
      const candidates = chosen
        ? [chosen]
        : stations.filter((row) => {
            const lat = Number(row.latitude);
            const lng = Number(row.longitude);
            const { minLat, maxLat, minLon, maxLon } = graph.bounds;
            return lat >= minLat && lat <= maxLat && lng >= minLon && lng <= maxLon;
          });
      if (!candidates.length) {
        throw new Error(t("No station is covered by the street graph for this point."));
      }

      const plan = planToStations(graph, start.lat, start.lng, candidates, mode, "A_STAR");
      if (!plan) {
        throw new Error(t("No street route was found from this point."));
      }
      const best = plan.best;
      const comparison = uniformCostSearch(
        graph,
        plan.origin.node,
        best.snapped.node,
        mode,
      );
      const points = pathLatLngs(graph, best.result.path);
      const metres = polylineMetres(points);

      if (originMarkerRef.current) map.removeLayer(originMarkerRef.current);
      originMarkerRef.current = L.marker([start.lat, start.lng])
        .addTo(map)
        .bindPopup(t("Starting point"));

      if (routeRef.current) map.removeLayer(routeRef.current);
      routeRef.current = L.polyline(points, {
        color: "#1f6feb",
        weight: 5,
        opacity: 0.9,
      }).addTo(map);

      if (stationLayerRef.current) map.removeLayer(stationLayerRef.current);
      stationLayerRef.current = L.layerGroup(
        candidates.map((row) =>
          L.circleMarker([Number(row.latitude), Number(row.longitude)], {
            radius: Number(row.id) === Number(best.station.id) ? 11 : 7,
            color: Number(row.id) === Number(best.station.id) ? "#16a34a" : "#64748b",
            fillColor: Number(row.id) === Number(best.station.id) ? "#16a34a" : "#94a3b8",
            fillOpacity: 0.85,
          }).bindPopup(`${row.id} · ${row.name}`),
        ),
      ).addTo(map);

      const bounds = L.latLngBounds(points);
      map.fitBounds(bounds.pad(0.12));

      setRoute({
        station: best.station,
        distance: `${(metres / 1000).toFixed(2)} ${t("km")}`,
        duration: `${Math.max(1, Math.round(best.result.cost / 60))} ${t("min")}`,
        expanded: best.result.expanded,
        ucsExpanded: comparison.expanded,
        algorithm: "A*",
        sameCost: Math.abs((comparison.cost ?? -1) - best.result.cost) < 0.5,
        candidates: plan.runs.length,
        snapped: Math.round(plan.origin.distance),
      });
      setNote(
        t(
          "Route computed in your browser by A* on OpenStreetMap street data. Map data © OpenStreetMap contributors.",
        ),
      );
    } catch (cause) {
      setError(cause.message);
    } finally {
      setBusy("");
    }
  }

  return (
    <>
      <a className="skip-link" href="#main-content">{t("Skip to main content")}</a>

      <main id="main-content" className="details-main">
        {error && (
          <div id="banner" className="data-banner is-error" role="alert">
            {error}
          </div>
        )}

        <section className="workflow-head">
          <div>
            <p className="label">{t("Route planning")}</p>
            <h1>{t("Directions to a station")}</h1>
            <p className="muted-lg">
              {route
                ? `${route.station.id} · ${route.station.name}`
                : chosen
                  ? `${chosen.id} · ${chosen.name}`
                  : t("The search picks the closest station for you.")}
            </p>
          </div>
        </section>

        {loading ? (
          <section className="card" role="status">
            <p className="muted">{t("Loading stations…")}</p>
          </section>
        ) : (
          <div className="workflow-grid" id="content">
            <section className="card">
              <div id="route-map" className="route-map">
                <div id="map" ref={mapElRef} />
              </div>
            </section>

            <aside className="card route-controls">
              <h2>{t("Plan your route")}</h2>
              <label className="profile-field">
                <span>{t("Starting location")}</span>
                <input
                  id="origin"
                  name="origin"
                  placeholder={t("Pick a point on the map or type an address…")}
                  value={originText}
                  onChange={(event) => {
                    setOriginText(event.target.value);
                    setOrigin(null);
                  }}
                />
              </label>

              <button
                id="use-location"
                className="btn-secondary"
                type="button"
                onClick={useLocation}
              >{t("Use my location")}</button>

              <label className="profile-field">
                <span>{t("Travel mode")}</span>
                <select
                  id="mode"
                  name="mode"
                  value={mode}
                  onChange={(event) => setMode(event.target.value)}
                >
                  <option value="WALKING">{t("Walking")}</option>
                  <option value="DRIVING">{t("Driving")}</option>
                </select>
              </label>

              <button
                id="show-route"
                className="btn-primary"
                type="button"
                disabled={Boolean(busy)}
                onClick={planRoute}
              >
                {busy || t("Show route")}
              </button>

              <div className="route-summary">
                <div>
                  <span>{t("Distance")}</span>
                  <strong id="distance">{route?.distance || "—"}</strong>
                </div>
                <div>
                  <span>{t("Estimated time")}</span>
                  <strong id="duration">{route?.duration || "—"}</strong>
                </div>
              </div>

              {route ? (
                <p className="muted small" id="search-stats">
                  {t(
                    "A* checked {expanded} nodes; UCS checked {ucs} for the same cost.",
                    { expanded: route.expanded, ucs: route.ucsExpanded },
                  )}
                  {" "}
                  {t("Compared {count} stations.", { count: route.candidates })}
                </p>
              ) : null}

              {route ? (
                <Link
                  className="btn-secondary"
                  to={`/pages/customer/station-details.html?stationId=${route.station.id}`}
                >{t("Open this station")}</Link>
              ) : null}

              <p id="route-note" className="muted small">
                {note}
              </p>
            </aside>
          </div>
        )}
      </main>
    </>
  );
}
