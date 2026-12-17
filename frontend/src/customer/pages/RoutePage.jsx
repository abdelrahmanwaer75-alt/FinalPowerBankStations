import { useEffect, useRef, useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import L from "leaflet";
import "leaflet/dist/leaflet.css";
import "../styles/details.css";
import "../styles/workflow.css";
import { api } from "../../shared/services/api.js";
import { observeLeafletSize } from "../../shared/utils/observeLeafletSize.js";
import { useI18n } from "../../shared/i18n/index.jsx";

const kmBetween = (a, b) => {
  const rad = (n) => (n * Math.PI) / 180;
  const dLat = rad(b.lat - a.lat);
  const dLng = rad(b.lng - a.lng);
  const h =
    Math.sin(dLat / 2) ** 2 +
    Math.cos(rad(a.lat)) *
      Math.cos(rad(b.lat)) *
      Math.sin(dLng / 2) ** 2;
  return 6371 * 2 * Math.asin(Math.sqrt(h));
};

export default function RoutePage() {
  const { t } = useI18n();
  const [searchParams] = useSearchParams();
  const stationId = Number(searchParams.get("station"));

  const [station, setStation] = useState(null);
  const [loading, setLoading] = useState(true);
  const [originText, setOriginText] = useState("");
  const [origin, setOrigin] = useState(null);
  const [mode, setMode] = useState("WALKING");
  const [route, setRoute] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [note, setNote] = useState(
    t("Map and station location use OpenStreetMap. Allow location access or enter a starting address to plan a route."),
  );

  const mapElRef = useRef(null);
  const mapRef = useRef(null);
  const routeRef = useRef(null);
  const originMarkerRef = useRef(null);
  const abortRef = useRef(null);

  useEffect(() => {
    setStation(null);
    setRoute(null);
    setError("");
    if (!stationId) {
      setError(t("No station selected."));
      setLoading(false);
      return undefined;
    }
    const controller = new AbortController();
    setLoading(true);
    api.stations
      .get(stationId, { signal: controller.signal })
      .then((result) => {
        if (!controller.signal.aborted) setStation(result);
      })
      .catch((cause) => {
        if (!controller.signal.aborted)
          setError(cause.message);
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false);
      });
    return () => controller.abort();
  }, [stationId]);

  useEffect(() => {
    const mapEl = mapElRef.current;
    if (!station || !mapEl) return undefined;
    const target = [
      Number(station.latitude),
      Number(station.longitude),
    ];
    if (!target.every(Number.isFinite)) {
      setError(
        t("This station does not have valid map coordinates."),
      );
      return undefined;
    }
    const map = L.map(mapEl).setView(target, 14);
    mapRef.current = map;
    L.tileLayer(
      "https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png",
      {
        maxZoom: 19,
        attribution:
          '&copy; <a href="https://www.openstreetmap.org/copyright">{t("OpenStreetMap")}</a> contributors',
      },
    ).addTo(map);
    L.marker(target)
      .addTo(map)
      .bindPopup(station.name)
      .openPopup();
    const stopObserving = observeLeafletSize(map, mapEl);
    return () => {
      stopObserving();
      map.remove();
      mapRef.current = null;
      routeRef.current = null;
      originMarkerRef.current = null;
    };
  }, [station]);

  useEffect(() => () => abortRef.current?.abort(), []);

  const destination = station
    ? {
        lat: Number(station.latitude),
        lng: Number(station.longitude),
      }
    : null;

  function useLocation() {
    if (!navigator.geolocation) {
      setError(
        t("Your browser does not support location access."),
      );
      return;
    }
    navigator.geolocation.getCurrentPosition(
      ({ coords }) => {
        setOrigin({
          lat: coords.latitude,
          lng: coords.longitude,
        });
        setOriginText(t("Current location"));
        setError("");
        setNote(
          t("Starting location selected. Choose a travel mode and show the route."),
        );
      },
      () =>
        setError(
          t("Location permission was not granted. You can enter a starting address instead."),
        ),
      {
        enableHighAccuracy: true,
        timeout: 10000,
        maximumAge: 60000,
      },
    );
  }

  async function planRoute() {
    if (!destination || !mapRef.current) return;
    abortRef.current?.abort();
    const controller = new AbortController();
    abortRef.current = controller;

    setBusy(true);
    setError("");
    try {
      let start = origin;
      if (!start) {
        if (!originText.trim()) {
          throw new Error(
            t("Use your location or enter a starting address."),
          );
        }
        const response = await fetch(
          `https://nominatim.openstreetmap.org/search?format=jsonv2&limit=1&countrycodes=eg&q=${encodeURIComponent(originText.trim())}`,
          {
            headers: { Accept: "application/json" },
            signal: controller.signal,
          },
        );
        const found = await response.json();
        if (!response.ok || !found.length) {
          throw new Error(
            t("No matching starting location was found. Try a more specific address."),
          );
        }
        start = {
          lat: Number(found[0].lat),
          lng: Number(found[0].lon),
        };
        setOrigin(start);
      }

      const map = mapRef.current;
      if (originMarkerRef.current)
        map.removeLayer(originMarkerRef.current);
      originMarkerRef.current = L.marker([
        start.lat,
        start.lng,
      ])
        .addTo(map)
        .bindPopup(t("Starting point"));

      if (routeRef.current)
        map.removeLayer(routeRef.current);

      let layer;
      let distance;
      let duration;

      if (mode === "DRIVING") {
        const response = await fetch(
          `https://router.project-osrm.org/route/v1/driving/${start.lng},${start.lat};${destination.lng},${destination.lat}?overview=full&geometries=geojson`,
          { signal: controller.signal },
        );
        const data = await response.json();
        if (
          !response.ok ||
          data.code !== "Ok" ||
          !data.routes?.length
        ) {
          throw new Error(
            t("A driving route could not be calculated for these locations."),
          );
        }
        const best = data.routes[0];
        layer = L.geoJSON(best.geometry, {
          style: { color: "#1f6feb", weight: 5 },
        }).addTo(map);
        distance = `${(best.distance / 1000).toFixed(1)} km`;
        duration = `${Math.max(1, Math.round(best.duration / 60))} min`;
      } else {
        layer = L.polyline(
          [
            [start.lat, start.lng],
            [destination.lat, destination.lng],
          ],
          { color: "#1f6feb", weight: 4, dashArray: "8 8" },
        ).addTo(map);
        const km = kmBetween(start, destination);
        distance = `${km.toFixed(1)} km (direct)`;
        duration = `About ${Math.max(1, Math.round((km / 5) * 60))} min`;
      }

      routeRef.current = layer;
      const bounds = L.latLngBounds([
        [start.lat, start.lng],
        [destination.lat, destination.lng],
      ]);
      if (layer.getBounds) bounds.extend(layer.getBounds());
      map.fitBounds(bounds.pad(0.18));

      setRoute({ distance, duration });
      setNote(
        mode === "WALKING"
          ? t("Walking line and travel time are estimates; the line shows direct distance.")
          : "Driving route estimated by OSRM. Map data © OpenStreetMap contributors.",
      );
    } catch (cause) {
      if (cause?.name !== "AbortError") {
        setError(cause.message);
      }
    } finally {
      setBusy(false);
    }
  }

  return (
    <>
      <a className="skip-link" href="#main-content">{t("Skip to main content")}</a>

      <main id="main-content" className="details-main">
        {error && (
          <div
            id="banner"
            className="data-banner is-error"
            role="alert"
          >
            {error}
          </div>
        )}

        <section className="workflow-head">
          <div>
            <p className="label">{t("Route planning")}</p>
            <h1>{t("Directions to a station")}</h1>
            <p id="station-name" className="muted-lg">
              {station
                ? `${station.name} · ${station.address}, ${station.city}`
                : loading
                  ? t("Loading destination…")
                  : t("Station unavailable")}
            </p>
          </div>
          {destination && (
            <a
              id="open-maps"
              className="btn-secondary"
              href={`https://www.openstreetmap.org/?mlat=${destination.lat}&mlon=${destination.lng}#map=16/${destination.lat}/${destination.lng}`}
              target="_blank"
              rel="noopener noreferrer"
            >{t("Open in OpenStreetMap")}</a>
          )}
        </section>

        {loading && !station && (
          <section className="card" role="status">
            <p className="muted">{t("Loading station route planner…")}</p>
          </section>
        )}

        {!loading && !station && (
          <section id="empty" className="card">
            <h2>{t("Station not found")}</h2>
            <p className="muted">{t("Choose a station from the map to plan a walking or driving route.")}</p>
            <Link
              className="btn-primary"
              to="/pages/customer/map.html"
            >{t("Find a station")}</Link>
          </section>
        )}

        {station && (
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
                  placeholder={t("Use your location or enter an address…")}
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
                  onChange={(event) =>
                    setMode(event.target.value)
                  }
                >
                  <option value="WALKING">{t("Walking")}</option>
                  <option value="DRIVING">{t("Driving")}</option>
                </select>
              </label>

              <button
                id="show-route"
                className="btn-primary"
                type="button"
                disabled={busy}
                onClick={planRoute}
              >
                {busy ? t("Planning…") : t("Show route")}
              </button>

              <div className="route-summary">
                <div>
                  <span>{t("Distance")}</span>
                  <strong id="distance">
                    {route?.distance || "—"}
                  </strong>
                </div>
                <div>
                  <span>{t("Estimated time")}</span>
                  <strong id="duration">
                    {route?.duration || "—"}
                  </strong>
                </div>
              </div>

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
