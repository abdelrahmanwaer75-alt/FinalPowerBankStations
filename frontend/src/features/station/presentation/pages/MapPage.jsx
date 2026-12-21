import {
  useCallback,
  useEffect,
  useMemo,
  useRef,
  useState,
} from "react";
import { Link, useNavigate } from "react-router-dom";
import L from "leaflet";
import "leaflet/dist/leaflet.css";
import "../../../../shared/styles/map.css";
import { api } from "../../../api.js";
import { useApp } from "../../../../shared/context/AppContext.jsx";
import { useI18n } from "../../../../shared/i18n/index.jsx";
import { stationText } from "../../domain/station.js";
import {
  areaFor,
  pathLatLngs,
  planToStations,
} from "../../domain/streetGraph.js";

import { observeLeafletSize } from "../../../../shared/utils/observeLeafletSize.js";
import {
  CrosshairIcon,
  MapPinIcon,
  MinusIcon,
  PlusIcon,
  SearchIcon,
} from "../../../../shared/components/Icons.jsx";
import { currencyLocale, currentLang, formatOpeningHours } from "../../../../shared/utils/locale.js";

const cairo = { lat: 30.0444, lng: 31.2357 };
const LIST_PAGE = 40;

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

const distanceLabel = (km, t) =>
  km < 1
    ? `${Math.round(km * 1000)} ${t("m")}`
    : `${km.toFixed(1)} ${t("km")}`;

const formatRate = (value) =>
  value == null
    ? "—"
    : `${new Intl.NumberFormat(currencyLocale(), {
        style: "currency",
        currency: "EGP",
        maximumFractionDigits: 2,
      }).format(value)}${currentLang() === "ar" ? " / ساعة" : " / hour"}`;

export default function MapPage() {
  const { t, lang } = useI18n();
  const navigate = useNavigate();
  const { signedIn } = useApp();
  const [stations, setStations] = useState([]);
  const [waitlist, setWaitlist] = useState([]);
  const [query, setQuery] = useState("");
  const [radius, setRadius] = useState(Infinity);
  const [unitsOnly, setUnitsOnly] = useState(false);
  const [mode, setMode] = useState("all");
  const [selectedId, setSelectedId] = useState(null);
  const [userPos, setUserPos] = useState(null);
  const [error, setError] = useState("");
  const [geoNotice, setGeoNotice] = useState("");
  const [busyId, setBusyId] = useState(null);
  // The list starts with the nearest few and grows on demand: a thousand cards
  // on a phone is a frozen page, and the nearest ones are what people came for.
  const [shownCount, setShownCount] = useState(LIST_PAGE);
  // Tap the map to drop a point: the three nearest stations get a street route
  // drawn, the nearest in blue and the other two in their own colours.
  const [routeOrigin, setRouteOrigin] = useState(null);
  const [routePlan, setRoutePlan] = useState(null);
  const [routeBusy, setRouteBusy] = useState(false);
  const [routeError, setRouteError] = useState("");
  // The customer picks how long the hold lasts; it used to be fixed at 15 minutes.
  const [reserveMinutes, setReserveMinutes] = useState(15);
  const [updatedAt, setUpdatedAt] = useState(() =>
    new Date().toLocaleTimeString(),
  );

  const mapRef = useRef(null);
  const markersRef = useRef(new Map());
  const routeLayerRef = useRef([]);
  const originMarkerRef = useRef(null);
  const userMarkerRef = useRef(null);

  const refresh = useCallback(async () => {
    try {
      const [list, pricing] = await Promise.all([
        api.stations.list(),
        api.pricing.active().catch(() => null),
      ]);
      if (!Array.isArray(list)) {
        throw new Error(
          t("The stations API did not return a station list."),
        );
      }
      setStations(
        list.map((station) => ({
          id: station.id,
          name: stationText(station, lang).name,
          address: stationText(station, lang).address,
          lat: Number(station.latitude),
          lng: Number(station.longitude),
          hours: station.openingHours || "—",
          total: station.totalCapacity,
          available: Number(station.availableCount ?? 0),
          returnSlots: Number(station.returnSlotsLeft ?? 0),
          price: pricing ? Number(pricing.hourlyPrice) : null,
        })),
      );
      setUpdatedAt(new Date().toLocaleTimeString());
      setError("");
    } catch (cause) {
      // Never show invented stations: a customer could walk to one.
      setStations([]);
      setError(
        t("Live station data could not be loaded. Check your connection and try again."),
      );
    }
    // The names are chosen in the current language, so switching language has to
    // reload the list; otherwise the map and the nearest-three panel keep Arabic.
  }, [lang, t]);

  useEffect(() => {
    refresh();
  }, [refresh]);

  useEffect(() => {
    if (!signedIn) {
      setWaitlist([]);
      return undefined;
    }
    const load = () =>
      api.waitlist
        .mine()
        .then((rows) =>
          setWaitlist(Array.isArray(rows) ? rows : []),
        )
        .catch(() => {});
    let timer = null;
    const start = () => {
      if (timer) return;
      load();
      timer = window.setInterval(load, 20000);
    };
    const stop = () => {
      if (!timer) return;
      window.clearInterval(timer);
      timer = null;
    };
    // A hidden tab stops asking: the queue only matters while it is on screen.
    const onVisibility = () => (document.hidden ? stop() : start());
    start();
    document.addEventListener("visibilitychange", onVisibility);
    return () => {
      stop();
      document.removeEventListener("visibilitychange", onVisibility);
    };
  }, [signedIn]);

  useEffect(() => {
    const mapEl = document.getElementById("map");
    if (!mapEl) return undefined;
    const map = L.map(mapEl, {
      zoomControl: false,
      scrollWheelZoom: true,
    }).setView([cairo.lat, cairo.lng], 12);
    mapRef.current = map;
    // Routes sit above the station markers, so a line is never hidden under one.
    map.createPane("routes");
    map.getPane("routes").style.zIndex = 450;
    map.on("click", (event) => {
      setRouteOrigin({ lat: event.latlng.lat, lng: event.latlng.lng });
    });
    L.tileLayer(
      "https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png",
      {
        maxZoom: 19,
        attribution: `&copy; <a href="https://www.openstreetmap.org/copyright">${t("OpenStreetMap")}</a> contributors`,
      },
    ).addTo(map);
    const stopObserving = observeLeafletSize(map, mapEl);
    return () => {
      stopObserving();
      markersRef.current.clear();
      map.remove();
      mapRef.current = null;
    };
  }, []);

  const filtered = useMemo(() => {
    const origin = userPos || cairo;
    const q = query.trim().toLowerCase();
    return stations
      .map((station) => ({
        ...station,
        distance: kmBetween(origin, station),
      }))
      .filter(
        (station) =>
          (!q ||
            `${station.name} ${station.address}`
              .toLowerCase()
              .includes(q)) &&
          station.distance <= radius &&
          (!unitsOnly || station.available > 0) &&
          (mode !== "units" || station.available > 0) &&
          (mode !== "returns" || station.returnSlots > 0),
      )
      .sort((a, b) => a.distance - b.distance);
  }, [stations, query, radius, unitsOnly, mode, userPos]);

  const drawMarkers = useCallback(() => {
    const map = mapRef.current;
    if (!map) return;
    markersRef.current.forEach((marker) =>
      map.removeLayer(marker),
    );
    markersRef.current.clear();

    const bounds = map.getBounds().pad(0.15);
    const inView = filtered.filter((station) =>
      bounds.contains([station.lat, station.lng]),
    );
    const withLabels = true;
    inView.slice(0, 400).forEach((station) => {
      const marker = L.circleMarker(
        [station.lat, station.lng],
        {
          radius: 15,
          color: "#ffffff",
          weight: 2,
          fillColor:
            station.available > 0
              ? "#006c45"
              : station.returnSlots > 0
                ? "#1f6feb"
                : "#64748b",
          fillOpacity: 1,
        },
      ).addTo(map);

      if (withLabels) {
        marker.bindTooltip(String(station.available), {
          permanent: true,
          direction: "center",
          className: "station-marker-label",
        });
      }

      // Built when the popup opens, not for every station up front.
      marker.bindPopup(() => {
        const popup = document.createElement("div");
        const title = document.createElement("strong");
        const address = document.createElement("p");
        const details = document.createElement("a");
        title.textContent = station.name;
        address.textContent = `${station.address} · ${distanceLabel(station.distance, t)}`;
        address.style.margin = "4px 0 8px";
        details.href = `/station?id=${encodeURIComponent(station.id)}`;
        details.textContent = t("Station details");
        popup.append(title, address, details);
        return popup;
      });
      marker.on("click", () => setSelectedId(station.id));
      markersRef.current.set(station.id, marker);
    });
  }, [filtered, t]);

  // Plan the three nearest stations from the dropped point, on real streets.
  useEffect(() => {
    if (!routeOrigin) {
      setRoutePlan(null);
      setRouteError("");
      return undefined;
    }
    let alive = true;
    setRouteBusy(true);
    setRouteError("");
    (async () => {
      try {
        const area = await areaFor(routeOrigin.lat, routeOrigin.lng);
        if (!alive) return;
        if (!area) {
          setRoutePlan(null);
          setRouteError(
            t("Street routing covers Alamein, Cairo, Giza and Alexandria for now."),
          );
          return;
        }
        // Six candidates for three lines: a station can sit on a piece of the
        // graph the search cannot reach, and then the next nearest takes its place.
        const pool = [...stations]
          .sort(
            (a, b) =>
              kmBetween(routeOrigin, a) - kmBetween(routeOrigin, b),
          )
          .slice(0, 6);
        if (!pool.length) {
          setRoutePlan(null);
          setRouteError(t("No stations to route to yet."));
          return;
        }
        // The planner reads latitude/longitude; the page keeps lat/lng.
        const plan = planToStations(
          area.graph,
          routeOrigin.lat,
          routeOrigin.lng,
          pool.map((station) => ({
            ...station,
            latitude: station.lat,
            longitude: station.lng,
          })),
          "WALK",
        );
        if (!alive) return;
        if (!plan) {
          setRoutePlan(null);
          setRouteError(t("No street route was found from this point."));
          return;
        }
        setRoutePlan({
          runs: plan.runs.slice(0, 3).map((run) => ({
            id: run.station.id,
            name: run.station.name,
            metres: Math.round(run.result.cost),
            points: pathLatLngs(area.graph, run.result.path),
          })),
        });
      } catch {
        if (alive) {
          setRoutePlan(null);
          setRouteError(t("The route could not be drawn. Try another point."));
        }
      } finally {
        if (alive) setRouteBusy(false);
      }
    })();
    return () => {
      alive = false;
    };
  }, [routeOrigin, stations]);

  // Draw the three lines: nearest in blue, the other two each in their own colour.
  useEffect(() => {
    const map = mapRef.current;
    if (!map) return;
    routeLayerRef.current.forEach((layer) => map.removeLayer(layer));
    routeLayerRef.current = [];
    if (originMarkerRef.current) {
      map.removeLayer(originMarkerRef.current);
      originMarkerRef.current = null;
    }
    if (routeOrigin) {
      originMarkerRef.current = L.circleMarker(
        [routeOrigin.lat, routeOrigin.lng],
        {
          radius: 9,
          color: "#ffffff",
          weight: 3,
          fillColor: "#111827",
          fillOpacity: 1,
          pane: "markerPane",
        },
      )
        .addTo(map)
        .bindTooltip(t("Your point"), { direction: "top" });
    }
    if (!routePlan) return;
    const colours = ["#1f6feb", "#f59e0b", "#7c3aed"];
    // Draw farthest first so the nearest route (blue) stays on top where the
    // lines overlap near the stations.
    [...routePlan.runs].reverse().forEach((run, position) => {
      const index = routePlan.runs.length - 1 - position;
      const layer = L.polyline(run.points, {
        pane: "routes",
        color: colours[index] || "#64748b",
        weight: index === 0 ? 6 : 5,
        opacity: index === 0 ? 0.95 : 0.8,
        lineCap: "round",
      }).addTo(map);
      routeLayerRef.current.push(layer);
    });
    const all = routePlan.runs.flatMap((run) => run.points);
    if (all.length) {
      map.fitBounds(L.latLngBounds(all).pad(0.15), { animate: true });
    }
  }, [routePlan, routeOrigin, t]);

  useEffect(() => {
    setShownCount(LIST_PAGE);
  }, [query, radius, unitsOnly, mode, userPos]);

  useEffect(() => {
    const map = mapRef.current;
    if (!map) return undefined;
    drawMarkers();
    map.on("moveend zoomend", drawMarkers);
    return () => map.off("moveend zoomend", drawMarkers);
  }, [drawMarkers]);

  useEffect(() => {
    if (userPos && mapRef.current) {
      if (userMarkerRef.current) {
        mapRef.current.removeLayer(userMarkerRef.current);
      }
      userMarkerRef.current = L.circleMarker(
        [userPos.lat, userPos.lng],
        {
          radius: 8,
          color: "#ffffff",
          weight: 3,
          fillColor: "#1f6feb",
          fillOpacity: 1,
        },
      )
        .addTo(mapRef.current)
        .bindPopup(t("Your location"));
    }
  }, [userPos]);

  function locate(pan) {
    setGeoNotice("");
    if (!navigator.geolocation) {
      setGeoNotice(
        t("Your browser does not support location access."),
      );
      return;
    }
    navigator.geolocation.getCurrentPosition(
      ({ coords }) => {
        const pos = {
          lat: coords.latitude,
          lng: coords.longitude,
        };
        setUserPos(pos);
        setGeoNotice("");
        if (pan) {
          mapRef.current?.setView(
            [pos.lat, pos.lng],
            Math.max(mapRef.current.getZoom(), 14),
          );
        }
      },
      () => {
        setGeoNotice(
          t("Location access was denied or unavailable. Distances are calculated from central Cairo."),
        );
      },
      {
        enableHighAccuracy: true,
        timeout: 10000,
        maximumAge: 60000,
      },
    );
  }

  function selectStation(station, pan) {
    setSelectedId(station.id);
    const map = mapRef.current;
    const open = () => markersRef.current.get(station.id)?.openPopup();
    if (pan && map) {
      // The marker is only drawn once the map has moved over it, so open the
      // popup after the pan lands rather than looking for it now.
      map.once("moveend", open);
      map.panTo([station.lat, station.lng]);
      return;
    }
    open();
  }

  async function action(type, station, entry, minutes = reserveMinutes) {
    if (!api.hasToken()) {
      try {
        sessionStorage.setItem(
          type === "reserve"
            ? "pb_pending_reservation"
            : "pb_pending_waitlist",
          JSON.stringify({
            stationId: station.id,
            stationName: station.name,
            durationMinutes: Number(minutes) || 15,
            createdAt: Date.now(),
          }),
        );
      } catch {
        // Sign in can continue without persisted intent.
      }
      navigate(
        `/login?next=${encodeURIComponent(`/map${window.location.search}`)}`,
      );
      return;
    }

    setBusyId(station.id);
    try {
      if (type === "reserve") {
        await api.reservations.create(
          station.id,
          Number(minutes) || 15,
        );
        navigate("/active-rental");
        return;
      }
      if (type === "waitlist") {
        const joined = await api.waitlist.join(station.id);
        setWaitlist((current) => [
          ...current.filter(
            (row) =>
              Number(row.stationId) !== Number(station.id),
          ),
          joined,
        ]);
      } else if (entry) {
        await api.waitlist.leave(entry.id);
        setWaitlist((current) =>
          current.filter(
            (row) => Number(row.id) !== Number(entry.id),
          ),
        );
      }
      await refresh();
    } catch (cause) {
      if (
        type === "reserve" &&
        (cause.code === "NO_POWER_BANK_AVAILABLE" ||
          cause.code === "POWERBANK_JUST_TAKEN")
      ) {
        try {
          const joined = await api.waitlist.join(
            station.id,
          );
          setWaitlist((current) => [
            ...current.filter(
              (row) =>
                Number(row.stationId) !==
                Number(station.id),
            ),
            joined,
          ]);
        } catch (waitError) {
          setError(waitError.message);
        }
      } else {
        setError(cause.message);
      }
    } finally {
      setBusyId(null);
    }
  }

  const bannerMessage = error || geoNotice;

  return (
    <>
      <a className="skip-link" href="#main-content">{t("Skip to main content")}</a>

      {bannerMessage && (
        <p
          id="data-banner"
          className="data-banner"
          role="alert"
        >
          {bannerMessage}
        </p>
      )}

      <main id="main-content" className="map-layout">
        <aside
          className="map-side"
          aria-label={t("Station list")}
        >
          <div className="side-top">
            <div className="side-title-row">
              <div className="side-title">
                <span className="dot" aria-hidden="true" />
                <h1>{t("Stations")}</h1>
                <span
                  className="count-pill"
                  id="total-count"
                >
                  {stations.length}
                </span>
              </div>
              <span className="muted-small">{t("Filter")}</span>
            </div>

            <label className="search-field">
              <SearchIcon size={16} />
              <input
                id="station-search"
                type="search"
                name="station-search"
                placeholder={t("Search by name or area…")}
                aria-label={t("Search stations")}
                value={query}
                onChange={(e) => setQuery(e.target.value)}
              />
            </label>

            <div
              className="chip-row"
              role="group"
              aria-label={t("Distance")}
            >
              {[
                [1, `1 ${t("km")}`],
                [3, `3 ${t("km")}`],
                [5, `5 ${t("km")}`],
                [Infinity, t("All")],
              ].map(([value, label]) => (
                <button
                  key={label}
                  type="button"
                  className={`chip${radius === value ? " is-active" : ""}`}
                  onClick={() => setRadius(value)}
                >
                  {label}
                </button>
              ))}
            </div>

            <label className="switch-row">
              <span>{t("Units available only")}</span>
              <input
                type="checkbox"
                id="units-only"
                name="units-only"
                className="switch"
                checked={unitsOnly}
                onChange={(e) =>
                  setUnitsOnly(e.target.checked)
                }
              />
            </label>
          </div>

          <div className="metrics-bar">
            <span id="metric-showing">
              {t("Showing {count} sorted by closest", {
                count: filtered.length,
              })}
            </span>
            <span className="metrics-right">
              <span className="green" id="metric-units">
                {t("{count} PowerBanks", {
                  count: filtered.reduce(
                    (n, s) => n + s.available,
                    0,
                  ),
                })}
              </span>
              <span className="blue" id="metric-empty">
                {filtered.some((s) => s.returnSlots == null)
                  ? t("— Empty bays")
                  : t("{count} Empty bays", {
                      count: filtered.reduce(
                        (n, s) => n + s.returnSlots,
                        0,
                      ),
                    })}
              </span>
            </span>
          </div>

          <ul className="station-list" id="station-list">
            {filtered.length ? (
              filtered.slice(0, shownCount).map((s) => {
                const entry = waitlist.find(
                  (row) =>
                    Number(row.stationId) === Number(s.id),
                );
                const selected =
                  Number(s.id) === Number(selectedId);
                return (
                  <li
                    key={s.id}
                    className={`station-card${selected ? " is-selected" : ""}${s.available === 0 ? " is-empty" : ""}`}
                    onClick={(event) => {
                      if (event.target.closest("a, button"))
                        return;
                      selectStation(s, true);
                    }}
                  >
                    <div className="card-head">
                      <div>
                        <h2>{s.name}</h2>
                        <p className="card-address">
                          {s.address}
                        </p>
                      </div>
                      <span className="card-distance">
                        {distanceLabel(s.distance, t)}
                      </span>
                    </div>

                    <div className="badges">
                      {s.available > 0 ? (
                        <span className="badge ok">
                          {t("{count} available units", {
                            count: s.available,
                          })}
                        </span>
                      ) : (
                        <span className="badge">
                          {t("0 units available")}
                        </span>
                      )}
                      {entry && (
                        <span className="badge info">
                          {entry.status === "NOTIFIED" &&
                          s.available > 0
                            ? t("PowerBank available for you")
                            : t("Waiting list · position {position}", {
                                position: entry.queuePosition ?? "—",
                              })}
                        </span>
                      )}
                      {s.returnSlots > 0 && (
                        <span className="badge info">
                          {t("{count} return slots", {
                            count: s.returnSlots,
                          })}
                        </span>
                      )}
                      <span className="badge">
                        {formatOpeningHours(s.hours)}
                      </span>
                    </div>

                    <div className="card-footer">
                      <span className="price">
                        {formatRate(s.price)}
                      </span>
                      <div className="card-actions">
                        <button
                          type="button"
                          className="btn btn-light"
                          onClick={() =>
                            selectStation(s, true)
                          }
                        >{t("View on map")}</button>
                        <Link
                          className="btn btn-light"
                          to={`/station?id=${encodeURIComponent(s.id)}`}
                        >{t("Details")}</Link>
                        {s.available > 0 ? (
                          <label className="reserve-duration">
                            <span className="sr-only">{t("Hold for")}</span>
                            <select
                              aria-label={t("Hold for")}
                              value={reserveMinutes}
                              onChange={(event) =>
                                setReserveMinutes(Number(event.target.value))
                              }
                            >
                              <option value={5}>{t("5 minutes")}</option>
                              <option value={15}>{t("15 minutes")}</option>
                              <option value={30}>{t("30 minutes")}</option>
                              <option value={60}>{t("1 hour")}</option>
                              <option value={120}>{t("2 hours")}</option>
                            </select>
                          </label>
                        ) : null}
                        {s.available > 0 ? (
                          <button
                            type="button"
                            className="btn btn-primary"
                            disabled={busyId === s.id}
                            onClick={() =>
                              action("reserve", s)
                            }
                          >
                            {busyId === s.id
                              ? t("Reserving…")
                              : t("Reserve")}
                          </button>
                        ) : entry ? (
                          <button
                            type="button"
                            className="btn btn-light"
                            disabled={busyId === s.id}
                            onClick={() =>
                              action("leave", s, entry)
                            }
                          >{t("Leave waitlist")}</button>
                        ) : (
                          <button
                            type="button"
                            className="btn btn-primary"
                            disabled={busyId === s.id}
                            onClick={() =>
                              action("waitlist", s)
                            }
                          >{t("Join waitlist")}</button>
                        )}
                        {s.available > 0 && entry && (
                          <button
                            type="button"
                            className="btn btn-light"
                            disabled={busyId === s.id}
                            onClick={() =>
                              action("leave", s, entry)
                            }
                          >{t("Leave waitlist")}</button>
                        )}
                      </div>
                    </div>
                  </li>
                );
              })
            ) : (
              <li className="empty-list">{t("No stations match these filters.")}</li>
            )}
            {filtered.length > shownCount ? (
              <li className="station-more">
                <button
                  type="button"
                  className="btn btn-light"
                  onClick={() => setShownCount((n) => n + LIST_PAGE)}
                >
                  {t("Show more stations ({count} left)", {
                    count: filtered.length - shownCount,
                  })}
                </button>
              </li>
            ) : null}
          </ul>

          <div className="side-footer">
            <span>
              {t("Live station data · sample fallback if offline")}
            </span>
            <span id="last-updated">
              {t("Updated {time}", { time: updatedAt })}
            </span>
          </div>
        </aside>

        <section className="map-stage" aria-label={t("Map")}>
          <div
            id="map"
            className="map-canvas"
            role="region"
            aria-label={t("OpenStreetMap of charging stations")}
          />

          {routeOrigin ? (
            <section className="map-routes" aria-live="polite">
              <header>
                <strong>{t("Three nearest stations")}</strong>
                <button
                  type="button"
                  className="text-link"
                  onClick={() => {
                    setRouteOrigin(null);
                    setRoutePlan(null);
                  }}
                >
                  {t("Clear")}
                </button>
              </header>
              {routeBusy ? (
                <p className="muted small">{t("Drawing the routes...")}</p>
              ) : null}
              {routeError ? <p className="form-error">{routeError}</p> : null}
              {routePlan?.runs?.length ? (
                <ol>
                  {routePlan.runs.map((run, index) => (
                    <li
                      key={run.id}
                      className={index === 0 ? "is-nearest" : ""}
                    >
                      <span
                        className="route-dot"
                        style={{
                          background: ["#1f6feb", "#f59e0b", "#7c3aed"][index],
                        }}
                        aria-hidden="true"
                      />
                      <span className="route-name">{run.name}</span>
                      <span className="route-figure">
                        {(run.metres / 1000).toFixed(2)} {t("km")} {"\u00b7"}{" "}
                        {Math.max(1, Math.round(run.metres / 1.4 / 60))}{" "}
                        {t("min")}
                      </span>
                    </li>
                  ))}
                </ol>
              ) : null}
            </section>
          ) : (
            <p className="map-hint">
              {t("Tap anywhere on the map to see the three nearest stations and their routes.")}
            </p>
          )}

          <div className="map-top">
            <div
              className="filter-pills"
              role="group"
              aria-label={t("Station filter")}
            >
              <button
                type="button"
                className={`pill${mode === "all" ? " is-dark" : ""}`}
                onClick={() => setMode("all")}
              >
                {t("All ({count})", { count: stations.length })}
              </button>
              <button
                type="button"
                className={`pill${mode === "units" ? " is-dark" : ""}`}
                onClick={() => setMode("units")}
              >
                <span
                  className="dot green"
                  aria-hidden="true"
                />
                {t("With Units ({count})", {
                  count: stations.filter((s) => s.available > 0)
                    .length,
                })}
              </button>
              <button
                type="button"
                className={`pill${mode === "returns" ? " is-dark" : ""}`}
                onClick={() => setMode("returns")}
              >
                <span
                  className="dot blue"
                  aria-hidden="true"
                />
                {t("With Return Slots ({count})", {
                  count: stations.filter((s) => s.returnSlots > 0)
                    .length,
                })}
              </button>
            </div>

            <button
              type="button"
              className="near-me"
              id="near-me"
              onClick={() => locate(true)}
            >
              <MapPinIcon size={15} />
              <span>{t("Near me")}</span>
            </button>
          </div>

          <div
            className="map-controls"
            aria-label={t("Map controls")}
          >
            <button
              type="button"
              className="ctl"
              id="recenter"
              aria-label={t("Recenter map")}
              onClick={() =>
                mapRef.current?.panTo(
                  userPos
                    ? [userPos.lat, userPos.lng]
                    : [cairo.lat, cairo.lng],
                )
              }
            >
              <CrosshairIcon size={18} />
            </button>
            <button
              type="button"
              className="ctl"
              id="zoom-in"
              aria-label={t("Zoom in")}
              onClick={() =>
                mapRef.current?.setZoom(
                  mapRef.current.getZoom() + 1,
                )
              }
            >
              <PlusIcon size={18} />
            </button>
            <button
              type="button"
              className="ctl"
              id="zoom-out"
              aria-label={t("Zoom out")}
              onClick={() =>
                mapRef.current?.setZoom(
                  mapRef.current.getZoom() - 1,
                )
              }
            >
              <MinusIcon size={18} />
            </button>
          </div>

          <div className="legend">
            <div>
              <span
                className="dot green"
                aria-hidden="true"
              />{" "}
              {t("Units available")}
            </div>
            <div>
              <span
                className="dot gray"
                aria-hidden="true"
              />{" "}
              {t("Drop-off only (0 units)")}
            </div>
            <div>
              <span
                className="dot blue"
                aria-hidden="true"
              />{" "}
              {t("Your location")}
            </div>
          </div>
        </section>
      </main>
    </>
  );
}
