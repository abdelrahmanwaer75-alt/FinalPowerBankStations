import { useEffect, useRef, useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import "../../../../shared/styles/details.css";
import "../../../../shared/styles/rental.css";
import "../../../../shared/styles/confirmation.css";
import "../../../../shared/styles/workflow.css";
import { api } from "../../../api.js";
import { useApp } from "../../../../shared/context/AppContext.jsx";
import { useI18n } from "../../../../shared/i18n/index.jsx";
import { rentalStationName, returnStationName } from "../../../station/domain/station.js";
import {
  CheckIcon,
  LockIcon,
} from "../../../../shared/components/Icons.jsx";
import ReviewBanner from "../../../../shared/components/ReviewBanner.jsx";
import { currencyLabel, currentLang, formatDateTime } from "../../../../shared/utils/locale.js";

const text = (value) =>
  value == null || value === "" ? "—" : String(value);
const titleStatus = (value) => {
  const words = String(value || "PENDING_REVIEW")
    .replaceAll("_", " ")
    .toLowerCase();
  return words.charAt(0).toUpperCase() + words.slice(1);
};
const money = (value) =>
  Number.isFinite(Number(value))
    ? `${currencyLabel()} ${Number(value).toFixed(2)}`
    : "—";
const rate = (value) =>
  Number.isFinite(Number(value))
    ? `${currencyLabel()} ${Number(value).toFixed(6).replace(/0+$/, "").replace(/\.$/, "")}`
    : "—";
const dateTime = (value) => formatDateTime(value);

function RequireSignIn({ title, message, nextPath }) {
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
          <p>{message}</p>
          <Link
            className="login-required-button"
            to={`/login?next=${encodeURIComponent(nextPath)}`}
          >{t("Sign in")}</Link>
        </section>
      </main>
    </>
  );
}

export function ReturnConfirmationPage() {
  const { t, lang } = useI18n();
  const [searchParams] = useSearchParams();
  const { signedIn } = useApp();

  const [record, setRecord] = useState(null);
  const [empty, setEmpty] = useState(false);
  const [error, setError] = useState("");
  const returnId = Number(searchParams.get("return"));

  useEffect(() => {
    let active = true;
    if (!returnId) {
      setEmpty(true);
      return () => {
        active = false;
      };
    }
    if (!signedIn)
      return () => {
        active = false;
      };
    setEmpty(false);
    (async () => {
      try {
        const returned = await api.returns.get(returnId);
        const rental = await api.rentals.get(
          returned.rentalId,
        );
        if (active) setRecord({ returned, rental });
      } catch (cause) {
        if (!active) return;
        if (cause.status === 404) setEmpty(true);
        else setError(cause.message);
      }
    })();
    return () => {
      active = false;
    };
  }, [signedIn, returnId]);

  if (!signedIn) {
    return (
      <RequireSignIn
        title={t("Sign in to view your receipt")}
        message={t("Sign in to view the return receipt associated with your account.")}
        nextPath={`/return-confirmation${window.location.search}`}
      />
    );
  }

  const ret = record?.returned;
  const rental = record?.rental;
  const start = dateTime(rental?.startTime);
  const end = dateTime(ret?.returnedAt);
  const minutes = Number(
    ret?.durationMinutes ?? rental?.elapsedMinutes ?? 0,
  );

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

        {record && (
          <>
            <section className="done" id="done">
              <div className="check" aria-hidden="true">
                <CheckIcon size={34} />
              </div>
              <span className="pill-green" id="status-pill">
                {t(titleStatus(ret.status))}
              </span>
              <h1>{t("Return complete. Thank you!")}</h1>
              <p className="muted-lg" id="done-line">
                {t("{serial} is back at {station}.", {
                  serial: text(rental.powerBankSerial),
                  station: returnStationName(ret, lang),
                })}
              </p>
            </section>

            <div className="grid-main" id="content">
              <section className="card receipt">
                <div className="receipt-head">
                  <div>
                    <span className="label">{t("Official receipt")}</span>
                    <h2 id="ref">{text(ret.reference)}</h2>
                  </div>
                  <div className="right">
                    <span className="label">{t("Returned at")}</span>
                    <strong id="returned-at">{end}</strong>
                  </div>
                </div>

                <div className="tiles">
                  <div className="tile">
                    <span className="label">{t("Duration")}</span>
                    <strong id="duration">
                      {Math.floor(minutes / 60)
                        ? `${Math.floor(minutes / 60)}${currentLang() === "ar" ? "س " : "h "}`
                        : ""}
                      {minutes % 60}{currentLang() === "ar" ? "د" : "m"}
                    </strong>
                    <small id="duration-range">
                      {start} → {end}
                    </small>
                  </div>
                  <div className="tile">
                    <span className="label">{t("Rate")}</span>
                    <strong id="rate">
                      {rate(rental.hourlyPrice ?? rental.pricePerMinute * 60)}
                    </strong>
                    <small>{t("per hour")}</small>
                  </div>
                  <div className="tile hot">
                    <span className="label">{t("Total charge")}</span>
                    <strong id="total">
                      {money(ret.finalCost)}
                    </strong>
                    <small>{t("Final")}</small>
                  </div>
                </div>

                <div className="rows">
                  {ret.rejectionAmount != null && Number(ret.rejectionAmount) > 0 && (
                    <div className="row" id="rejection-charge">
                      <span>{t("Rejection charge")}</span>
                      <strong>
                        {money(ret.rejectionAmount)}
                        {ret.rejectionReason ? (
                          <small> — {ret.rejectionReason}</small>
                        ) : null}
                      </strong>
                    </div>
                  )}
                  <div className="row">
                    <span>{t("Unit")}</span>
                    <strong id="unit">
                      {text(rental.powerBankSerial)}
                    </strong>
                  </div>
                  <div className="row">
                    <span>{t("Pick-up station")}</span>
                    <strong id="pickup">
                      {rentalStationName(rental, lang)}
                    </strong>
                  </div>
                  <div className="row">
                    <span>{t("Return station")}</span>
                    <strong id="return-station">
                      {returnStationName(ret, lang)}
                    </strong>
                  </div>
                  <div className="row">
                    <span>{t("Photos uploaded")}</span>
                    <strong id="photos">
                      {Array.isArray(ret.images)
                        ? ret.images.length
                        : 0}
                    </strong>
                  </div>
                  <div className="row">
                    <span>{t("Inspection status")}</span>
                    <strong id="inspection">
                      {t(titleStatus(ret.status))}
                    </strong>
                  </div>
                </div>

                <p className="note">{t("The unit is checked by staff before it returns to the pool. Photos are optional evidence of its condition, not an automatic damage claim.")}</p>
              </section>

              <aside className="col-right">
                <section className="card">
                  <h2>{t("Next steps")}</h2>
                  <p className="muted-lg">{t("Find another station or review your rental history.")}</p>
                  <div className="receipt-actions">
                    <Link
                      className="btn-primary"
                      to="/map"
                    >{t("Back to map")}</Link>
                    <Link
                      className="btn-secondary"
                      to="/rentals"
                    >{t("View history")}</Link>
                  </div>
                </section>
              </aside>
            </div>
          </>
        )}

        {empty && (
          <section className="card empty" id="empty">
            <h2>{t("No return to show")}</h2>
            <p>{t("Open your rental history to see completed returns.")}</p>
            <Link
              className="btn-primary"
              to="/rentals"
            >{t("Go to history")}</Link>
          </section>
        )}
      </main>
    </>
  );
}

export function ReturnInspectionPage() {
  const { t, lang } = useI18n();
  const [searchParams] = useSearchParams();
  const { signedIn } = useApp();

  const [record, setRecord] = useState(null);
  const [empty, setEmpty] = useState(false);
  const [error, setError] = useState("");
  const hasRecord = useRef(false);
  const returnId = Number(searchParams.get("return"));

  useEffect(() => {
    let active = true;
    hasRecord.current = false;
    if (!signedIn)
      return () => {
        active = false;
      };
    if (!returnId) {
      setEmpty(true);
      return () => {
        active = false;
      };
    }
    setEmpty(false);
    const load = async () => {
      try {
        const returned = await api.returns.get(returnId);
        if (active) {
          hasRecord.current = true;
          setRecord(returned);
          setError("");
        }
      } catch (cause) {
        if (!active) return;
        if (cause.status === 404) setEmpty(true);
        else if (!hasRecord.current)
          setError(cause.message);
      }
    };
    load();
    const timer = window.setInterval(load, 20000);
    return () => {
      active = false;
      window.clearInterval(timer);
    };
  }, [signedIn, returnId]);

  if (!signedIn) {
    return (
      <RequireSignIn
        title={t("Sign in to see the return review")}
        message={t("Sign in to view the status and details of this return.")}
        nextPath={`/return-inspection${window.location.search}`}
      />
    );
  }

  const outcome =
    record?.status === "AWAITING_PHOTOS"
      ? t("No photo has been added yet, so this return is not in the staff queue. Add a photo of the device to send it for review.")
      : record?.status === "APPROVED"
      ? t("The return was approved. The device can be placed back into available inventory.")
      : record?.status === "REJECTED"
        ? t("This return was rejected. Contact support if you need more information.")
        : record?.status === "REQUIRES_MANUAL_REVIEW"
          ? t("A staff member is reviewing this return manually.")
          : t("Your return is waiting for staff review. This page checks the saved status automatically.");

  const images = Array.isArray(record?.images)
    ? record.images
    : [];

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
            <p className="label">{t("Return inspection")}</p>
            <h1>{t("Return review status")}</h1>
            <p id="subtitle" className="muted-lg">
              {record
                ? t("{reference} · returned at {station}", {
                    reference: text(record.reference),
                    station: returnStationName(record, lang),
                  })
                : t("Loading return…")}
            </p>
          </div>
          {record && <ReviewBanner status={record.status} />}
        </section>

        {record && (
          <div className="workflow-grid" id="content">
            <section className="card">
              <h2>{t("Uploaded photo records")}</h2>
              <p className="muted">{t("Images are deliberately not public URLs. Staff can review the protected files during the manual inspection.")}</p>
              <ul id="photos" className="record-list">
                {images.length ? (
                  images.map((image) => (
                    <li
                      key={image.id || image.originalName}
                    >
                      <span>
                        {text(image.originalName)}
                      </span>
                      <small>
                        {text(image.mimeType)} ·{" "}
                        {Math.ceil(
                          Number(image.fileSize || 0) /
                            1024,
                        )}{" "}
                        KB
                      </small>
                    </li>
                  ))
                ) : (
                  <li>
                    <span>{t("No photos have been submitted yet.")}</span>
                  </li>
                )}
              </ul>
            </section>

            <aside className="card">
              <h2>{t("Review outcome")}</h2>
              <p id="outcome" className="flow-note">
                {outcome}
              </p>
              {record?.status === "AWAITING_PHOTOS" && (
                <p>
                  <Link
                    className="btn-primary"
                    to={`/return-photos?return=${record.id}`}
                  >{t("Add a photo")}</Link>
                </p>
              )}
              <div
                className="actions"
                style={{ marginTop: "16px" }}
              >
                <Link
                  id="receipt"
                  className="btn-primary"
                  to={`/return-confirmation?return=${record.id}`}
                >{t("View return receipt")}</Link>
                <Link
                  className="btn-secondary"
                  to="/rentals"
                >{t("Go to rental history")}</Link>
              </div>
            </aside>
          </div>
        )}

        {empty && (
          <section id="empty" className="card">
            <h2>{t("Return not found")}</h2>
            <p className="muted">
              {t("This page opens from a rental in your history. Pick the rental there and press the return status button.")}
            </p>
            <Link
              className="btn-primary"
              to="/rentals"
            >{t("View rentals")}</Link>
          </section>
        )}
      </main>
    </>
  );
}
