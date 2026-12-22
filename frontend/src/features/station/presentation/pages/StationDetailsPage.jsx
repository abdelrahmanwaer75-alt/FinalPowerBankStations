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
import "../../../../shared/styles/details.css";
import "../../../../shared/styles/workflow.css";
import { api } from "../../../api.js";
import { useApp } from "../../../../shared/context/AppContext.jsx";
import { useI18n } from "../../../../shared/i18n/index.jsx";
import { stationText } from "../../domain/station.js";
import { observeLeafletSize } from "../../../../shared/utils/observeLeafletSize.js";
import {
  currencyLocale,
  formatMoney,
  formatOpeningHours,
  freeMinutesText,
} from "../../../../shared/utils/locale.js";

const cash = (value) => formatMoney(value);

/** The time of day the free cancellation window closes, counted from now. */
const holdFreeUntilText = (graceMinutes) => {
  const until = new Date(Date.now() + (Number(graceMinutes) || 0) * 60000);
  const lang = document.documentElement.lang === "ar" ? "ar-EG" : "en-GB";
  return until.toLocaleTimeString(lang, { hour: "2-digit", minute: "2-digit" });
};

export default function StationDetailsPage() {
  const { t, lang } = useI18n();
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
    // A plain dot: Leaflet's default marker image is not part of the bundle, so it
    // rendered as a broken picture. A circle needs no image at all.
    L.circleMarker([lat, lng], {
      radius: 9,
      weight: 3,
      color: "#ffffff",
      fillColor: "#1f6feb",
      fillOpacity: 1,
    }).addTo(map);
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
        `/login?next=${encodeURIComponent(`/station?id=${station.id}`)}`,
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
      navigate("/active-rental");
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
        `/login?next=${encodeURIComponent(`/station?id=${station.id}`)}`,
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
  // The owner can switch the wallet off; while it is off nothing may be reserved from it.
  const walletOff = pricing?.walletEnabled === false;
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
            <Link className="btn-primary" to="/map">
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
          <Link to="/map">
            ← {t("Back to map")}
          </Link>
          <span aria-hidden="true">/</span>
          <Link to="/map">{t("Stations")}</Link>
          <span aria-hidden="true">/</span>
          <strong id="crumb-name">
            {stationText(station, lang).name ||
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
              {stationText(station, lang).name ||
                (loading
                  ? t("Loading station…")
                  : t("Station not available"))}
            </h1>
            {station && (
              <p className="address" id="station-address">
                {[stationText(station, lang).address, stationText(station, lang).city]
                  .filter(Boolean)
                  .join(", ")}
              </p>
            )}
            {stationText(station, lang).description && (
              <p className="meta" id="station-meta">
                {stationText(station, lang).description}
              </p>
            )}

            {station && (
              <p className="station-facts">
                <span>
                  {t("Open {hours}", {
                    hours: formatOpeningHours(station.openingHours),
                  })}
                </span>
                {station.contactPhone && (
                  <a href={`tel:${station.contactPhone}`}>
                    {station.contactPhone}
                  </a>
                )}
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

              {walletOff && (
                <p className="data-banner is-warning" id="wallet-off-banner">
                  {t("The wallet is switched off right now, so reserving and renting are on hold. Nothing has been charged. Try again later.")}
                </p>
              )}
              <button
                className="btn-primary"
                type="button"
                id="reserve-btn"
                disabled={busy || !isOpen || !hasUnits || walletOff}
                onClick={reserve}
              >
                {busy
                  ? t("Please wait…")
                  : walletOff
                    ? t("Wallet switched off")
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

              {station && (
                <Link
                  className="btn-secondary"
                  id="route-link"
                  to={`/route?station=${station.id}`}
                >{t("Plan route")}</Link>
              )}

              {station && (
                <Link
                  className="btn-secondary"
                  id="report-damage-link"
                  to={`/report-crack?station=${station.id}`}
                >{t("Report damage")}</Link>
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

        <section className="card">
          <div
            className="map-box map-box-wide"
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

        <section className="card">
          <h2>{t("Rental rates and terms")}</h2>
          <div className="rates">
            <div className="rate">
              <span>{t("Hourly rate")}</span>
              <strong id="rate-hour">
                {pricing
                  ? cash(pricing.hourlyPrice)
                  : "—"}
              </strong>
              <small id="rate-unit">
                {pricing
                  ? t("per hour") +
                    (pricing.freeMinutes > 1
                      ? t(", after {count} free minutes", {
                          count: pricing.freeMinutes,
                        })
                      : "")
                  : ""}
              </small>
            </div>
            {pricing?.dailyMaxFee != null && (
              <div className="rate">
                <span>{t("Daily maximum")}</span>
                <strong id="rate-daily">
                  {cash(pricing.dailyMaxFee)}
                </strong>
                <small id="rate-free">
                  {pricing?.freeMinutes
                    ? freeMinutesText(pricing.freeMinutes)
                    : ""}
                </small>
              </div>
            )}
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
              {pricing && (
                <small id="hold-cancel-terms">
                  {Number(pricing.cancelFee) > 0
                    ? t(
                        "If you change your mind, cancel before {time} and pay nothing. After that a fee of {fee} applies.",
                        {
                          time: holdFreeUntilText(pricing.cancelGraceMinutes),
                          fee: cash(pricing.cancelFee),
                        },
                      )
                    : t(
                        "If you change your mind, cancel before {time} and pay nothing.",
                        { time: holdFreeUntilText(pricing.cancelGraceMinutes) },
                      )}
                </small>
              )}
            </div>
          </div>
        </section>

      </main>
    </>
  );
}
