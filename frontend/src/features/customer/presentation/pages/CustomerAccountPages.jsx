import { useEffect, useRef, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import "../../../../shared/styles/details.css";
import "../../../../shared/styles/dashboard.css";
import "../../../../shared/styles/profile.css";
import { api } from "../../../api.js";
import { useApp } from "../../../../shared/context/AppContext.jsx";
import { useI18n } from "../../../../shared/i18n/index.jsx";
import { rentalStationName, stationText } from "../../../station/domain/station.js";
import { topUpMethodLabel } from "../../../wallet/domain/topUpMethod.js";
import {
  ArrowRightIcon,
  BatteryIcon,
  CheckIcon,
  ClockIcon,
  LockIcon,
  MapPinIcon,
  ReceiptIcon,
  UploadIcon,
  UserIcon,
} from "../../../../shared/components/Icons.jsx";
import Avatar from "../../../../shared/components/Avatar.jsx";
import ConfirmDialog from "../../../../shared/components/ConfirmDialog.jsx";
import { translateServerText } from "../../../../shared/i18n/serverText.js";
import { squareAvatar } from "../../domain/image.js";
import { currencyLabel, formatDateTime, formatDate, formatMoney } from "../../../../shared/utils/locale.js";

const money = (value) => formatMoney(value);
const dateTime = (value) =>
  value ? formatDateTime(value) : "—";
function SignedOutCard({ title, description, nextPath }) {
  const { t } = useI18n();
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
          <h1>{title}</h1>
          <p>{description}</p>
          <Link
            className="login-required-button"
            to={`/login?next=${encodeURIComponent(nextPath)}`}
          >{t("Sign in")}</Link>
        </section>
      </main>
    </>
  );
}

async function stationSummary(lang) {
  const [stations, pricing] = await Promise.all([
    api.stations.list(),
    api.pricing.active().catch(() => null),
  ]);
  return stations.map((station) => ({
    id: station.id,
    name: stationText(station, lang).name,
    address: stationText(station, lang).address,
    available: Number(station.availableCount || 0),
    returnSlots: Number(station.returnSlotsLeft || 0),
    price: pricing?.hourlyPrice ?? null,
  }));
}

export function DashboardPage() {
  const { t, lang } = useI18n();
  const { signedIn, profile } = useApp();
  const [data, setData] = useState(null);
  const [error, setError] = useState("");
  const [now, setNow] = useState(Date.now());
  const [serverCost, setServerCost] = useState(null);

  useEffect(() => {
    let active = true;
    if (!signedIn)
      return () => {
        active = false;
      };
    // One unhappy call must not blank the whole page: a new account has no wallet
    // row and no history yet, and that used to take the dashboard down with it.
    Promise.all([
      api.reservations.active().catch(() => []),
      api.rentals.active().catch(() => []),
      api.rentals.history().catch(() => []),
      stationSummary(lang).catch(() => []),
      api.customer.points().catch(() => null),
    ])
      .then(([holds, rentals, history, stations, points]) => {
        if (active) {
          setData({ holds, rentals, history, stations, points });
          setError("");
        }
      })
      .catch((cause) => active && setError(cause.message));
    return () => {
      active = false;
    };
  }, [signedIn]);

  const activeRental = data?.rentals?.[0] || null;
  useEffect(() => {
    if (!activeRental) return undefined;
    const clock = window.setInterval(
      () => setNow(Date.now()),
      1000,
    );
    const refresh = window.setInterval(async () => {
      try {
        const current = await api.rentals.active();
        if (current[0]) setServerCost(current[0]);
      } catch {
        // Keep last saved cost while server is unavailable.
      }
    }, 30000);
    return () => {
      window.clearInterval(clock);
      window.clearInterval(refresh);
    };
  }, [activeRental?.id]);

  if (!signedIn) {
    return (
      <SignedOutCard
        title={t("Sign in to see your dashboard")}
        description={t(
          "Your account summary, reservations, and recent rentals appear here after you sign in. A staff account does not have this page: staff sign in at the admin console.",
        )}
        nextPath="/dashboard"
      />
    );
  }

  const holds = [...(data?.holds || [])].sort(
    (a, b) => new Date(b.createdAt || 0) - new Date(a.createdAt || 0) || b.id - a.id,
  );
  const rentals = data?.rentals || [];
  const history = data?.history || [];
  const stations = data?.stations || [];
  const completed = history.filter(
    (rental) => rental.status === "COMPLETED",
  );
  const active = rentals[0] || null;
  const hold = holds[0] || null;
  const spent = completed.reduce(
    (sum, rental) => sum + Number(rental.cost || 0),
    0,
  );
  const elapsed = active
    ? Math.max(
        0,
        Math.floor(
          (now - new Date(active.startTime)) / 1000,
        ),
      )
    : 0;
  const best = [...stations]
    .filter((station) => station.returnSlots > 0)
    .sort((a, b) => b.returnSlots - a.returnSlots)[0];

  // The card counts down the hours bought, not up from the pickup.
  const rentalEnd = active?.plannedEndTime || active?.endTime || null;
  const left = rentalEnd
    ? Math.max(0, Math.floor((new Date(rentalEnd).getTime() - now) / 1000))
    : elapsed;
  // Past the booked hours the same clock counts up, so the card never sits on a dead 00:00:00.
  const lateSeconds = rentalEnd
    ? Math.max(0, Math.floor((now - new Date(rentalEnd).getTime()) / 1000))
    : 0;
  const isLate = lateSeconds > 0;
  const clock = isLate ? lateSeconds : left;
  const leftFormatted = `${String(Math.floor(clock / 3600)).padStart(2, "0")}:${String(Math.floor((clock % 3600) / 60)).padStart(2, "0")}:${String(clock % 60).padStart(2, "0")}`;
  const holdSeconds = hold?.expiresAt
    ? Math.max(
        0,
        Math.floor((new Date(hold.expiresAt) - now) / 1000),
      )
    : 0;
  const holdFormatted = `${String(Math.floor(holdSeconds / 60)).padStart(2, "0")}:${String(holdSeconds % 60).padStart(2, "0")}`;
  const firstName = profile?.fullName
    ? profile.fullName.split(/\s+/)[0]
    : "";

  return (
    <>
      <a className="skip-link" href="#main-content">{t("Skip to main content")}</a>

      <main id="main-content" className="details-main dashboard-main">
        <section className="dash-hero">
          <div className="dash-hero-id">
            <Avatar
              name={profile?.fullName}
              version={profile?.avatarVersion}
              size={64}
            />
            <div className="dash-hero-text">
              <p className="dash-eyebrow">{t("Your account")}</p>
              <h1>
                {firstName
                  ? t("Welcome back, {name}", { name: firstName })
                  : t("Welcome back")}
              </h1>
              <p className="muted-lg" id="summary">
                {!data
                  ? t("Loading your account…")
                  : active
                    ? t("You have a PowerBank out right now.")
                    : hold
                      ? `You have a PowerBank on hold (${holdFormatted} left).`
                      : t("Ready when you are.")}
              </p>
            </div>
          </div>
          <div className="dash-hero-actions">
            <Link
              className="btn-secondary"
              to="/profile"
            >{t("Profile and settings")}</Link>
            <Link
              className="btn-primary"
              to="/map"
            >{t("Find a station")}</Link>
          </div>
        </section>

        {error && (
          <div
            id="banner"
            className="data-banner is-error"
            role="alert"
          >
            {error}
          </div>
        )}

        <div className="stats" id="stats">
          <div className="stat">
            <span className="stat-icon" aria-hidden="true">
              <BatteryIcon size={18} />
            </span>
            <span className="stat-label">{t("Active rentals")}</span>
            <strong id="s-active">
              {data ? rentals.length : "—"}
            </strong>
          </div>
          <div className="stat">
            <span className="stat-icon" aria-hidden="true">
              <ClockIcon size={18} />
            </span>
            <span className="stat-label">{t("Reservations")}</span>
            <strong id="s-holds">
              {data ? holds.length : "—"}
            </strong>
          </div>
          <div className="stat">
            <span className="stat-icon" aria-hidden="true">
              <CheckIcon size={18} />
            </span>
            <span className="stat-label">{t("Completed rentals")}</span>
            <strong id="s-done">
              {data ? completed.length : "—"}
            </strong>
          </div>
          <div className="stat">
            <span className="stat-icon" aria-hidden="true">
              <ReceiptIcon size={18} />
            </span>
            <span className="stat-label">{t("Total spent")}</span>
            <strong id="s-spent">
              {data ? money(spent) : "—"}
            </strong>
          </div>
        </div>

        <div className="grid-main">
          <div className="col-left">
            {active && (
              <section className="card now-card" id="active-card">
                <div className="hdr">
                  <span className="pill-blue">{t("Active rental")}</span>
                  <span
                    className="muted-sm"
                    id="active-ref"
                  >
                    {active.reference}
                  </span>
                </div>
                <h2 id="active-unit">
                  {active.powerBankSerial}
                </h2>
                <p className="muted-lg" id="active-station">
                  {t("Picked up at {station}", {
                    station: rentalStationName(active, lang),
                  })}
                </p>
                <div className="times">
                  <div>
                    <span className="label">
                      {isLate ? t("Late by") : rentalEnd ? t("Time left") : t("Elapsed")}
                    </span>
                    <strong id="active-elapsed" className={isLate ? "is-late" : ""}>
                      {leftFormatted}
                    </strong>
                    {rentalEnd ? (
                      <small className="muted">
                        {isLate
                          ? t("Charged hour by hour")
                          : t("Ends at {time}", {
                              time: dateTime(rentalEnd),
                            })}
                      </small>
                    ) : null}
                  </div>
                  <div>
                    <span className="label">{t("Cost so far")}</span>
                    <strong id="active-cost">
                      {money(
                        serverCost?.cost ?? active.cost,
                      )}
                    </strong>
                  </div>
                </div>
                <Link
                  className="btn-primary"
                  to="/active-rental"
                >{t("Open active rental")}</Link>
              </section>
            )}

            {!active && hold && (
              <section className="card now-card" id="hold-card">
                <div className="hdr">
                  <span className="pill-green">{t("Reserved")}</span>
                  <span
                    className="muted-sm"
                    id="hold-until"
                  >
                    Until {dateTime(hold.expiresAt)}
                  </span>
                </div>
                <h2 id="hold-unit">
                  {hold.powerBankSerial}
                </h2>
                <p className="muted-lg" id="hold-station">
                  {hold.stationName}
                </p>
                <p className="hold-countdown">
                  <ClockIcon size={16} />
                  <span>{holdFormatted}</span>
                  <span className="muted-sm">
                    {t("left to pick it up")}
                  </span>
                </p>
                <Link
                  className="btn-primary"
                  to="/active-rental"
                >{t("Manage reservation")}</Link>
              </section>
            )}

            {!active && !hold && data && (
              <section className="card now-card is-idle" id="none-card">
                <span className="now-icon" aria-hidden="true">
                  <BatteryIcon size={22} />
                </span>
                <h2>{t("Nothing in progress")}</h2>
                <p className="muted-lg">{t("You have no active rental or reservation. Find a station to rent a PowerBank.")}</p>
                <div style={{ marginTop: "14px" }}>
                  <Link
                    className="btn-primary"
                    to="/map"
                  >{t("Find a station")}</Link>
                </div>
              </section>
            )}

            <section className="card">
              <div className="hdr">
                <h2>{t("Recent rentals")}</h2>
                <Link
                  className="text-link"
                  to="/rentals"
                >
                  {t("View all")} →
                </Link>
              </div>
              <ul className="list" id="recent">
                {history.length ? (
                  history.slice(0, 3).map((rental) => (
                    <li key={rental.id}>
                      <div>
                        <strong>
                          {rentalStationName(rental, lang) || "—"}
                        </strong>
                        <small>
                          {dateTime(rental.startTime)} ·{" "}
                          {rental.elapsedMinutes ?? 0} min
                        </small>
                      </div>
                      <div style={{ textAlign: "right" }}>
                        <span
                          className={
                            rental.status === "COMPLETED"
                              ? "badge-done"
                              : "badge-live"
                          }
                        >
                          {rental.status === "COMPLETED"
                            ? t("Completed")
                            : t("Active")}
                        </span>
                        <small>{money(rental.cost)}</small>
                      </div>
                    </li>
                  ))
                ) : (
                  <li className="empty-line">{t("No rentals yet.")}</li>
                )}
              </ul>
            </section>
          </div>

          <aside className="col-right">
            <section className="card">
              <h2>{t("Quick actions")}</h2>
              <div className="actions-col">
                <Link
                  to="/map"
                  className="action"
                >
                  <MapPinIcon size={16} />
                  <span>{t("Find a station")}</span>
                  <ArrowRightIcon size={15} />
                </Link>
                <Link
                  to="/active-rental"
                  className="action"
                >
                  <BatteryIcon size={16} />
                  <span>{t("View active rental")}</span>
                  <ArrowRightIcon size={15} />
                </Link>
                <Link
                  to="/rentals"
                  className="action"
                >
                  <ReceiptIcon size={16} />
                  <span>{t("Rental history")}</span>
                  <ArrowRightIcon size={15} />
                </Link>
                <Link
                  to="/profile"
                  className="action"
                >
                  <UserIcon size={16} />
                  <span>{t("Profile and settings")}</span>
                  <ArrowRightIcon size={15} />
                </Link>
              </div>
            </section>

            <section className="card points-mini" id="points-mini">
              <div className="hdr">
                <h2>{t("Your points")}</h2>
                <Link
                  className="text-link"
                  to="/profile"
                >{t("View points")}</Link>
              </div>
              <p className="points-mini-value">
                <strong>
                  {data?.points ? data.points.balance : "—"}
                </strong>
                <span className="muted-sm">
                  {t("points available")}
                </span>
              </p>
              <p className="muted small">
                {t("You earn points with every completed rental and every friend who joins with your code.")}
              </p>
            </section>

            <section className="card">
              <h2>{t("Best return point")}</h2>
              <p className="muted-lg" id="return-point">
                {best
                  ? t("{station} · {address} ({count} free slots)", {
                      station: best.name,
                      address: best.address,
                      count: best.returnSlots,
                    })
                  : data
                    ? t("No station has a free return slot right now.")
                    : t("Loading stations…")}
              </p>
            </section>
          </aside>
        </div>

        <p className="dash-footnote">
          {t("This page is your account at a glance. Your name, phone, photo and password are in")}{" "}
          <Link to="/profile">
            {t("Profile and settings")}
          </Link>
          .
        </p>
      </main>
    </>
  );
}


/**
 * The customer's wallet: what they have, what came from points, and asking the
 * owner to add more. Nothing here moves money by itself - a top-up is a request
 * until an administrator approves it.
 */
/** The wallet ledger in words a customer reads, not the codes the server stores. */
function walletKindLabel(kind, t) {
  const labels = {
    TOPUP: t("Top-up"),
    RESERVATION_FEE: t("Reservation fee"),
    RENTAL_PREPAID: t("Hours paid up front"),
    RENTAL_SETTLEMENT: t("Extra time charged"),
    LATE_FEE: t("Late fee"),
    CANCEL_FEE: t("Cancellation fee"),
    DAMAGE_FEE: t("Damage charge"),
    DAMAGE: t("Damage charge"),
    CANCEL: t("Cancellation fee"),
    LATE: t("Late fee"),
    CANCEL_FEE: t("Cancellation fee"),
    DAMAGE_FEE: t("Damage charge"),
    REFUND: t("Refund"),
    GIFT_REFUND: t("Refund to gift balance"),
    GIFT_EARNED: t("Gift balance from points"),
    GIFT_SPENT: t("Gift balance used"),
    ADMIN_ADJUST: t("Adjustment by the office"),
    REVERSAL: t("Correction"),
    POINTS_REDEEMED: t("Points turned into balance"),
  };
  return labels[kind] || t("Wallet movement");
}

/**
 * Everything the wallet has paid out, with the date and the reason, taken from the ledger the
 * server keeps — never from a number worked out here.
 */
function WalletDeductions({ entries, t, lang }) {
  const out = (entries || []).filter((entry) => Number(entry.amount) < 0);
  const total = out.reduce((sum, entry) => sum + Math.abs(Number(entry.amount)), 0);
  return (
    <div className="wallet-deductions" id="wallet-deductions">
      <h3>{t("What was taken from your wallet")}</h3>
      {out.length === 0 ? (
        <p className="muted-sm" id="wallet-deductions-empty">
          {t("No money has been taken from your wallet yet.")}
        </p>
      ) : (
        <>
          <ul className="wallet-entries">
            {out.map((entry) => (
              <li key={`deduction-${entry.id}`}>
                <span className="wallet-entry-label">
                  <span className="muted-sm">{walletKindLabel(entry.kind, t)}</span>
                  <span className="wallet-entry-note">
                    {entry.at
                      ? new Date(entry.at).toLocaleString(
                          lang === "ar" ? "ar-EG" : "en-GB",
                          {
                            day: "2-digit",
                            month: "2-digit",
                            year: "numeric",
                            hour: "2-digit",
                            minute: "2-digit",
                          },
                        )
                      : ""}
                    {entry.note ? ` · ${translateServerText(entry.note)}` : ""}
                  </span>
                </span>
                <strong className="is-out">
                  {Math.abs(Number(entry.amount)).toFixed(2)}
                </strong>
              </li>
            ))}
          </ul>
          <p className="wallet-deductions-total">
            <span>{t("Total taken")}</span>
            <strong className="is-out">{total.toFixed(2)}</strong>
          </p>
        </>
      )}
    </div>
  );
}

/**
 * Everything the wallet has paid out, with the date and the reason, taken from the ledger the
 * server keeps — never from a number worked out here.
 */
function WalletCard() {
  const { t, lang } = useI18n();
  const [wallet, setWallet] = useState(null);
  const [error, setError] = useState("");
  const [amount, setAmount] = useState("");
  const [method, setMethod] = useState("");
  const [note, setNote] = useState("");
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState("");
  const [receiptFile, setReceiptFile] = useState(null);
  const [receiptPreview, setReceiptPreview] = useState("");
  const receiptInputRef = useRef(null);

  useEffect(() => {
    if (!receiptFile) {
      setReceiptPreview("");
      return undefined;
    }
    const url = URL.createObjectURL(receiptFile);
    setReceiptPreview(url);
    return () => URL.revokeObjectURL(url);
  }, [receiptFile]);

  const load = () =>
    api.customer
      .wallet()
      .then((data) => {
        setWallet(data);
        setError("");
        if (!method && data?.topUp?.methods?.length) {
          setMethod(data.topUp.methods[0]);
        }
      })
      .catch((cause) => setError(cause.message));

  useEffect(() => {
    load();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const money = (value) => formatMoney(value);

  async function submit(event) {
    event.preventDefault();
    setBusy(true);
    setMessage("");
    try {
      const created = await api.customer.requestTopUp({
        amount: Number(amount),
        method,
        note: note.trim() || null,
      });
      if (receiptFile && created?.id) {
        try {
          await api.customer.topUpReceipt.upload(created.id, receiptFile);
        } catch (photoError) {
          setMessage(
            t("The request is saved, but the photo did not upload. Open the request and add it again."),
          );
        }
      }
      setAmount("");
      setNote("");
      setReceiptFile(null);
      if (receiptInputRef.current) receiptInputRef.current.value = "";
      setMessage(t("Your top-up request is with us. It appears here once it is approved."));
      await load();
    } catch (cause) {
      setMessage(cause.message);
    } finally {
      setBusy(false);
    }
  }

  async function cancel(id) {
    setBusy(true);
    try {
      await api.customer.cancelTopUp(id);
      await load();
    } catch (cause) {
      setMessage(cause.message);
    } finally {
      setBusy(false);
    }
  }

  const enabled = wallet?.enabled !== false;
  const pending = (wallet?.topUps || []).filter(
    (item) => item.status === "PENDING",
  );
  // A decided request stays on the page: an approved one in green, a rejected one in red.
  const decided = (wallet?.topUps || [])
    .filter((item) => item.status && item.status !== "PENDING")
    .slice(0, 6);

  return (
    <section className="card wallet-card" id="wallet">
      <div className="points-head">
        <div>
          <h2>{t("Your wallet")}</h2>
          <p className="muted-lg">
            {t("Pay for rentals from your balance, and top it up whenever you need to.")}
          </p>
        </div>
        <strong className="points-balance" id="wallet-total">
          {wallet ? money(wallet.total ?? wallet.balance) : "—"}
        </strong>
      </div>

      {error && <p className="form-error">{error}</p>}

      {wallet && (
        <>
          <div className="wallet-split">
            <div>
              <span className="muted-sm">{t("Balance")}</span>
              <strong id="wallet-balance">{money(wallet.balance)}</strong>
            </div>
            <div>
              <span className="muted-sm">{t("Gift balance from points")}</span>
              <strong id="wallet-gift">{money(wallet.giftBalance)}</strong>
            </div>
            <div>
              <span className="muted-sm">{t("Needed to reserve")}</span>
              <strong>{money(wallet.requiredToReserve)}</strong>
            </div>
          </div>

          {!enabled && (
            <p className="muted small" id="wallet-off">
              {t("The wallet is not switched on yet. Rentals work as they always have until it is.")}
            </p>
          )}

          <form className="wallet-topup" onSubmit={submit}>
            <label>
              {t("Amount")}
              <input
                type="number"
                min={wallet.settings?.minTopUp ?? 1}
                max={wallet.settings?.maxTopUp ?? undefined}
                step="0.5"
                value={amount}
                onChange={(event) => setAmount(event.target.value)}
                placeholder={String(wallet.settings?.minTopUp ?? "")}
                required
                disabled={!enabled || busy}
              />
            </label>
            {wallet.topUp?.methods?.length ? (
              <label>
                {t("How you will pay")}
                <select
                  value={method}
                  onChange={(event) => setMethod(event.target.value)}
                  disabled={!enabled || busy}
                >
                  {wallet.topUp.methods.map((item) => (
                    <option key={item} value={item}>
                      {topUpMethodLabel(item, t)}
                    </option>
                  ))}
                </select>
              </label>
            ) : null}
            <label>
              {t("Note (optional)")}
              <input
                type="text"
                value={note}
                onChange={(event) => setNote(event.target.value)}
                placeholder={t("Transfer reference or how you paid")}
                disabled={!enabled || busy}
              />
            </label>
            <div className="wallet-receipt wide">
              <span className="wallet-receipt-label">
                {t("Photo of the transfer (optional)")}
              </span>
              <input
                ref={receiptInputRef}
                id="topup-receipt"
                className="wallet-receipt-input"
                type="file"
                accept="image/jpeg,image/png,image/webp"
                onChange={(event) =>
                  setReceiptFile(event.target.files?.[0] || null)
                }
                disabled={!enabled || busy}
              />
              <div className="wallet-receipt-row">
                <button
                  type="button"
                  className="btn-secondary"
                  onClick={() => receiptInputRef.current?.click()}
                  disabled={!enabled || busy}
                >
                  {receiptFile
                    ? t("Change the photo")
                    : t("Attach the transfer photo")}
                </button>
                {receiptFile ? (
                  <>
                    <span className="muted small">
                      {receiptFile.name}
                    </span>
                    <button
                      type="button"
                      className="text-link"
                      onClick={() => {
                        setReceiptFile(null);
                        if (receiptInputRef.current)
                          receiptInputRef.current.value = "";
                      }}
                      disabled={busy}
                    >
                      {t("Remove")}
                    </button>
                  </>
                ) : null}
              </div>
              {receiptPreview ? (
                <img
                  className="wallet-receipt-preview"
                  src={receiptPreview}
                  alt={t("The transfer photo you chose")}
                />
              ) : null}
            </div>
            <button
              type="submit"
              className="wallet-submit"
              disabled={!enabled || busy || !amount}
            >
              {busy ? t("Sending…") : t("Request a top-up")}
            </button>
          </form>

          {message && <p className="muted small">{message}</p>}

          {pending.length > 0 && (
            <ul className="wallet-pending">
              {pending.map((item) => (
                <li key={item.id}>
                  <span>
                    {money(item.amount)} · {t("waiting for approval")}
                  </span>
                  <button
                    type="button"
                    className="text-link"
                    onClick={() => cancel(item.id)}
                    disabled={busy}
                  >
                    {t("Cancel")}
                  </button>
                </li>
              ))}
            </ul>
          )}

          {decided.length > 0 && (
            <ul className="wallet-decided">
              {decided.map((item) => {
                const rejected = item.status === "REJECTED";
                return (
                  <li
                    key={item.id}
                    className={rejected ? "is-rejected" : "is-approved"}
                  >
                    <span>
                      {money(item.amount)} ·{" "}
                      {rejected
                        ? t("rejected")
                        : t("approved and added to your balance")}
                      {rejected && item.adminNote
                        ? ` · ${item.adminNote}`
                        : ""}
                    </span>
                    <strong>{rejected ? t("Rejected") : t("Approved")}</strong>
                  </li>
                );
              })}
            </ul>
          )}

          <WalletDeductions
            entries={wallet.entries}
            t={t}
            lang={lang}
          />

          {wallet.entries?.length > 0 && (
            <ul className="wallet-entries">
              {wallet.entries.slice(0, 6).map((entry) => (
                <li key={entry.id}>
                  <span className="wallet-entry-label">
                    <span className="muted-sm">{walletKindLabel(entry.kind, t)}</span>
                    {entry.note ? (
                      <span className="wallet-entry-note">{translateServerText(entry.note)}</span>
                    ) : null}
                  </span>
                  <strong
                    className={
                      Number(entry.amount) < 0 ? "is-out" : "is-in"
                    }
                  >
                    {Number(entry.amount) < 0 ? "" : "+"}
                    {Number(entry.amount).toFixed(2)}
                  </strong>
                </li>
              ))}
            </ul>
          )}
        </>
      )}
    </section>
  );
}

export function ProfilePage() {
  const { t } = useI18n();
  const navigate = useNavigate();
  const {
    signedIn,
    profile,
    setProfile,
    logout,
  } = useApp();

  const [error, setError] = useState("");
  const [points, setPoints] = useState(null);
  const [redeemPoints, setRedeemPoints] = useState("");
  const [redeemBusy, setRedeemBusy] = useState(false);
  const [redeemAsk, setRedeemAsk] = useState(false);
  const [redeemError, setRedeemError] = useState("");
  const [redeemDone, setRedeemDone] = useState("");
  const [notice, setNotice] = useState("");
  const [profileMessage, setProfileMessage] = useState("");
  const [passwordMessage, setPasswordMessage] =
    useState("");
  const [passwordChanged, setPasswordChanged] = useState(false);
  const [profileBusy, setProfileBusy] = useState(false);
  const [passwordBusy, setPasswordBusy] = useState(false);
  const [name, setName] = useState(profile?.fullName || "");
  const [phone, setPhone] = useState(profile?.phone || "");
  const [avatarMessage, setAvatarMessage] = useState("");
  const [avatarBusy, setAvatarBusy] = useState(false);
  const avatarInputRef = useRef(null);
  const [passwords, setPasswords] = useState({
    current: "",
    next: "",
    confirm: "",
  });

  useEffect(() => {
    if (!signedIn) return;
    api.customer
      .points()
      .then(setPoints)
      .catch(() => setPoints(null));
  }, [signedIn]);

  // Load the profile once per signed-in session. The form is only overwritten
  // while the customer has not edited it, so a late response cannot undo an edit.
  const editedRef = useRef(false);
  useEffect(() => {
    let active = true;
    if (!signedIn)
      return () => {
        active = false;
      };
    api.customer
      .me()
      .then((result) => {
        if (!active) return;
        setProfile(result);
        if (!editedRef.current) {
          setName(result.fullName || "");
          setPhone(result.phone || "");
        }
        setError("");
      })
      .catch((cause) => {
        if (!active) return;
        if (cause.status !== 401) setError(cause.message);
      });
    return () => {
      active = false;
    };
  }, [signedIn, setProfile]);

  async function saveProfile(event) {
    event.preventDefault();
    if (!name.trim()) {
      setProfileMessage(t("Please enter your full name."));
      return;
    }
    if (
      phone.trim() &&
      !/^\+?[0-9 ()-]{7,20}$/.test(phone.trim())
    ) {
      setProfileMessage(t("Enter a valid mobile number."));
      return;
    }
    setProfileBusy(true);
    setProfileMessage("");
    try {
      const updated = await api.customer.update({
        fullName: name.trim(),
        phone: phone.trim() || null,
        languagePreference:
          profile?.languagePreference || "EN",
        themePreference:
          profile?.themePreference || "LIGHT",
      });
      setProfile(updated);
      setName(updated.fullName || "");
      setPhone(updated.phone || "");
      setProfileMessage(t("Saved."));
    } catch (cause) {
      setProfileMessage(cause.message);
    } finally {
      setProfileBusy(false);
    }
  }

  async function changePassword(event) {
    event.preventDefault();
    if (!passwords.current) {
      setPasswordMessage(t("Enter your current password."));
      return;
    }
    if (
      passwords.next.length < 8 ||
      passwords.next.length > 72 ||
      !/(?=.*[a-z])(?=.*[A-Z])(?=.*\d)(?=.*[^A-Za-z0-9\s])/.test(
        passwords.next,
      )
    ) {
      setPasswordMessage(
        t("Use 8 to 72 characters with upper and lower case letters, a number, and a special character."),
      );
      return;
    }
    if (passwords.next !== passwords.confirm) {
      setPasswordMessage(t("The new passwords do not match."));
      return;
    }
    setPasswordBusy(true);
    setPasswordMessage("");
    try {
      const result = await api.customer.changePassword(
        passwords.current,
        passwords.next,
      );
      setPasswords({ current: "", next: "", confirm: "" });
      setPasswordMessage(
        result?.message || t("Password updated."),
      );
      setPasswordChanged(true);
    } catch (cause) {
      setPasswordMessage(cause.message);
    } finally {
      setPasswordBusy(false);
    }
  }

  /** Shrinks the chosen photo in the browser, then stores it on the account. */
  async function pickAvatar(event) {
    const file = event.target.files?.[0];
    event.target.value = "";
    if (!file) return;
    setAvatarBusy(true);
    setAvatarMessage("");
    try {
      const prepared = await squareAvatar(file);
      const updated = await api.customer.avatar.upload(prepared);
      setProfile(updated);
      setAvatarMessage(t("Photo updated."));
    } catch (cause) {
      setAvatarMessage(
        cause?.message || t("The photo could not be saved."),
      );
    } finally {
      setAvatarBusy(false);
    }
  }

  async function removeAvatar() {
    setAvatarBusy(true);
    setAvatarMessage("");
    try {
      const updated = await api.customer.avatar.remove();
      setProfile(updated);
      setAvatarMessage(t("Photo removed."));
    } catch (cause) {
      setAvatarMessage(
        cause?.message || t("The photo could not be removed."),
      );
    } finally {
      setAvatarBusy(false);
    }
  }

  async function handleLogout() {
    await logout();
    navigate("/");
  }

  async function signInAgain() {
    await logout();
    navigate("/login");
  }

  if (!signedIn) {
    return (
      <SignedOutCard
        title={t("Sign in to see your profile")}
        description={t(
          "Your name, contact details, theme preference, and password are kept on your account.",
        )}
        nextPath="/profile"
      />
    );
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

        <section className="card profile-summary" id="head">
          <div className="profile-photo">
            <div className="profile-photo-frame" id="avatar">
              <Avatar
                name={profile?.fullName}
                version={profile?.avatarVersion}
                size={104}
                label={t("Your profile photo")}
              />
              {avatarBusy && (
                <span className="profile-photo-busy" aria-hidden="true" />
              )}
            </div>
            <input
              ref={avatarInputRef}
              id="avatar-input"
              className="profile-photo-input"
              type="file"
              accept="image/jpeg,image/png,image/webp"
              aria-label={t("Your profile photo")}
              tabIndex={-1}
              onChange={pickAvatar}
            />
            <div className="profile-photo-actions">
              <button
                type="button"
                className="btn-secondary profile-photo-btn"
                disabled={avatarBusy}
                onClick={() => avatarInputRef.current?.click()}
              >
                <UploadIcon size={16} />
                <span>
                  {avatarBusy
                    ? t("Saving…")
                    : profile?.avatarVersion
                      ? t("Change photo")
                      : t("Add photo")}
                </span>
              </button>
              {profile?.avatarVersion ? (
                <button
                  type="button"
                  className="text-link profile-photo-remove"
                  disabled={avatarBusy}
                  onClick={removeAvatar}
                >
                  {t("Remove")}
                </button>
              ) : null}
            </div>
            <p
              className={`profile-feedback profile-photo-feedback${
                avatarMessage === t("Photo updated.") ||
                avatarMessage === t("Photo removed.")
                  ? " ok"
                  : ""
              }`}
              role="status"
              aria-live="polite"
            >
              {avatarMessage}
            </p>
            <p className="profile-photo-hint">
              {t("JPG or PNG, up to 2 MB. It shows in the header and on your dashboard.")}
            </p>
          </div>

          <div className="profile-summary-text">
            <p className="profile-eyebrow">{t("Your account")}</p>
            <h1 id="name">
              {profile?.fullName || t("Loading profile…")}
            </h1>
            <ul className="profile-facts">
              <li>
                <span className="profile-fact-label">{t("Email")}</span>
                <strong id="meta">{profile?.email || "—"}</strong>
              </li>
              <li>
                <span className="profile-fact-label">{t("Mobile number")}</span>
                <strong>
                  {profile?.phone || t("Not added yet")}
                </strong>
              </li>
              {profile?.createdAt ? (
                <li>
                  <span className="profile-fact-label">{t("Member since")}</span>
                  <strong id="since">
                    {formatDate(profile.createdAt)}
                  </strong>
                </li>
              ) : null}
            </ul>
          </div>
          <Link className="btn-secondary profile-summary-link" to="/dashboard">
            {t("Go to your dashboard")}
          </Link>
        </section>

        <div className="profile-grid" id="content">
          <div className="col-left">
            <section className="card profile-section">
              <header className="profile-section-head">
                <h2>{t("Personal information")}</h2>
                <p>{t("Your name and phone are used for reservation and return notices.")}</p>
              </header>
              <form
                id="profile-form"
                noValidate
                onSubmit={saveProfile}
              >
                <label className="profile-field">
                  <span>{t("Full name")}</span>
                  <input
                    id="full-name"
                    name="full-name"
                    autoComplete="name"
                    maxLength={120}
                    required
                    value={name}
                    onChange={(event) => {
                      editedRef.current = true;
                      setName(event.target.value);
                    }}
                  />
                </label>

                <label className="profile-field">
                  <span>{t("Email")}</span>
                  <input
                    id="email"
                    name="email"
                    value={profile?.email || ""}
                    disabled
                    readOnly
                  />
                </label>

                <label className="profile-field">
                  <span>{t("Mobile number")}</span>
                  <input
                    id="phone"
                    name="phone"
                    type="tel"
                    autoComplete="tel"
                    inputMode="tel"
                    maxLength={20}
                    placeholder="+20 1xx xxx xxxx…"
                    value={phone}
                    onChange={(event) => {
                      editedRef.current = true;
                      setPhone(event.target.value);
                    }}
                  />
                </label>

                <p
                  className={`profile-feedback${profileMessage === "Saved." ? " ok" : ""}`}
                  id="profile-error"
                  role="status"
                  aria-live="polite"
                >
                  {profileMessage}
                </p>

                <div style={{ marginTop: "14px" }}>
                  <button
                    className="btn-primary"
                    type="submit"
                    id="save-profile"
                    disabled={profileBusy || !profile}
                  >
                    {profileBusy
                      ? t("Saving…")
                      : t("Save changes")}
                  </button>
                </div>
              </form>
            </section>

          </div>

          <aside className="col-right">
            <section className="card profile-section">
              <header className="profile-section-head">
                <h2>{t("Change password")}</h2>
                <p>{t("Use at least 8 characters. Your current password is required.")}</p>
              </header>
              <form
                id="password-form"
                noValidate
                onSubmit={changePassword}
              >
                <label className="profile-field">
                  <span>{t("Current password")}</span>
                  <input
                    id="current-password"
                    name="current-password"
                    type="password"
                    autoComplete="current-password"
                    required
                    value={passwords.current}
                    onChange={(event) =>
                      setPasswords((p) => ({
                        ...p,
                        current: event.target.value,
                      }))
                    }
                  />
                </label>

                <label className="profile-field">
                  <span>{t("New password")}</span>
                  <input
                    id="new-password"
                    name="new-password"
                    type="password"
                    autoComplete="new-password"
                    minLength={8}
                    maxLength={72}
                    required
                    value={passwords.next}
                    onChange={(event) =>
                      setPasswords((p) => ({
                        ...p,
                        next: event.target.value,
                      }))
                    }
                  />
                </label>

                <label className="profile-field">
                  <span>{t("Confirm new password")}</span>
                  <input
                    id="confirm-password"
                    name="confirm-password"
                    type="password"
                    autoComplete="new-password"
                    minLength={8}
                    maxLength={72}
                    required
                    value={passwords.confirm}
                    onChange={(event) =>
                      setPasswords((p) => ({
                        ...p,
                        confirm: event.target.value,
                      }))
                    }
                  />
                </label>

                <p
                  className={`profile-feedback${passwordMessage === "Password updated." ? " ok" : ""}`}
                  id="password-error"
                  role="status"
                  aria-live="polite"
                >
                  {t(passwordMessage)}
                </p>

                {passwordChanged && (
                  <div
                    className="data-banner"
                    role="alert"
                    id="password-changed"
                  >
                    <p style={{ margin: "0 0 10px" }}>
                      {t("Your password has changed. For your safety every signed-in device, including this one, has been signed out. Sign in again with the new password.")}
                    </p>
                    <button
                      className="btn-primary"
                      type="button"
                      id="password-sign-in-again"
                      onClick={signInAgain}
                    >{t("Sign in again")}</button>
                  </div>
                )}

                <div style={{ marginTop: "14px" }}>
                  <button
                    className="btn-primary"
                    type="submit"
                    id="save-password"
                    disabled={passwordBusy || passwordChanged}
                  >
                    {passwordBusy
                      ? t("Updating…")
                      : t("Update password")}
                  </button>
                </div>
              </form>
            </section>

          </aside>
        </div>

        <WalletCard />

        <section className="card points-card" id="points">
          <div className="points-head">
            <div>
              <h2>{t("Your points")}</h2>
              <p className="muted-lg">{t("Points come from completed rentals and from people you invite.")}</p>
            </div>
            <strong className="points-balance" id="points-balance">
              {points ? points.balance : "—"}
            </strong>
          </div>
          {points ? (
            <>
              <p className="muted small">
                {t("Earn {n} points for each completed rental.", { n: points.rules?.pointsPerCompletedRental ?? 0 })}{" "}
                {t("Invite a friend: you get {mine} and they get {theirs} after their first completed rental.", {
                  mine: points.rules?.referralInviterPoints ?? 0,
                  theirs: points.rules?.referralInviteePoints ?? 0,
                })}
              </p>
              <div className="points-referral">
                <span>{t("Your referral code")}</span>
                <code id="referral-code">{points.referralCode || "—"}</code>
                {points.referralCode ? (
                  <button
                    type="button"
                    className="btn-secondary"
                    onClick={async () => {
                      try {
                        await navigator.clipboard.writeText(points.referralCode);
                        setNotice(t("Referral code copied."));
                      } catch {
                        setNotice(t("Copy the code above and share it."));
                      }
                    }}
                  >{t("Copy")}</button>
                ) : null}
                <span className="muted small">
                  {t("People who joined with your code: {n}.", { n: points.invitedCount ?? 0 })}
                </span>
              </div>
              <div className="points-redeem" id="points-redeem">
                <label htmlFor="redeem-points">{t("How many points do you want to turn into balance?")}</label>
                <div className="points-redeem-row">
                  <input
                    id="redeem-points"
                    type="number"
                    min="1"
                    step="1"
                    inputMode="numeric"
                    value={redeemPoints}
                    onChange={(event) => {
                      setRedeemPoints(event.target.value);
                      setRedeemError("");
                      setRedeemDone("");
                    }}
                    placeholder={t("Number of points")}
                  />
                  <span className="points-redeem-value" id="redeem-value">
                    {t("Worth {amount}", {
                      amount: formatMoney((Number(redeemPoints) || 0) * (Number(points.valuePerPoint) || 0)),
                    })}
                  </span>
                  <button
                    type="button"
                    disabled={
                      redeemBusy ||
                      !Number.isFinite(Number(redeemPoints)) ||
                      Number(redeemPoints) <= 0 ||
                      Number(redeemPoints) > Number(points.redeemable || 0)
                    }
                    onClick={() => setRedeemAsk(true)}
                  >
                    {t("Turn points into balance")}
                  </button>
                </div>
                <p className="muted small">
                  {t("You can turn {n} points into balance now.", { n: points.redeemable ?? 0 })}
                  {" "}
                  {t("Each point is worth {amount}.", {
                    amount: formatMoney(points.valuePerPoint || 0),
                  })}
                </p>
                {points.convertedBaseline > 0 ? (
                  <p className="muted small" id="points-baseline-note">
                    {t("Points you earned before this page existed already went into your wallet balance.")}
                  </p>
                ) : null}
                {redeemError ? <p className="points-redeem-error">{redeemError}</p> : null}
                {redeemDone ? <p className="points-redeem-done">{redeemDone}</p> : null}
              </div>

              <ConfirmDialog
                open={redeemAsk}
                title={t("Turn points into balance")}
                message={t("Turn {n} points into {amount} in your wallet?", {
                  n: Number(redeemPoints) || 0,
                  amount: formatMoney((Number(redeemPoints) || 0) * (Number(points.valuePerPoint) || 0)),
                })}
                confirmLabel={t("Turn them into balance")}
                busy={redeemBusy}
                onConfirm={async () => {
                  setRedeemBusy(true);
                  setRedeemError("");
                  setRedeemDone("");
                  try {
                    const result = await api.customer.redeemPoints(Number(redeemPoints));
                    setRedeemDone(
                      t("{n} points became {amount} in your wallet.", {
                        n: result?.points ?? Number(redeemPoints),
                        amount: formatMoney(result?.amount || 0),
                      }),
                    );
                    setRedeemPoints("");
                    setPoints((current) =>
                      current
                        ? {
                            ...current,
                            balance: result?.balance ?? current.balance,
                            redeemable: result?.redeemable ?? current.redeemable,
                          }
                        : current,
                    );
                  } catch (cause) {
                    setRedeemError(cause.message);
                  } finally {
                    setRedeemBusy(false);
                    setRedeemAsk(false);
                  }
                }}
                onCancel={() => !redeemBusy && setRedeemAsk(false)}
              />

              {points.history?.length ? (
                <ul className="points-history">
                  {points.history.slice(0, 8).map((entry, index) => (
                    <li key={`${entry.at}-${index}`}>
                      <span>
                        {entry.reason === "RENTAL_COMPLETED"
                          ? t("Completed rental")
                          : entry.reason === "REFERRAL_INVITER"
                            ? t("You invited someone")
                            : entry.reason === "REFERRAL_INVITEE"
                              ? t("You joined with an invite")
                              : entry.reason === "REDEEMED_TO_WALLET"
                                ? t("Turned into wallet balance")
                                : entry.reason}
                      </span>
                      <strong>{entry.points > 0 ? `+${entry.points}` : entry.points}</strong>
                      <span className="muted small">{dateTime(entry.at)}</span>
                    </li>
                  ))}
                </ul>
              ) : (
                <p className="muted small">{t("No points yet. Finish a rental and they appear here.")}</p>
              )}
            </>
          ) : null}
        </section>

      </main>
    </>
  );
}
