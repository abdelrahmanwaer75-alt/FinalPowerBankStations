import {
  useCallback,
  useEffect,
  useRef,
  useState,
} from "react";
import {
  Link,
  useNavigate,
  useSearchParams,
} from "react-router-dom";
import L from "leaflet";
import "leaflet/dist/leaflet.css";
import "../styles/details.css";
import "../styles/workflow.css";
import { api } from "../../shared/services/api.js";
import { useApp } from "../../shared/context/AppContext.jsx";
import { useI18n } from "../../shared/i18n/index.jsx";
import { observeLeafletSize } from "../../shared/utils/observeLeafletSize.js";
import {
  currencyLocale,
  formatOpeningHours,
  freeMinutesText,
} from "../../shared/utils/locale.js";

const cash = (value) =>
  new Intl.NumberFormat(currencyLocale(), {
    style: "currency",
    currency: "EGP",
    maximumFractionDigits: 2,
  }).format(Number(value || 0));

export default function StationDetailsPage() {
  const { t } = useI18n();
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const { signedIn } = useApp();
  const stationId = Number(searchParams.get("id"));

  const [station, setStation] = useState(null);
  const [availability, setAvailability] = useState(null);
  const [pricing, setPricing] = useState(null);
  const [entry, setEntry] = useState(null);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [duration, setDuration] = useState("15");
  const mapElRef = useRef(null);

  const load = useCallback(async () => {
    if (!stationId) {
      setError(
        t("No station selected. Go back to the map and choose a station."),
      );
      setLoading(false);
      return;
    }
    try {
      const [s, a, p, entries] = await Promise.all([
        api.stations.get(stationId),
        api.stations.availability(stationId),
        api.pricing.active().catch(() => null),
        api.hasToken()
          ? api.waitlist.mine().catch(() => [])
          : Promise.resolve([]),
      ]);
      setStation(s);
      setAvailability(a);
      setPricing(p);
      if (api.hasToken()) {
        setEntry(
          (Array.isArray(entries) ? entries : []).find(
            (item) => Number(item.stationId) === stationId,
          ) || null,
        );
      } else {
        setEntry(null);
      }
      setError("");
    } catch (cause) {
      setError(cause.message);
    } finally {
      setLoading(false);
    }
  }, [stationId]);

  useEffect(() => {
    setLoading(true);
    load();
  }, [load, signedIn]);

  useEffect(() => {
    if (!signedIn || !stationId) return undefined;
    const timer = window.setInterval(async () => {
      try {
        const [a, entries] = await Promise.all([
          api.stations.availability(stationId),
          api.waitlist.mine().catch(() => []),
        ]);
        setAvailability(a);
        setEntry(
          (Array.isArray(entries) ? entries : []).find(
            (item) => Number(item.stationId) === stationId,
          ) || null,
        );
      } catch {
        // Keep last live snapshot during a brief outage.
      }
    }, 20000);
    return () => window.clearInterval(timer);
  }, [stationId, signedIn]);

  useEffect(() => {
    const mapEl = mapElRef.current;
    if (!station || !mapEl) return undefined;
    const lat = Number(station.latitude);
    const lng = Number(station.longitude);
    if (!Number.isFinite(lat) || !Number.isFinite(lng))
      return undefined;
    const map = L.map(mapEl, {
      scrollWheelZoom: false,
    }).setView([lat, lng], 16);
    L.tileLayer(
      "https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png",
      {
        maxZoom: 19,
        attribution: `&copy; <a href="https://www.openstreetmap.org/copyright">${t("OpenStreetMap")}</a> contributors`,
      },
    ).addTo(map);
    L.marker([lat, lng])
      .addTo(map)
      .bindPopup(station.name)
      .openPopup();
    const stopObserving = observeLeafletSize(map, mapEl);
    return () => {
      stopObserving();
      map.remove();
    };
  }, [station]);

  // Coming back from signing in, show the duration the customer had chosen.
  useEffect(() => {
    if (!station) return;
    try {
      const pending = JSON.parse(sessionStorage.getItem("pb_pending_reservation") || "null");
      if (
        pending &&
        Number(pending.stationId) === Number(station.id) &&
        Date.now() - Number(pending.createdAt || 0) < 30 * 60 * 1000
      ) {
        setDuration(String(pending.durationMinutes || "15"));
      }
    } catch {
      /* no stored intent */
    }
  }, [station]);

  async function reserve() {
    if (!station || busy) return;
    if (!signedIn) {
      try {
        sessionStorage.setItem(
          "pb_pending_reservation",
          JSON.stringify({
            stationId: station.id,
            stationName: station.name,
            durationMinutes: Number(duration),
            createdAt: Date.now(),
          }),
        );
      } catch {
        // Login can continue without persisted intent.
      }
      navigate(
        `/pages/customer/login.html?next=${encodeURIComponent(`/pages/customer/station-details.html?id=${station.id}`)}`,
      );
      return;
    }
    setBusy(true);
    setError("");
    setNotice("");
    try {
      await api.reservations.create(
        station.id,
        Number(duration),
      );
      navigate("/pages/customer/active-rental.html");
    } catch (cause) {
      if (
        cause.code === "NO_POWER_BANK_AVAILABLE" ||
        cause.code === "POWERBANK_JUST_TAKEN"
      ) {
        try {
          setEntry(await api.waitlist.join(station.id));
          setError(
            t("No PowerBanks are available now. You joined this station’s waiting list."),
          );
        } catch (waitError) {
          // The waitlist refuses while stock exists, which means this was a race for one unit,
          // not an empty station: say so as information and let the customer retry.
          if (waitError.code === "POWERBANKS_AVAILABLE_NOW") {
            setNotice(
              t("Another customer took that unit a moment ago. Units are still available here, so try reserving again."),
            );
            await load();
          } else {
            setError(waitError.message);
          }
        }
      } else {
        setError(cause.message);
      }
    } finally {
      setBusy(false);
    }
  }

  async function joinWaitlist() {
    if (!station || busy) return;
    if (!signedIn) {
      try {
        sessionStorage.setItem(
          "pb_pending_waitlist",
          JSON.stringify({
            stationId: station.id,
            stationName: station.name,
            createdAt: Date.now(),
          }),
        );
      } catch {
        // Sign in can continue without persisted intent.
      }
      navigate(
        `/pages/customer/login.html?next=${encodeURIComponent(`/pages/customer/station-details.html?id=${station.id}`)}`,
      );
      return;
    }
    setBusy(true);
    setError("");
    try {
      setEntry(await api.waitlist.join(station.id));
    } catch (cause) {
      setError(cause.message);
      await load();
    } finally {
      setBusy(false);
    }
  }

  async function leaveWaitlist() {
    if (!entry || busy) return;
    setBusy(true);
    setError("");
    try {
      await api.waitlist.leave(entry.id);
      setEntry(null);
      await load();
    } catch (cause) {
      setError(cause.message);
    } finally {
      setBusy(false);
    }
  }

  const available = Number(availability?.available || 0);
  const isOpen = station?.status === "ACTIVE";
  const hasUnits = available > 0;
  const capacity = Number(availability?.totalCapacity || 0);
  const hasCoords =
    station &&
    Number.isFinite(Number(station.latitude)) &&
    Number.isFinite(Number(station.longitude));

  if (!loading && !station) {
    return (
      <>
        <a className="skip-link" href="#main-content">{t("Skip to main content")}</a>
        <main id="main-content" className="details-main">
          <section className="card" id="station-missing">
            <h1>{t("Station not found")}</h1>
            <p className="muted">
              {t("This station is not available right now. Pick another one from the map.")}
            </p>
            <Link className="btn-primary" to="/pages/customer/map.html">
              {t("Back to map")}
            </Link>
          </section>
        </main>
      </>
    );
  }

  return (
    <>
      <a className="skip-link" href="#main-content">{t("Skip to main content")}</a>

      <main id="main-content" className="details-main">
        <p className="crumbs">
          <Link to="/pages/customer/map.html">
            ← {t("Back to map")}
          </Link>
          <span aria-hidden="true">/</span>
          <Link to="/pages/customer/map.html">{t("Stations")}</Link>
          <span aria-hidden="true">/</span>
          <strong id="crumb-name">
            {station?.name ||
              (loading ? t("Loading…") : t("Station"))}
          </strong>
        </p>

        {notice && (
          <div
            id="notice"
            className="data-banner is-info"
            role="status"
          >
            {notice}
          </div>
        )}

        {error && (
          <div
            id="banner"
            className="data-banner is-error"
            role="alert"
          >
            {error}
          </div>
        )}

        <section className="card hero">
          <div className="hero-main">
            {station && (
              <div className="chips" id="chips">
                <span className="chip">
                  {t("Station #{number}", { number: station.id })}
                </span>
                <span
                  className={`chip ${isOpen ? "ok" : "bad"}`}
                >
                  {isOpen ? t("Open") : t("Closed")}
                </span>
                {!hasUnits && (
                  <span className="chip warn">{t("No units available")}</span>
                )}
              </div>
            )}

            <h1 id="station-name">
              {station?.name ||
                (loading
                  ? t("Loading station…")
                  : t("Station not available"))}
            </h1>
            {station && (
              <p className="address" id="station-address">
                {station.address}, {station.city}
              </p>
            )}
            {station?.description && (
              <p className="meta" id="station-meta">
                {station.description}
              </p>
            )}

            <div className="stats">
              <div className="stat">
                <span>{t("Available units")}</span>
                <strong id="stat-available">
                  {availability?.available ?? "—"}
                </strong>
                <small id="stat-available-note">
                  {availability
                    ? hasUnits
                      ? t("Ready to rent")
                      : t("Empty")
                    : "—"}
                </small>
              </div>
              <div className="stat">
                <span>{t("Return slots")}</span>
                <strong id="stat-slots">
                  {availability?.returnSlotsLeft ?? "—"}
                </strong>
                <small>{t("Empty bays")}</small>
              </div>
              <div className="stat">
                <span>{t("Total capacity")}</span>
                <strong id="stat-capacity">
                  {availability?.totalCapacity ?? "—"}
                </strong>
                <small id="stat-capacity-note">
                  {t("{count} rented right now", {
                    count: availability?.rented ?? 0,
                  })}
                </small>
              </div>
            </div>

            <div className="actions">
              <label className="duration">
                <span>{t("Hold for")}</span>
                <select
                  id="duration"
                  name="duration"
                  value={duration}
                  onChange={(event) =>
                    setDuration(event.target.value)
                  }
                >
                  <option value="5">{t("5 minutes")}</option>
                  <option value="15">{t("15 minutes")}</option>
                  <option value="30">{t("30 minutes")}</option>
                  <option value="60">{t("1 hour")}</option>
                  <option value="120">{t("2 hours")}</option>
                </select>
              </label>

              <button
                className="btn-primary"
                type="button"
                id="reserve-btn"
                disabled={busy || !isOpen || !hasUnits}
                onClick={reserve}
              >
                {busy
                  ? t("Please wait…")
                  : !isOpen
                    ? t("Station closed")
                    : hasUnits
                      ? t("Reserve a PowerBank")
                      : t("No units available")}
              </button>

              {isOpen && !hasUnits && !entry && (
                <button
                  className="btn-secondary"
                  type="button"
                  id="waitlist-btn"
                  disabled={busy}
                  onClick={joinWaitlist}
                >{t("Join waiting list")}</button>
              )}

              {hasCoords && (
                <a
                  className="btn-secondary"
                  id="directions"
                  href={`https://www.openstreetmap.org/?mlat=${station.latitude}&mlon=${station.longitude}#map=17/${station.latitude}/${station.longitude}`}
                  target="_blank"
                  rel="noopener noreferrer"
                >{t("Open in OpenStreetMap")}</a>
              )}

              {station && (
                <Link
                  className="btn-secondary"
                  id="route-link"
                  to={`/pages/customer/route.html?station=${station.id}`}
                >{t("Plan route")}</Link>
              )}
            </div>
          </div>
        </section>

        {entry && (
          <section
            className="card waitlist-panel"
            id="waitlist-panel"
            aria-live="polite"
          >
            <div>
              <span className="label">{t("Station waitlist")}</span>
              <p id="waitlist-copy">
                {entry.status === "NOTIFIED" && hasUnits
                  ? t("A PowerBank was released at this station. Check the live availability above and reserve it while it is available.")
                  : `You are in the waiting list${entry.queuePosition ? ` at position ${entry.queuePosition}` : ""}. We will update this page when stock is released.`}
              </p>
            </div>
            <button
              className="btn-secondary"
              type="button"
              id="waitlist-leave"
              disabled={busy}
              onClick={leaveWaitlist}
            >{t("Leave waiting list")}</button>
          </section>
        )}

        <div className="grid-two">
          <section className="card">
            <h2>{t("Availability")}</h2>
            <p className="muted">{t("Live counts from the backend. Individual device IDs are not shown to customers.")}</p>
            <div className="route-summary" id="bays">
              <div>
                <span>{t("Available now")}</span>
                <strong>{available}</strong>
              </div>
              <div>
                <span>{t("Total capacity")}</span>
                <strong>{capacity}</strong>
              </div>
              <div>
                <span>{t("Free slots")}</span>
                <strong>
                  {availability?.returnSlotsLeft ??
                    Math.max(0, capacity - available)}
                </strong>
              </div>
            </div>
            <div className="legend">
              <span>
                <i
                  className="sw sw-green"
                  aria-hidden="true"
                />{" "}
                {t("Available PowerBank")}
              </span>
              <span>
                <i
                  className="sw sw-grey"
                  aria-hidden="true"
                />{" "}
                {t("Empty slot")}
              </span>
            </div>
          </section>

          <section className="card">
            <h2>{t("Location")}</h2>
            <div
              className="map-box"
              id="map"
              ref={mapElRef}
            >
              {!hasCoords && (
                <p className="map-note" id="map-note">
                  {station
                    ? t("Station coordinates are not available.")
                    : t("Loading map…")}
                </p>
              )}
            </div>
          </section>
        </div>

        <section className="card">
          <h2>{t("Rental rates and terms")}</h2>
          <div className="rates">
            <div className="rate">
              <span>{t("Per-minute rate")}</span>
              <strong id="rate-hour">
                {pricing
                  ? cash(pricing.pricePerMinute)
                  : "—"}
              </strong>
              <small id="rate-unit">
                {pricing
                  ? t("per minute") +
                    (pricing.freeMinutes
                      ? t(", after {count} free minutes", {
                          count: pricing.freeMinutes,
                        })
                      : "")
                  : ""}
              </small>
            </div>
            <div className="rate">
              <span>{t("Daily maximum")}</span>
              <strong id="rate-daily">
                {pricing?.dailyMaxFee != null
                  ? cash(pricing.dailyMaxFee)
                  : "—"}
              </strong>
              <small id="rate-free">
                {pricing?.freeMinutes ? freeMinutesText(pricing.freeMinutes) : ""}
              </small>
            </div>
            <div className="rate">
              <span>{t("Reservation fee")}</span>
              <strong id="rate-reserve">
                {pricing
                  ? cash(pricing.reservationFee)
                  : "—"}
              </strong>
              <small>
                {t("Selected hold: {duration} minutes", { duration })}
              </small>
            </div>
          </div>
          <p className="muted">{t("Return the PowerBank to any active station with a free slot. Rates come from the active pricing plan.")}</p>
        </section>

        <p className="muted small">
          {t("Opening hours")}:{" "}
          <span id="hours">
            {formatOpeningHours(station?.openingHours)}
          </span>{" "}
          · {t("Contact")}:{" "}
          <span id="contact">
            {station?.contactPhone || "—"}
          </span>
        </p>
      </main>
    </>
  );
}
