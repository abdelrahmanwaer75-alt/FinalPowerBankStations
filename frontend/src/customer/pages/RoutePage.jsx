import { useEffect, useMemo, useRef, useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import L from "leaflet";
import "leaflet/dist/leaflet.css";
import "../styles/details.css";
import "../styles/workflow.css";
import { api } from "../../shared/services/api.js";
import { observeLeafletSize } from "../../shared/utils/observeLeafletSize.js";
import { useI18n } from "../../shared/i18n/index.jsx";
import { stationText } from "../../shared/utils/station.js";
import { planRoute as planRouteOverStreets, stationHasUnits } from "../../shared/routing/streetGraph.js";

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

function escapeHtml(value) {
  return String(value ?? "").replace(/[&<>"']/g, (character) => {
    const map = { "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" };
    return map[character];
  });
}

/**
 * Route planning with the site's own A* and UCS on a real street graph.
 * Every station is on the map with its details; the customer picks a station
 * and a starting point, and the search draws the streets between them.
 */
export default function RoutePage() {
  const { t, lang } = useI18n();
  const [searchParams] = useSearchParams();
  const initialStation = Number(searchParams.get("station")) || null;

  const [stations, setStations] = useState([]);
  const [loading, setLoading] = useState(true);
  const [originText, setOriginText] = useState("");
  const [origin, setOrigin] = useState(null);
  const [chosenId, setChosenId] = useState(initialStation);
  const [mode, setMode] = useState("WALKING");
  const [route, setRoute] = useState(null);
  const [options, setOptions] = useState([]);
  const [activeOption, setActiveOption] = useState(0);
  const [noUnits, setNoUnits] = useState(false);
  const [busy, setBusy] = useState("");
  const [error, setError] = useState("");
  const [note, setNote] = useState("");

  const mapElRef = useRef(null);
  const mapRef = useRef(null);
  const routeLayersRef = useRef([]);
  const optionsRef = useRef([]);
  const originMarkerRef = useRef(null);
  const stationLayerRef = useRef(null);
  const stationMarkersRef = useRef(new Map());

  const chosen = useMemo(
    () => stations.find((row) => Number(row.id) === Number(chosenId)) || null,
    [stations, chosenId],
  );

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

  // The starting point is the customer's own location, asked for once when the
  // page opens. If it is refused, tapping the map or typing an address works.
  useEffect(() => {
    if (typeof navigator === "undefined" || !navigator.geolocation) return undefined;
    let cancelled = false;
    navigator.geolocation.getCurrentPosition(
      ({ coords }) => {
        if (cancelled) return;
        const point = { lat: coords.latitude, lng: coords.longitude };
        setOrigin(point);
        setOriginText(t("Current location"));
        mapRef.current?.setView([point.lat, point.lng], 14);
      },
      () => {
        /* refused or unavailable: the map tap and the address box still work */
      },
      { enableHighAccuracy: true, timeout: 8000, maximumAge: 60000 },
    );
    return () => {
      cancelled = true;
    };
  }, [t]);

  // One map for the whole page: it is built once, after the stations arrive.
  useEffect(() => {
    const mapEl = mapElRef.current;
    if (!mapEl || mapRef.current) return undefined;
    const map = L.map(mapEl).setView([31.2, 29.95], 11);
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
      routeLayersRef.current = [];
      originMarkerRef.current = null;
      stationLayerRef.current = null;
    };
  }, [loading, t]);

  // Every station is a marker with its details. The markers are built once;
  // choosing one only restyles it, so its popup stays open.
  useEffect(() => {
    const map = mapRef.current;
    if (!map || !stations.length) return;
    if (stationLayerRef.current) map.removeLayer(stationLayerRef.current);
    const group = L.layerGroup();
    const markers = new Map();
    stations.forEach((station) => {
      const marker = L.circleMarker(
        [Number(station.latitude), Number(station.longitude)],
        { radius: 8, color: "#1f6feb", fillColor: "#60a5fa", fillOpacity: 0.9, weight: 2 },
      );
      marker.bindPopup(
        `<div style="min-width:200px;line-height:1.5">` +
          `<strong style="font-size:14px">${escapeHtml(stationText(station, lang).name)}</strong><br/>` +
          `<span style="opacity:.75">${t("Station number")}: ${escapeHtml(station.id)}</span><br/>` +
          `<span style="opacity:.75">${escapeHtml([station.address, station.city].filter(Boolean).join(", ") || "—")}</span><hr style="margin:6px 0;opacity:.2"/>` +
          `<b>${t("Available PowerBanks")}:</b> ${escapeHtml(station.availableCount ?? 0)} / ${escapeHtml(station.totalCapacity ?? 0)}<br/>` +
          `<b>${t("Opening hours")}:</b> ${escapeHtml(station.openingHours || "24/7")}` +
          (station.contactPhone ? `<br/><b>${t("Phone")}:</b> ${escapeHtml(station.contactPhone)}` : "") +
          `</div>`,
      );
      marker.on("click", () => {
        setChosenId(Number(station.id));
        setError("");
      });
      marker.addTo(group);
      markers.set(Number(station.id), marker);
    });
    group.addTo(map);
    stationLayerRef.current = group;
    stationMarkersRef.current = markers;
    const bounds = L.latLngBounds(
      stations.map((row) => [Number(row.latitude), Number(row.longitude)]),
    );
    map.fitBounds(bounds.pad(0.2), { maxZoom: 13 });
  }, [stations, t]);

  useEffect(() => {
    const markers = stationMarkersRef.current;
    if (!markers.size) return;
    markers.forEach((marker, id) => {
      const selected = Number(id) === Number(chosenId);
      marker.setStyle({
        radius: selected ? 12 : 8,
        color: selected ? "#16a34a" : "#1f6feb",
        fillColor: selected ? "#16a34a" : "#60a5fa",
      });
      if (selected) marker.openPopup();
    });
  }, [chosenId, stations]);

  // The starting point the customer picked.
  useEffect(() => {
    const map = mapRef.current;
    if (!map) return;
    if (originMarkerRef.current) map.removeLayer(originMarkerRef.current);
    originMarkerRef.current = null;
    if (!origin) return;
    originMarkerRef.current = L.circleMarker([origin.lat, origin.lng], {
      radius: 9,
      color: "#dc2626",
      fillColor: "#f87171",
      fillOpacity: 0.9,
      weight: 2,
    })
      .addTo(map)
      .bindPopup(t("Starting point"));
  }, [origin, t]);

  async function resolveOrigin() {
    // A typed address beats a point picked earlier, so the box is never ignored.
    const typed = originText.trim();
    const labels = [t("Point chosen on the map"), t("Current location")];
    const useTyped = typed && !labels.includes(typed);
    if (!useTyped && origin) return origin;
    if (!typed) {
      throw new Error(t("Pick your starting point on the map first."));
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

  /** Promotes one option to the chosen route: solid line, numbers above the map updated. */
  function selectOption(index) {
    const map = mapRef.current;
    const list = optionsRef.current;
    const picked = list[index];
    if (!map || !picked) return;
    routeLayersRef.current.forEach((layer, position) => {
      const chosenNow = position === index;
      layer.setStyle({
        color: chosenNow ? "#1f6feb" : "#475467",
        weight: chosenNow ? 6 : 5,
        opacity: 0.95,
        dashArray: chosenNow ? null : "10 8",
      });
      if (chosenNow) layer.bringToFront();
    });
    setActiveOption(index);
    const metres = picked.distanceMeters ?? polylineMetres(picked.points);
    setRoute((previous) =>
      previous
        ? {
            ...previous,
            distance: `${(metres / 1000).toFixed(2)} ${t("km")}`,
            duration: `${Math.max(1, Math.round(picked.durationSeconds / 60))} ${t("min")}`,
          }
        : previous,
    );
  }

  async function planRoute() {
    const map = mapRef.current;
    if (!map) return;
    setBusy(t("Planning…"));
    setError("");
    try {
      const start = await resolveOrigin();
      const candidates = chosen ? [chosen] : stations;
      const plan = await planRouteOverStreets({
        origin: start,
        stations: candidates,
        mode,
        // A station the customer picked by hand is honoured as-is; otherwise the
        // planner skips closed and empty stations.
        requireAvailable: !chosen,
      });
      if (plan.status === "OUTSIDE_AREA") {
        throw new Error(
          t("This point is outside the areas the site plans routes for right now."),
        );
      }
      if (plan.status === "NO_ROUTE" || !plan.station) {
        throw new Error(t("No street route was found from this point."));
      }

      // One line per option: the chosen route solid, the alternatives dashed, like a maps app.
      const list = Array.isArray(plan.routes) && plan.routes.length
        ? plan.routes
        : [{
            kind: "primary",
            points: plan.points,
            distanceMeters: plan.distanceMeters,
            durationSeconds: plan.durationSeconds,
          }];
      routeLayersRef.current.forEach((layer) => map.removeLayer(layer));
      routeLayersRef.current = list.map((option, index) => {
        const layer = L.polyline(option.points, {
          color: index === 0 ? "#1f6feb" : "#475467",
          weight: index === 0 ? 6 : 5,
          opacity: index === 0 ? 0.95 : 0.95,
          dashArray: index === 0 ? null : "10 8",
        }).addTo(map);
        layer.on("click", () => selectOption(index));
        return layer;
      });
      // Fit every option, not just the chosen one, so the alternatives are on screen too.
      const allPoints = list.flatMap((option) => option.points);
      map.fitBounds(L.latLngBounds(allPoints.length ? allPoints : plan.points).pad(0.12));

      optionsRef.current = list;
      setOptions(list);
      setActiveOption(0);
      const first = list[0];
      const metres = first.distanceMeters ?? polylineMetres(first.points);
      setChosenId(Number(plan.station.id));
      setRoute({
        station: plan.station,
        distance: `${(metres / 1000).toFixed(2)} ${t("km")}`,
        duration: `${Math.max(1, Math.round(first.durationSeconds / 60))} ${t("min")}`,
        expanded: plan.expanded,
        ucsExpanded: plan.ucsExpanded,
        candidates: plan.candidates,
        source: plan.source,
        optionCount: list.length,
      });
      // Also warn when the customer picked a station that has no units left.
      setNoUnits(Boolean(plan.noUnitsNearby) || (chosen ? !stationHasUnits(chosen) : false));
      setNote(
        plan.noUnitsNearby
          ? t("No PowerBank is available at the stations near you right now.")
          : t(
              "Route computed by A* on OpenStreetMap street data. Map data © OpenStreetMap contributors.",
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

        {noUnits && route?.station ? (
          <div className="data-banner is-info" role="status">
            {t("No PowerBank is available at the stations near you right now.")}{" "}
            {t("The nearest station is {name}, with {count} units available.", {
              name: stationText(route.station, lang).name,
              count: Number(route.station.availableCount || 0),
            })}
          </div>
        ) : null}

        <section className="workflow-head">
          <div>
            <p className="label">{t("Route planning")}</p>
            <h1>{t("Directions to a station")}</h1>
            <p className="muted-lg">
              {chosen ? `${chosen.id} · ${chosen.name}` : ""}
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
                  onKeyDown={(event) => {
                    if (event.key === "Enter") {
                      event.preventDefault();
                      planRoute();
                    }
                  }}
                />
              </label>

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

              {options.length > 1 ? (
                <div className="route-options" role="list" aria-label={t("Route options")}>
                  {options.map((option, index) => {
                    const metres = option.distanceMeters ?? polylineMetres(option.points);
                    const minutes = Math.max(1, Math.round(option.durationSeconds / 60));
                    const selected = index === activeOption;
                    return (
                      <button
                        key={`${option.kind}-${index}`}
                        type="button"
                        role="listitem"
                        className={`route-option${selected ? " is-selected" : ""}`}
                        aria-pressed={selected}
                        onClick={() => selectOption(index)}
                      >
                        <span className={`route-option__line${selected ? "" : " is-dashed"}`} aria-hidden="true" />
                        <span className="route-option__text">
                          <strong>
                            {index === 0 ? t("Fastest route") : t("Alternative {n}", { n: index })}
                          </strong>
                          <span className="muted small">
                            {(metres / 1000).toFixed(2)} {t("km")} · {minutes} {t("min")}
                          </span>
                        </span>
                        {selected ? <span className="route-option__badge">{t("Selected")}</span> : null}
                      </button>
                    );
                  })}
                </div>
              ) : null}

              {route ? (
                <p className="muted small" id="search-stats">
                  {t(
                    "A* checked {expanded} nodes; UCS checked {ucs} for the same cost.",
                    { expanded: route.expanded, ucs: route.ucsExpanded },
                  )}{" "}
                  {t("Compared {count} stations.", { count: route.candidates })}
                  {" "}
                  {route.source === "service"
                    ? t("Computed by the Python routing service.")
                    : t("Computed in your browser.")}
                </p>
              ) : null}

              {chosen ? (
                <Link
                  className="btn-secondary"
                  to={`/station?id=${chosen.id}`}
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
