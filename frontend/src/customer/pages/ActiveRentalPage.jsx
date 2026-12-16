import { useCallback, useEffect, useState } from "react";
import {
  Link,
  useNavigate,
  useSearchParams,
} from "react-router-dom";
import "../styles/details.css";
import "../styles/rental.css";
import { api } from "../../shared/services/api.js";
import { useApp } from "../../shared/context/AppContext.jsx";
import {
  BatteryIcon,
  LockIcon,
} from "../../shared/components/Icons.jsx";

const circumference = 2 * Math.PI * 108;

const cash = (value) =>
  new Intl.NumberFormat("en-EG", {
    style: "currency",
    currency: "EGP",
    maximumFractionDigits: 2,
  }).format(Number(value || 0));

const dateTime = (value) =>
  value ? new Date(value).toLocaleString("en-EG") : "—";

export default function ActiveRentalPage() {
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
      const [active, holds, stationResponse, pricing] =
        await Promise.all([
          api.rentals.active(),
          api.reservations.active(),
          api.stations.list().catch(() => []),
          api.pricing.active().catch(() => null),
        ]);
      const stationsList = Array.isArray(stationResponse)
        ? stationResponse
        : stationResponse?.content || [];
      const stationsWithSlots = await Promise.all(
        stationsList.map(async (station) => {
          const avail = await api.stations
            .availability(station.id)
            .catch(() => null);
          return {
            ...station,
            returnSlots: Number(
              avail?.returnSlotsLeft ??
                station.returnSlots ??
                0,
            ),
          };
        }),
      );
      setRecords({
        active: active || [],
        holds: holds || [],
        stations: stationsWithSlots,
        pricing,
      });
      setHoldId((current) =>
        (holds || []).some(
          (item) => String(item.id) === String(current),
        )
          ? current
          : (holds || [])[0]?.id || null,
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

  async function holdAction(action) {
    const hold = records.holds.find(
      (item) => String(item.id) === String(holdId),
    );
    if (!hold || busy) return;
    setBusy(true);
    setError("");
    try {
      if (action === "start")
        await api.rentals.start(hold.id);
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
        <a className="skip-link" href="#main-content">
          Skip to main content
        </a>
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
            <h1>Sign in to see your active rental</h1>
            <p>
              Your rental details and return options are
              available after you sign in.
            </p>
            <Link
              className="login-required-button"
              to="/pages/customer/login.html?next=%2Fpages%2Fcustomer%2Factive-rental.html"
            >
              Sign in
            </Link>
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
  const minutesSec = seconds % 60;
  const circleOffset =
    circumference * (1 - minutesSec / 60);
  const cap = Number(records.pricing?.dailyMaxFee || 0);
  const returnStations = records.stations
    .filter(
      (station) => Number(station.returnSlots || 0) > 0,
    )
    .sort((a, b) => b.returnSlots - a.returnSlots)
    .slice(0, 5);

  const elapsedFormatted = `${String(Math.floor(seconds / 3600)).padStart(2, "0")}:${String(Math.floor((seconds % 3600) / 60)).padStart(2, "0")}:${String(seconds % 60).padStart(2, "0")}`;
  const countdownFormatted = currentHold
    ? secsLeft
      ? `${String(Math.floor(secsLeft / 60)).padStart(2, "0")}:${String(secsLeft % 60).padStart(2, "0")}`
      : "Expired"
    : "--:--";

  return (
    <>
      <a className="skip-link" href="#main-content">
        Skip to main content
      </a>

      <main id="main-content" className="details-main">
        <div className="status-bar">
          <span className="pill-blue">My PowerBanks</span>
          <span id="rental-ref" className="muted-sm">
            {active ? `Reference ${active.reference}` : ""}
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
                <span className="pill-blue">
                  PowerBank on hold
                </span>
                <span
                  className="reservation-countdown"
                  id="hold-countdown"
                  aria-live="off"
                >
                  {countdownFormatted}
                </span>
              </div>
              <h2>Start your reserved PowerBank</h2>
              <p id="hold-summary" className="muted-lg">
                Unit {currentHold.powerBankSerial} is
                reserved for you.
              </p>
              <p className="reservation-panel__station">
                <strong id="hold-station">
                  {currentHold.stationName}
                </strong>
                <span id="hold-address">
                  {currentHold.stationAddress}
                </span>
              </p>
            </div>

            <div className="reservation-panel__actions">
              {records.holds.length > 1 && (
                <>
                  <label
                    htmlFor="hold-picker"
                    id="hold-picker-label"
                  >
                    Choose a reservation
                  </label>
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
                        {item.stationName}
                      </option>
                    ))}
                  </select>
                </>
              )}
              <button
                className="btn-primary"
                type="button"
                id="hold-start"
                disabled={busy || secsLeft === 0}
                onClick={() => holdAction("start")}
              >
                Start rental
              </button>
              <button
                className="btn-secondary"
                type="button"
                id="hold-cancel"
                disabled={busy}
                onClick={() => holdAction("cancel")}
              >
                Cancel reservation
              </button>
            </div>
          </section>
        )}

        {active && (
          <div className="grid-main" id="content">
            {records.active.length > 1 && (
              <div
                className="card rental-picker"
                id="rental-picker-wrap"
              >
                <label htmlFor="rental-picker">
                  Switch active PowerBank
                </label>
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
                      {item.pickupStationName}
                    </option>
                  ))}
                </select>
              </div>
            )}

            <div className="col-left">
              <section className="card timer-card">
                <div className="hdr">
                  <div>
                    <span className="label">
                      Current interval
                    </span>
                    <h2>Per-minute billing</h2>
                  </div>
                  <span className="chip-live">Live</span>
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
                      className="ring-bar"
                      id="ring-bar"
                      style={{
                        strokeDasharray: circumference,
                        strokeDashoffset: circleOffset,
                      }}
                    />
                  </svg>
                  <div className="ring-text">
                    <span>ELAPSED TIME</span>
                    <strong id="elapsed">
                      {elapsedFormatted}
                    </strong>
                    <small id="cycle-note">
                      In current billing minute
                    </small>
                  </div>
                </div>

                <div className="times">
                  <div>
                    <span className="label">
                      Rental started
                    </span>
                    <strong id="started">
                      {dateTime(active.startTime)}
                    </strong>
                  </div>
                  <div>
                    <span className="label">
                      Next minute due
                    </span>
                    <strong id="next-due">
                      {new Date(
                        new Date(
                          active.startTime,
                        ).getTime() +
                          (Math.floor(seconds / 60) + 1) *
                            60000,
                      ).toLocaleTimeString([], {
                        hour: "2-digit",
                        minute: "2-digit",
                      })}
                    </strong>
                  </div>
                </div>

                <button
                  className="btn-danger"
                  type="button"
                  id="return-open"
                  onClick={() =>
                    navigate(
                      `/pages/customer/return.html?rental=${encodeURIComponent(active.id)}`,
                    )
                  }
                >
                  Return PowerBank
                </button>
                <p className="note">
                  Choose a station with a free return slot.
                  Your photos are added on the next step.
                </p>
              </section>

              <section className="card">
                <h2>3-step return</h2>
                <div className="steps3">
                  <div>
                    <b>1</b>
                    <strong>Locate a station</strong>
                    <span>
                      Pick any station with a free return
                      slot.
                    </span>
                  </div>
                  <div>
                    <b>2</b>
                    <strong>Insert and push</strong>
                    <span>
                      Push the PowerBank into an empty bay
                      until it locks.
                    </span>
                  </div>
                  <div>
                    <b>3</b>
                    <strong>Add photos</strong>
                    <span>
                      Upload photos of the device. The
                      return is then reviewed.
                    </span>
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
                    <span className="label">Unit</span>
                    <strong id="unit">
                      {active.powerBankSerial || "—"}
                    </strong>
                  </div>
                  <span className="badge-ok">Rented</span>
                </div>

                <div className="fee">
                  <div className="fee-row">
                    <span>Session fee so far</span>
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
                    Rate {cash(active.pricePerMinute)} per
                    minute (
                    {active.planName || "current plan"})
                    {cap
                      ? ` · capped at ${cash(cap)} per day`
                      : ""}
                  </small>
                </div>

                <div className="origin">
                  <span className="label">
                    Pick-up station
                  </span>
                  <strong id="origin">
                    {active.pickupStationName || "—"}
                  </strong>
                </div>
              </section>

              <section className="card">
                <h2>Nearby return stations</h2>
                <ul className="stations" id="stations">
                  {returnStations.length ? (
                    returnStations.map((station) => (
                      <li key={station.id}>
                        <div>
                          <strong>{station.name}</strong>
                          <small>{station.address}</small>
                        </div>
                        <span className="free">
                          {station.returnSlots} free return
                          slots
                        </span>
                      </li>
                    ))
                  ) : (
                    <li>
                      <small>
                        No stations have a free return slot
                        right now.
                      </small>
                    </li>
                  )}
                </ul>
              </section>
            </aside>
          </div>
        )}

        {!loading && !active && !currentHold && (
          <section className="card empty" id="empty">
            <h2>No active rental or reservation</h2>
            <p>
              You do not have a PowerBank out or on hold
              right now.
            </p>
            <Link
              className="btn-primary"
              to="/pages/customer/map.html"
            >
              Find a station
            </Link>
          </section>
        )}
      </main>
    </>
  );
}
