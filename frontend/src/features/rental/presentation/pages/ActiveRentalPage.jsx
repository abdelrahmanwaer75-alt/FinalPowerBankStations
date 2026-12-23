import { useCallback, useEffect, useState } from "react";
import {
  Link,
  useNavigate,
  useSearchParams,
} from "react-router-dom";
import "../../../../shared/styles/details.css";
import "../../../../shared/styles/rental.css";
import { api } from "../../../api.js";
import { useApp } from "../../../../shared/context/AppContext.jsx";
import { useI18n } from "../../../../shared/i18n/index.jsx";
import { holdStationAddress, holdStationName, rentalStationName, stationText } from "../../../station/domain/station.js";
import {
  BatteryIcon,
  LockIcon,
} from "../../../../shared/components/Icons.jsx";
import { currencyLocale, formatDateTime, formatMoney } from "../../../../shared/utils/locale.js";
import QRCode from "qrcode";

const circumference = 2 * Math.PI * 108;

const cash = (value) => formatMoney(value);

const dateTime = (value) =>
  value ? formatDateTime(value) : "—";

/**
 * The code printed on a PowerBank's label is the URL of the scan page with the
 * unit serial and its station. The customer's own code has to be that same
 * string, or the staff scanner would read something it cannot act on.
 */
function labelUrl(serial, stationId) {
  if (!serial) return "";
  const url = new URL("/scan", window.location.origin);
  url.searchParams.set("u", String(serial));
  if (stationId) url.searchParams.set("s", String(stationId));
  return url.toString();
}

/** The customer's own rental code: the same code the staff scanner reads. */
function RentalCodeCard({ serial, stationId, note }) {
  const { t, lang } = useI18n();
  const [qr, setQr] = useState("");

  useEffect(() => {
    let cancelled = false;
    const target = labelUrl(serial, stationId);
    if (!target) {
      setQr("");
      return () => {};
    }
    QRCode.toDataURL(target, { margin: 1, width: 320 })
      .then((dataUrl) => {
        if (!cancelled) setQr(dataUrl);
      })
      .catch(() => {});
    return () => {
      cancelled = true;
    };
  }, [serial, stationId]);

  if (!serial) return null;

  return (
    <section className="card rental-code">
      <h2>{t("Your rental code")}</h2>
      <p className="muted">{note}</p>
      {qr ? (
        <img
          className="rental-code-qr"
          src={qr}
          alt={t("QR code for {serial}", { serial })}
          width={220}
          height={220}
        />
      ) : null}
      <p className="rental-code-serial">
        <span className="label">{t("PowerBank serial")}</span>
        <strong translate="no">{serial}</strong>
      </p>
    </section>
  );
}

export default function ActiveRentalPage() {
  const { t, lang } = useI18n();
  const navigate = useNavigate();
  const [searchParams, setSearchParams] = useSearchParams();
  const { signedIn } = useApp();

  const [records, setRecords] = useState({
    active: [],
    holds: [],
    stations: [],
    pricing: null,
  });
  const [loading, setLoading] = useState(true);
  const [rentalId, setRentalId] = useState(
    searchParams.get("rental"),
  );
  const [holdId, setHoldId] = useState(null);
  const [now, setNow] = useState(Date.now());
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  const paramRental = searchParams.get("rental");
  useEffect(() => {
    if (paramRental) setRentalId(paramRental);
  }, [paramRental]);

  const load = useCallback(async () => {
    try {
      const [active, holds, stationResponse, pricing, wallet] =
        await Promise.all([
          api.rentals.active(),
          api.reservations.active(),
          api.stations.list().catch(() => []),
          api.pricing.active().catch(() => null),
          api.customer.wallet().catch(() => null),
        ]);
      const stationsList = Array.isArray(stationResponse)
        ? stationResponse
        : stationResponse?.content || [];
      const stationsWithSlots = stationsList.map((station) => ({
        ...station,
        returnSlots: Number(station.returnSlotsLeft ?? station.returnSlots ?? 0),
      }));
      setRecords({
        active: active || [],
        holds: holds || [],
        stations: stationsWithSlots,
        pricing,
        wallet,
      });
      // The current reservation is the newest one: the server sends them newest
      // first and a new reservation replaces the hold before it.
      const holdsNewestFirst = [...(holds || [])].sort(
        (a, b) => new Date(b.createdAt || 0) - new Date(a.createdAt || 0) || b.id - a.id,
      );
      setRecords((current) => ({ ...current, holds: holdsNewestFirst }));
      setHoldId((current) =>
        holdsNewestFirst.some(
          (item) => String(item.id) === String(current),
        )
          ? current
          : holdsNewestFirst[0]?.id || null,
      );
      setRentalId((current) =>
        (active || []).some(
          (item) => String(item.id) === String(current),
        )
          ? current
          : (active || [])[0]?.id || null,
      );
      setError("");
    } catch (cause) {
      setError(cause.message);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    if (!signedIn) return undefined;
    setLoading(true);
    load();
    const refresh = window.setInterval(load, 30000);
    const tick = window.setInterval(
      () => setNow(Date.now()),
      1000,
    );
    return () => {
      window.clearInterval(refresh);
      window.clearInterval(tick);
    };
  }, [signedIn, load]);

  /** The hours a customer may buy, and what each one costs, from the owner's settings. */
  const walletSettings = records.wallet?.settings || null;
  const minHours = Number(walletSettings?.minHours || 1);
  const maxHours = Number(walletSettings?.maxHours || 12);
  const hourlyPrice = Number(walletSettings?.hourlyPrice || 0);
  // Hours added to a running rental are priced by their own setting, which the owner can move
  // without touching what a new rental costs.
  const extraHourPrice = Number(
    walletSettings?.extensionHourPrice ?? walletSettings?.hourlyPrice ?? 0,
  );
  const [hours, setHours] = useState(minHours);

  const [extendHours, setExtendHours] = useState(1);
  const [extending, setExtending] = useState(false);
  const [extendError, setExtendError] = useState("");
  const [extendNotice, setExtendNotice] = useState("");

  /** Buys more hours on the running rental. The server takes the money and moves the end. */
  async function extendRental() {
    if (!active || extending) return;
    setExtending(true);
    setExtendError("");
    setExtendNotice("");
    try {
      await api.rentals.extend(active.id, extendHours);
      await load();
      setExtendNotice(
        t("Extended by {n} hour(s). The countdown now runs to the new end.", { n: extendHours }),
      );
    } catch (cause) {
      setExtendError(cause.message);
    } finally {
      setExtending(false);
    }
  }

  async function holdAction(action) {
    const hold = records.holds.find(
      (item) => String(item.id) === String(holdId),
    );
    if (!hold || busy) return;
    setBusy(true);
    setError("");
    try {
      if (action === "start")
        await api.rentals.start(hold.id, hours);
      else await api.reservations.cancel(hold.id);
      setHoldId(null);
      await load();
    } catch (cause) {
      setError(cause.message);
    } finally {
      setBusy(false);
    }
  }

  if (!signedIn) {
    return (
      <>
        <a className="skip-link" href="#main-content">{t("Skip to main content")}</a>
        <main id="main-content" className="details-main">
          <section
            className="login-required-card"
            role="status"
          >
            <span
              className="login-required-icon"
              aria-hidden="true"
            >
              <LockIcon size={22} />
            </span>
            <h1>{t("Sign in to see your active rental")}</h1>
            <p>{t("Your rental details and return options are available after you sign in.")}</p>
            <p className="muted small">
              {t("A staff account does not rent: staff sign in at the admin console. To rent, create a customer account, and you may use the same email.")}
            </p>
            <Link
              className="login-required-button"
              to="/login?next=%2Factive-rental"
            >{t("Sign in")}</Link>
          </section>
        </main>
      </>
    );
  }

  const active = records.active.find(
    (item) => String(item.id) === String(rentalId),
  );
  const currentHold = records.holds.find(
    (item) => String(item.id) === String(holdId),
  );
  const seconds = active
    ? Math.max(
        0,
        Math.floor(
          (now - new Date(active.startTime).getTime()) /
            1000,
        ),
      )
    : 0;
  const secsLeft = currentHold
    ? Math.max(
        0,
        Math.floor(
          (new Date(currentHold.expiresAt).getTime() -
            now) /
            1000,
        ),
      )
    : 0;
  // Giving a hold up is free inside the owner's grace window, counted from the moment the hold
  // was taken. The hold ends durationMinutes after it began, so the start is that back from the
  // expiry, and the free window is the grace on top of it.
  const cancelFee = Number(walletSettings?.cancelFee ?? 0);
  const cancelGraceMinutes = Number(walletSettings?.cancelGraceMinutes ?? 0);
  const holdFreeUntil = currentHold?.expiresAt
    ? new Date(
        new Date(currentHold.expiresAt).getTime() -
          (Number(currentHold.durationMinutes) || 0) * 60000 +
          cancelGraceMinutes * 60000,
      )
    : null;
  const holdFreeUntilText = holdFreeUntil
    ? holdFreeUntil.toLocaleTimeString(lang === "ar" ? "ar-EG" : "en-GB", {
        hour: "2-digit",
        minute: "2-digit",
      })
    : "";
  const minutesSec = seconds % 60;
  // The ring drains as the bought hours are used: full at the start, empty when the time is up.
  const rentalEnd = active?.plannedEndTime || active?.endTime || null;
  const totalSeconds = rentalEnd && active?.startTime
    ? Math.max(1, Math.round((new Date(rentalEnd).getTime() - new Date(active.startTime).getTime()) / 1000))
    : 0;
  const secondsLeftRental = rentalEnd
    ? Math.max(0, Math.round((new Date(rentalEnd).getTime() - now) / 1000))
    : 0;
  const remainingFormatted = `${String(Math.floor(secondsLeftRental / 3600)).padStart(2, "0")}:${String(Math.floor((secondsLeftRental % 3600) / 60)).padStart(2, "0")}:${String(secondsLeftRental % 60).padStart(2, "0")}`;
  // Past the bought hours the same clock counts up: 00:00:01, 00:00:02 ... in red, and the
  // server takes a late hour from the wallet as each one passes, whether the page is open or not.
  const lateSeconds = rentalEnd
    ? Math.max(0, Math.round((now - new Date(rentalEnd).getTime()) / 1000))
    : 0;
  const isLate = lateSeconds > 0;
  const lateFormatted = `${String(Math.floor(lateSeconds / 3600)).padStart(2, "0")}:${String(Math.floor((lateSeconds % 3600) / 60)).padStart(2, "0")}:${String(lateSeconds % 60).padStart(2, "0")}`;
  const lateFeePerHour = Number(records.wallet?.settings?.lateFeePerHour || 0);
  const lateHoursCharged = Number(active?.lateHoursCharged || 0);
  const circleOffset = totalSeconds
    ? circumference * (1 - Math.min(1, secondsLeftRental / totalSeconds))
    : circumference;
  const cap = Number(records.pricing?.dailyMaxFee || 0);
  const returnStations = records.stations
    .filter(
      (station) => Number(station.returnSlots || 0) > 0,
    )
    .sort((a, b) => b.returnSlots - a.returnSlots)
    .slice(0, 5);

  const warnBefore = Number(records.wallet?.settings?.warnMinutesBefore || 15);
  const minutesLeft = (() => {
    if (!rentalEnd) return null;
    const end = new Date(rentalEnd).getTime();
    if (Number.isNaN(end)) return null;
    return Math.max(0, Math.ceil((end - now) / 60000));
  })();

  const elapsedFormatted = `${String(Math.floor(seconds / 3600)).padStart(2, "0")}:${String(Math.floor((seconds % 3600) / 60)).padStart(2, "0")}:${String(seconds % 60).padStart(2, "0")}`;
  const countdownFormatted = currentHold
    ? secsLeft
      ? `${String(Math.floor(secsLeft / 60)).padStart(2, "0")}:${String(secsLeft % 60).padStart(2, "0")}`
      : t("Expired")
    : "--:--";

  return (
    <>
      <a className="skip-link" href="#main-content">{t("Skip to main content")}</a>

      <main id="main-content" className="details-main">
        <div className="status-bar">
          <span className="pill-blue">{t("My PowerBanks")}</span>
          <span id="rental-ref" className="muted-sm">
            {active ? `${t("Reference")} ${active.reference}` : ""}
          </span>
        </div>

        {error && (
          <div
            id="banner"
            className="data-banner is-error"
            role="alert"
          >
            {error}
          </div>
        )}

        {currentHold && (
          <section
            className="card reservation-panel"
            id="reservation-panel"
          >
            <div className="reservation-panel__main">
              <div className="reservation-panel__heading">
                <span className="pill-blue">{t("PowerBank on hold")}</span>
                <span
                  className="reservation-countdown"
                  id="hold-countdown"
                  aria-live="off"
                >
                  {countdownFormatted}
                </span>
              </div>
              <h2>{t("Start your reserved PowerBank")}</h2>
              <p id="hold-summary" className="muted-lg">
                {t("Unit {serial} is reserved for you.", {
                  serial: currentHold.powerBankSerial,
                })}
              </p>
              <p className="reservation-panel__station">
                <strong id="hold-station">
                  {holdStationName(currentHold, lang)}
                </strong>
                <span id="hold-address">
                  {holdStationAddress(currentHold, lang)}
                </span>
              </p>
              {holdFreeUntil && (
                <p className="data-banner is-info" id="hold-cancel-terms">
                  {cancelFee > 0
                    ? t(
                        "If you change your mind, cancel before {time} and pay nothing. After that a fee of {fee} applies.",
                        { time: holdFreeUntilText, fee: cash(cancelFee) },
                      )
                    : t(
                        "If you change your mind, cancel before {time} and pay nothing.",
                        { time: holdFreeUntilText },
                      )}
                </p>
              )}
            </div>

            <div className="reservation-panel__actions">
              {records.holds.length > 1 && (
                <>
                  <label
                    htmlFor="hold-picker"
                    id="hold-picker-label"
                  >{t("Choose a reservation")}</label>
                  <select
                    id="hold-picker"
                    name="hold-picker"
                    value={currentHold.id}
                    onChange={(event) =>
                      setHoldId(event.target.value)
                    }
                  >
                    {records.holds.map((item) => (
                      <option key={item.id} value={item.id}>
                        {item.powerBankSerial} ·{" "}
                        {holdStationName(item, lang)}
                      </option>
                    ))}
                  </select>
                </>
              )}
              <label htmlFor="hold-hours" id="hold-hours-label">
                {t("How many hours?")}
              </label>
              <select
                id="hold-hours"
                name="hold-hours"
                value={hours}
                onChange={(event) => setHours(Number(event.target.value))}
                disabled={busy}
              >
                {Array.from(
                  { length: Math.max(0, maxHours - minHours + 1) },
                  (_, index) => minHours + index,
                ).map((value) => (
                  <option key={value} value={value}>
                    {t("{n} hour(s) · {price}", {
                      n: value,
                      price: `${(hourlyPrice * value).toFixed(2)} ${t("EGP")}`,
                    })}
                  </option>
                ))}
              </select>
              <button
                className="btn-primary"
                type="button"
                id="hold-start"
                disabled={busy || secsLeft === 0}
                onClick={() => holdAction("start")}
              >{t("Start rental")}</button>
              <button
                className="btn-secondary"
                type="button"
                id="hold-cancel"
                disabled={busy}
                onClick={() => holdAction("cancel")}
              >{t("Cancel reservation")}</button>
            </div>
          </section>
        )}

        {currentHold && !active && (
          <RentalCodeCard
            serial={currentHold.powerBankSerial}
            stationId={currentHold.stationId}
            note={t("Show this code at the station to collect the PowerBank you reserved.")}
          />
        )}

        {active && (
          <div className="grid-main" id="content">
            {records.active.length > 1 && (
              <div
                className="card rental-picker"
                id="rental-picker-wrap"
              >
                <label htmlFor="rental-picker">{t("Switch active PowerBank")}</label>
                <select
                  id="rental-picker"
                  name="rental-picker"
                  value={active.id}
                  onChange={(event) => {
                    const id = event.target.value;
                    setRentalId(id);
                    const next = new URLSearchParams(
                      searchParams,
                    );
                    next.set("rental", id);
                    setSearchParams(next, {
                      replace: true,
                    });
                  }}
                >
                  {records.active.map((item) => (
                    <option key={item.id} value={item.id}>
                      {item.powerBankSerial} ·{" "}
                      {rentalStationName(item, lang)}
                    </option>
                  ))}
                </select>
              </div>
            )}

            <div className="col-left">
              <section className="card timer-card">
                <div className="hdr">
                  <div>
                    <span className="label">{t("Current interval")}</span>
                    <h2>{t("Hourly billing")}</h2>
                  </div>
                  <span className="chip-live">{t("Live")}</span>
                </div>

                <div className="ring-wrap">
                  <svg
                    viewBox="0 0 240 240"
                    className="ring"
                    aria-hidden="true"
                  >
                    <circle
                      cx="120"
                      cy="120"
                      r="108"
                      className="ring-track"
                    />
                    <circle
                      cx="120"
                      cy="120"
                      r="108"
                      className={`ring-bar${isLate ? " is-late" : ""}`}
                      id="ring-bar"
                      style={
                        isLate
                          ? {
                              // Late: the ring is the hour being charged. It fills through the
                              // hour like a clock hand and starts again with the next one, so the
                              // red arc moves with the real clock instead of spinning on its own.
                              strokeDasharray: circumference,
                              strokeDashoffset:
                                circumference * (1 - (lateSeconds % 3600) / 3600),
                            }
                          : {
                              strokeDasharray: circumference,
                              strokeDashoffset: circleOffset,
                            }
                      }
                    />
                  </svg>
                  <div className={`ring-text${isLate ? " is-late" : ""}`}>
                    <span>{isLate ? t("Late by") : t("Time left")}</span>
                    <strong
                      id="elapsed"
                      className={
                        isLate
                          ? "is-late"
                          : minutesLeft !== null && minutesLeft <= warnBefore
                            ? "is-warning"
                            : ""
                      }
                    >
                      {isLate ? lateFormatted : remainingFormatted}
                    </strong>
                    <small id="cycle-note">
                      {isLate
                        ? t("Charged hour by hour")
                        : rentalEnd
                          ? t("Ends at {time}", { time: dateTime(rentalEnd) })
                          : t("In current billing minute")}
                    </small>
                  </div>
                </div>

                <div className="times">
                  <div>
                    <span className="label">{t("Rental started")}</span>
                    <strong id="started">
                      {dateTime(active.startTime)}
                    </strong>
                  </div>
                  {rentalEnd && (
                    <div>
                      <span className="label">{t("Time left")}</span>
                      <strong id="time-left" className={minutesLeft !== null && minutesLeft <= warnBefore ? "is-warning" : ""}>
                        {minutesLeft === null
                          ? "—"
                          : minutesLeft <= 0
                            ? t("Time is up")
                            : `${String(Math.floor(minutesLeft / 60)).padStart(2, "0")}:${String(minutesLeft % 60).padStart(2, "0")}`}
                      </strong>
                    </div>
                  )}
                </div>

                {/* What this rental has cost so far, from the server's own figures, so the late
                    hours appear here the moment they are taken from the wallet. */}
                <div className="rental-costs" id="rental-costs">
                  <div>
                    <span>{t("Reservation fee")}</span>
                    <strong id="cost-reservation">
                      {cash(active.reservationFee || 0)}
                    </strong>
                  </div>
                  <div>
                    <span>{t("Hours paid up front")}</span>
                    <strong id="cost-hours">
                      {cash(active.rentalCost || 0)}
                    </strong>
                  </div>
                  {Number(active.lateFee) > 0 && (
                    <div className="is-late">
                      <span>{t("Late fee")}</span>
                      <strong id="cost-late">
                        {cash(active.lateFee)}
                      </strong>
                    </div>
                  )}
                  <div className="rental-costs-total">
                    <span>{t("Total so far")}</span>
                    <strong id="cost-total">
                      {cash(active.cost || 0)}
                    </strong>
                  </div>
                </div>

                {isLate && (
                  <p className="late-summary" id="late-summary">
                    {lateHoursCharged > 0
                      ? t("{hours} late hour(s) taken so far, EGP {fee} each.", {
                          hours: lateHoursCharged,
                          fee: lateFeePerHour.toFixed(2),
                        })
                      : t("EGP {fee} is taken for every hour the PowerBank stays out.", {
                          fee: lateFeePerHour.toFixed(2),
                        })}
                  </p>
                )}
                {minutesLeft !== null && minutesLeft <= warnBefore && (
                  <p className="data-banner is-warning" id="time-warning">
                    {minutesLeft <= 0
                      ? t("Your hours are used up. Return the PowerBank now to stop the extra charge.")
                      : t("About {n} minutes left. Return the PowerBank before the time runs out.", { n: minutesLeft })}
                  </p>
                )}

                <div className="extend-box" id="extend-box">
                  <label htmlFor="extend-hours">{t("Need more time?")}</label>
                  <div className="extend-row">
                    <select
                      id="extend-hours"
                      name="extend-hours"
                      value={extendHours}
                      onChange={(event) => setExtendHours(Number(event.target.value))}
                      disabled={extending}
                    >
                      {Array.from({ length: 6 }, (_, index) => index + 1).map((value) => (
                        <option key={value} value={value}>
                          {t("{n} hour(s) · {price}", {
                            n: value,
                            price: `${(extraHourPrice * value).toFixed(2)} ${t("EGP")}`,
                          })}
                        </option>
                      ))}
                    </select>
                    <button
                      className="btn-primary"
                      type="button"
                      id="extend-submit"
                      onClick={extendRental}
                      disabled={extending}
                      aria-busy={extending}
                    >
                      {extending ? t("Extending…") : t("Extend the rental")}
                    </button>
                  </div>
                  {extendError && (
                    <p className="data-banner is-error" role="alert">{extendError}</p>
                  )}
                  {extendNotice && (
                    <p className="data-banner is-info" role="status">{extendNotice}</p>
                  )}
                </div>

                <button
                  className="btn-danger"
                  type="button"
                  id="return-open"
                  onClick={() =>
                    navigate(
                      `/return?rental=${encodeURIComponent(active.id)}`,
                    )
                  }
                >{t("Return PowerBank")}</button>
                <p className="note">{t("Choose a station with a free return slot. Your photos are added on the next step.")}</p>
              </section>

              <RentalCodeCard
                serial={active.powerBankSerial}
                stationId={active.pickupStationId}
                note={t("Show this code at the station. Staff scan it to take the PowerBank back.")}
              />

              <section className="card">
                <h2>{t("3-step return")}</h2>
                <div className="steps3">
                  <div>
                    <b>1</b>
                    <strong>{t("Locate a station")}</strong>
                    <span>{t("Pick any station with a free return slot.")}</span>
                  </div>
                  <div>
                    <b>2</b>
                    <strong>{t("Insert and push")}</strong>
                    <span>{t("Push the PowerBank into an empty bay until it locks.")}</span>
                  </div>
                  <div>
                    <b>3</b>
                    <strong>{t("Add photos")}</strong>
                    <span>{t("Upload photos of the device. The return is then reviewed.")}</span>
                  </div>
                </div>
              </section>
            </div>

            <aside className="col-right">
              <section className="card">
                <div className="unit-head">
                  <div
                    className="unit-icon"
                    aria-hidden="true"
                  >
                    <BatteryIcon size={22} />
                  </div>
                  <div>
                    <span className="label">{t("Unit")}</span>
                    <strong id="unit">
                      {active.powerBankSerial || "—"}
                    </strong>
                  </div>
                  <span className="badge-ok">{t("Rented")}</span>
                </div>

                <div className="fee">
                  <div className="fee-row">
                    <span>{t("Session fee so far")}</span>
                    <strong id="cost">
                      {cash(active.cost)}
                    </strong>
                  </div>
                  <div className="bar">
                    <i
                      id="cost-bar"
                      style={{
                        transform: `scaleX(${cap ? Math.min(1, Number(active.cost || 0) / cap) : 0})`,
                      }}
                    />
                  </div>
                  <small id="rate-note">
                    {t("Rate {price} per hour ({plan})", {
                      price: cash(active.hourlyPrice ?? active.pricePerMinute * 60),
                      // The plan name comes from the server in English; t() translates the
                      // names we know and leaves anything else as it is.
                      plan: active.planName
                        ? t(active.planName)
                        : t("current plan"),
                    })}
                    {cap
                      ? ` · ${t("capped at {cap} per day", { cap: cash(cap) })}`
                      : ""}
                  </small>
                </div>

                <div className="origin">
                  <span className="label">{t("Pick-up station")}</span>
                  <strong id="origin">
                    {rentalStationName(active, lang) || "—"}
                  </strong>
                </div>
              </section>

              <section className="card">
                <h2>{t("Nearby return stations")}</h2>
                <ul className="stations" id="stations">
                  {returnStations.length ? (
                    returnStations.map((station) => (
                      <li key={station.id}>
                        <div>
                          <strong>{stationText(station, lang).name}</strong>
                          <small>{stationText(station, lang).address}</small>
                        </div>
                        <span className="free">
                          {t("{count} free return slots", {
                            count: station.returnSlots,
                          })}
                        </span>
                      </li>
                    ))
                  ) : (
                    <li>
                      <small>{t("No stations have a free return slot right now.")}</small>
                    </li>
                  )}
                </ul>
              </section>
            </aside>
          </div>
        )}

        {!loading && !active && !currentHold && (
          <section className="card empty" id="empty">
            <h2>{t("No active rental or reservation")}</h2>
            <p>{t("You do not have a PowerBank out or on hold right now.")}</p>
            <Link
              className="btn-primary"
              to="/map"
            >{t("Find a station")}</Link>
          </section>
        )}
      </main>
    </>
  );
}
