import { useEffect, useRef, useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import "../styles/details.css";
import "../styles/rental.css";
import "../styles/confirmation.css";
import "../styles/workflow.css";
import { api } from "../../shared/services/api.js";
import { useApp } from "../../shared/context/AppContext.jsx";
import {
  CheckIcon,
  LockIcon,
} from "../../shared/components/Icons.jsx";

const text = (value) =>
  value == null || value === "" ? "—" : String(value);
const titleStatus = (value) =>
  String(value || "PENDING_REVIEW")
    .replaceAll("_", " ")
    .toLowerCase();
const money = (value) =>
  Number.isFinite(Number(value))
    ? `EGP ${Number(value).toFixed(2)}`
    : "—";
const rate = (value) =>
  Number.isFinite(Number(value))
    ? `EGP ${Number(value).toFixed(6).replace(/0+$/, "").replace(/\.$/, "")}`
    : "—";
const dateTime = (value) =>
  value ? new Date(value).toLocaleString() : "—";

function RequireSignIn({ title, message, nextPath }) {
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
          <h1>{title}</h1>
          <p>{message}</p>
          <Link
            className="login-required-button"
            to={`/pages/customer/login.html?next=${encodeURIComponent(nextPath)}`}
          >
            Sign in
          </Link>
        </section>
      </main>
    </>
  );
}

export function ReturnConfirmationPage() {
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
        title="Sign in to view your receipt"
        message="Sign in to view the return receipt associated with your account."
        nextPath={`/pages/customer/return-confirmation.html${window.location.search}`}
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
      <a className="skip-link" href="#main-content">
        Skip to main content
      </a>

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
                {titleStatus(ret.status)}
              </span>
              <h1>Return complete. Thank you!</h1>
              <p className="muted-lg" id="done-line">
                {text(rental.powerBankSerial)} is back at{" "}
                {text(ret.returnStationName)}.
              </p>
            </section>

            <div className="grid-main" id="content">
              <section className="card receipt">
                <div className="receipt-head">
                  <div>
                    <span className="label">
                      Official receipt
                    </span>
                    <h2 id="ref">{text(ret.reference)}</h2>
                  </div>
                  <div className="right">
                    <span className="label">
                      Returned at
                    </span>
                    <strong id="returned-at">{end}</strong>
                  </div>
                </div>

                <div className="tiles">
                  <div className="tile">
                    <span className="label">Duration</span>
                    <strong id="duration">
                      {Math.floor(minutes / 60)
                        ? `${Math.floor(minutes / 60)}h `
                        : ""}
                      {minutes % 60}m
                    </strong>
                    <small id="duration-range">
                      {start} → {end}
                    </small>
                  </div>
                  <div className="tile">
                    <span className="label">Rate</span>
                    <strong id="rate">
                      {rate(rental.pricePerMinute)}
                    </strong>
                    <small>per minute</small>
                  </div>
                  <div className="tile hot">
                    <span className="label">
                      Total charge
                    </span>
                    <strong id="total">
                      {money(ret.finalCost)}
                    </strong>
                    <small>Final</small>
                  </div>
                </div>

                <div className="rows">
                  <div className="row">
                    <span>Unit</span>
                    <strong id="unit">
                      {text(rental.powerBankSerial)}
                    </strong>
                  </div>
                  <div className="row">
                    <span>Pick-up station</span>
                    <strong id="pickup">
                      {text(rental.pickupStationName)}
                    </strong>
                  </div>
                  <div className="row">
                    <span>Return station</span>
                    <strong id="return-station">
                      {text(ret.returnStationName)}
                    </strong>
                  </div>
                  <div className="row">
                    <span>Photos uploaded</span>
                    <strong id="photos">
                      {Array.isArray(ret.images)
                        ? ret.images.length
                        : 0}
                    </strong>
                  </div>
                  <div className="row">
                    <span>Inspection status</span>
                    <strong id="inspection">
                      {titleStatus(ret.status)}
                    </strong>
                  </div>
                </div>

                <p className="note">
                  The unit is checked by staff before it
                  returns to the pool. Photos are optional
                  evidence of its condition, not an
                  automatic damage claim.
                </p>
              </section>

              <aside className="col-right">
                <section className="card">
                  <h2>Next steps</h2>
                  <p className="muted-lg">
                    Find another station or review your
                    rental history.
                  </p>
                  <div className="receipt-actions">
                    <Link
                      className="btn-primary"
                      to="/pages/customer/map.html"
                    >
                      Back to map
                    </Link>
                    <Link
                      className="btn-secondary"
                      to="/pages/customer/rentals.html"
                    >
                      View history
                    </Link>
                  </div>
                </section>
              </aside>
            </div>
          </>
        )}

        {empty && (
          <section className="card empty" id="empty">
            <h2>No return to show</h2>
            <p>
              Open your rental history to see completed
              returns.
            </p>
            <Link
              className="btn-primary"
              to="/pages/customer/rentals.html"
            >
              Go to history
            </Link>
          </section>
        )}
      </main>
    </>
  );
}

export function ReturnInspectionPage() {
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
        title="Sign in to see the return review"
        message="Sign in to view the status and details of this return."
        nextPath={`/pages/customer/return-inspection.html${window.location.search}`}
      />
    );
  }

  const outcome =
    record?.status === "APPROVED"
      ? "The return was approved. The device can be placed back into available inventory."
      : record?.status === "REJECTED"
        ? "This return was rejected. Contact support if you need more information."
        : record?.status === "REQUIRES_MANUAL_REVIEW"
          ? "A staff member is reviewing this return manually."
          : "Your return is waiting for staff review. This page checks the saved status automatically.";

  const images = Array.isArray(record?.images)
    ? record.images
    : [];

  return (
    <>
      <a className="skip-link" href="#main-content">
        Skip to main content
      </a>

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
            <p className="label">Return inspection</p>
            <h1>Return review status</h1>
            <p id="subtitle" className="muted-lg">
              {record
                ? `${text(record.reference)} · returned at ${text(record.returnStationName)}`
                : "Loading return…"}
            </p>
          </div>
          {record && (
            <span
              id="status"
              className={`review-status ${String(record.status).toLowerCase()}`}
            >
              {titleStatus(record.status)}
            </span>
          )}
        </section>

        {record && (
          <div className="workflow-grid" id="content">
            <section className="card">
              <h2>Uploaded photo records</h2>
              <p className="muted">
                Images are deliberately not public URLs.
                Staff can review the protected files during
                the manual inspection.
              </p>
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
                    <span>
                      No photos have been submitted yet.
                    </span>
                  </li>
                )}
              </ul>
            </section>

            <aside className="card">
              <h2>Review outcome</h2>
              <p id="outcome" className="flow-note">
                {outcome}
              </p>
              <div
                className="actions"
                style={{ marginTop: "16px" }}
              >
                <Link
                  id="receipt"
                  className="btn-primary"
                  to={`/pages/customer/return-confirmation.html?return=${record.id}`}
                >
                  View return receipt
                </Link>
                <Link
                  className="btn-secondary"
                  to="/pages/customer/rentals.html"
                >
                  Go to rental history
                </Link>
              </div>
            </aside>
          </div>
        )}

        {empty && (
          <section id="empty" className="card">
            <h2>Return not found</h2>
            <Link
              className="btn-primary"
              to="/pages/customer/rentals.html"
            >
              View rentals
            </Link>
          </section>
        )}
      </main>
    </>
  );
}
