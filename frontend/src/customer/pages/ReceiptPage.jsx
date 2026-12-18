import { useEffect, useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import "../styles/details.css";
import "../styles/receipt.css";
import { api } from "../../shared/services/api.js";
import { useApp } from "../../shared/context/AppContext.jsx";
import { useI18n } from "../../shared/i18n/index.jsx";
import { rentalStationName } from "../../shared/utils/station.js";
import { BoltIcon } from "../../shared/components/Icons.jsx";
import { formatDateTime } from "../../shared/utils/locale.js";

const money = (value, lang) =>
  new Intl.NumberFormat(lang === "ar" ? "ar-EG-u-nu-latn" : "en-EG", {
    style: "currency",
    currency: "EGP",
    maximumFractionDigits: 2,
  }).format(Number(value || 0));

const rate = (value) => {
  const number = Number(value || 0);
  return Number.isFinite(number)
    ? String(Number(number.toFixed(2)))
    : "0";
};

function stamp(value, lang) {
  if (!value) return "—";
  const date = new Date(value);
  return formatDateTime(value);
}

/**
 * Printable receipt for one rental. "Save as PDF" uses the browser's own
 * print dialog (print to PDF), so no server work and no extra download.
 */
export default function ReceiptPage() {
  const [searchParams] = useSearchParams();
  const { signedIn } = useApp();
  const { t, lang } = useI18n();
  const rentalId = Number(searchParams.get("rental") || 0);
  const [rental, setRental] = useState(null);
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(Boolean(rentalId));

  useEffect(() => {
    let cancelled = false;
    if (!signedIn || !rentalId) {
      setLoading(false);
      return () => {};
    }
    setLoading(true);
    api.rentals
      .get(rentalId)
      .then((data) => {
        if (!cancelled) setRental(data);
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
  }, [rentalId, signedIn]);

  if (!signedIn) {
    return (
      <main id="main-content" className="details-main">
        <section className="card" role="status">
          <h1>{t("Sign in to view your receipt")}</h1>
          <p className="muted">
            {t("The receipt is available after you sign in.")}
          </p>
          <Link
            className="btn-primary"
            to={`/pages/customer/login.html?next=${encodeURIComponent(
              `/pages/customer/receipt.html?rental=${rentalId}`,
            )}`}
          >
            {t("Sign in")}
          </Link>
        </section>
      </main>
    );
  }

  return (
    <main id="main-content" className="details-main receipt-main">
      <section className="card receipt-sheet">
        <header className="receipt-head">
          <span className="receipt-mark" aria-hidden="true">
            <BoltIcon size={20} />
          </span>
          <div className="receipt-head-text">
            <span className="receipt-brand" translate="no">
              PowerBank Stations
            </span>
            <h1 className="receipt-title">{t("Rental receipt")}</h1>
            <p className="muted receipt-sub">
              {t("Official rental receipt")}
            </p>
          </div>
          {rental && (
            <span className="receipt-ref" translate="no">
              {rental.reference || rental.id}
            </span>
          )}
        </header>

        {loading ? <p className="muted">{t("Loading receipt…")}</p> : null}
        {error ? (
          <div className="data-banner is-error" role="alert">
            {error}
          </div>
        ) : null}

        {rental ? (
          <>
            <dl className="receipt-grid">
              <div>
                <dt>{t("Reference")}</dt>
                <dd translate="no">{rental.reference || rental.id}</dd>
              </div>
              <div>
                <dt>{t("Status")}</dt>
                <dd>{t(rental.status || "—")}</dd>
              </div>
              <div>
                <dt>{t("Pick-up station")}</dt>
                <dd>{rentalStationName(rental, lang) || "—"}</dd>
              </div>
              <div>
                <dt>{t("PowerBank")}</dt>
                <dd translate="no">{rental.powerBankSerial || "—"}</dd>
              </div>
              <div>
                <dt>{t("Started")}</dt>
                <dd>{stamp(rental.startTime, lang)}</dd>
              </div>
              <div>
                <dt>{t("Returned at")}</dt>
                <dd>{stamp(rental.endTime, lang)}</dd>
              </div>
              <div>
                <dt>{t("Duration")}</dt>
                <dd>
                  {t("{minutes} min", {
                    minutes: rental.elapsedMinutes ?? 0,
                  })}
                </dd>
              </div>
              <div>
                <dt>{t("Rate")}</dt>
                <dd>
                  {t("EGP {rate} / min", {
                    rate: rate(rental.pricePerMinute),
                  })}
                </dd>
              </div>
            </dl>

            {(Number(rental.reservationFee) > 0 || Number(rental.lateFee) > 0) && (
              <dl className="receipt-grid" id="fee-breakdown">
                <div>
                  <dt>{t("Rental charge")}</dt>
                  <dd>{money(rental.rentalCost ?? rental.cost, lang)}</dd>
                </div>
                <div>
                  <dt>{t("Reservation fee")}</dt>
                  <dd>{money(rental.reservationFee || 0, lang)}</dd>
                </div>
                <div>
                  <dt>{t("Late fee")}</dt>
                  <dd>{money(rental.lateFee || 0, lang)}</dd>
                </div>
              </dl>
            )}

            <div className="receipt-total">
              <span>{rental.costIsFinal ? t("Total") : t("Cost so far")}</span>
              <strong>{money(rental.cost, lang)}</strong>
            </div>

            <p className="muted receipt-note">
              {rental.costIsFinal
                ? t("This rental is closed and the total above is final.")
                : t("The rental is still running, so the total above is not final yet.")}
            </p>
          </>
        ) : null}

        {rental ? (
          <footer className="receipt-foot">
            <strong>{t("Thank you for riding with PowerBank Stations.")}</strong>
            <small>{t("Keep this receipt for your records.")}</small>
          </footer>
        ) : null}

        <div className="receipt-actions">
          <button
            type="button"
            className="btn-primary"
            onClick={() => window.print()}
            disabled={!rental}
          >
            {t("Save as PDF")}
          </button>
          <Link className="btn-secondary" to="/pages/customer/payment.html">
            {t("How payment works (demo page)")}
          </Link>
          <Link className="btn-secondary" to="/pages/customer/rentals.html">
            {t("Back to rental history")}
          </Link>
        </div>
      </section>
    </main>
  );
}
