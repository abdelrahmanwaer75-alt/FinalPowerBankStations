import { useEffect, useMemo, useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import QRCode from "qrcode";
import "../../../../shared/styles/details.css";
import "../../../../shared/styles/print-label.css";
import { api } from "../../../api.js";
import { useApp } from "../../../../shared/context/AppContext.jsx";
import { useI18n } from "../../../../shared/i18n/index.jsx";
import { stationText } from "../../domain/station.js";
import { BoltIcon, MapPinIcon } from "../../../../shared/components/Icons.jsx";

/**
 * Landing page for the QR label printed on a PowerBank.
 *
 * The label carries the unit serial and the station it belongs to
 * (?u=PB-...&s=<stationId>). Scanning it opens this page, which shows the
 * unit, its station, and the one action that makes sense right now: sign in,
 * reserve at that station, or start the return of an active rental.
 * Adding &label=1 turns the page into a printable label with the QR itself.
 */
export default function ScanPage() {
  const [searchParams] = useSearchParams();
  const { signedIn } = useApp();
  const { t, lang } = useI18n();
  const serial = (searchParams.get("u") || "").trim();
  const stationId = Number(searchParams.get("s") || 0);
  const labelMode = searchParams.get("label") === "1";
  const [station, setStation] = useState(null);
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(Boolean(stationId));
  const [qr, setQr] = useState("");
  const [active, setActive] = useState(null);

  const selfUrl = useMemo(() => {
    if (typeof window === "undefined") return "";
    const url = new URL(window.location.href);
    url.searchParams.delete("label");
    return url.toString();
  }, []);

  useEffect(() => {
    let cancelled = false;
    if (!stationId) {
      setLoading(false);
      return () => {};
    }
    setLoading(true);
    api.stations
      .get(stationId)
      .then((data) => {
        if (!cancelled) setStation(data);
      })
      .catch(() => {
        if (!cancelled) setError(t("Station not found"));
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [stationId, t]);

  useEffect(() => {
    let cancelled = false;
    if (!signedIn) {
      setActive(null);
      return () => {};
    }
    api.rentals
      .active()
      .then((rows) => {
        if (cancelled) return;
        const list = Array.isArray(rows) ? rows : rows?.content || [];
        setActive(list[0] || null);
      })
      .catch(() => {});
    return () => {
      cancelled = true;
    };
  }, [signedIn]);

  useEffect(() => {
    let cancelled = false;
    if (!selfUrl) return () => {};
    QRCode.toDataURL(selfUrl, { margin: 1, width: 320 })
      .then((dataUrl) => {
        if (!cancelled) setQr(dataUrl);
      })
      .catch(() => {});
    return () => {
      cancelled = true;
    };
  }, [selfUrl]);

  const signInHref = `/login?next=${encodeURIComponent(
    `${window.location.pathname}${window.location.search}`,
  )}`;

  return (
    <main id="main-content" className="details-main">
      <section className="card">
        <div className="auth-icon" aria-hidden="true">
          <BoltIcon size={22} />
        </div>
        <h1>{t("Scan a PowerBank")}</h1>

        {!serial && !stationId ? (
          <p className="muted-lg">
            {t(
              "This page opens from the QR label on a PowerBank. Scan the label again, or find a station on the map.",
            )}
          </p>
        ) : null}

        {serial ? (
          <p className="muted">
            {t("Unit serial: {serial}", { serial })}
          </p>
        ) : null}

        {loading ? <p className="muted">{t("Loading station…")}</p> : null}
        {error ? (
          <div className="data-banner is-error" role="alert">
            {error}
          </div>
        ) : null}

        {station ? (
          <>
            <h2>{stationText(station, lang).name}</h2>
            <p className="muted">
              {[stationText(station, lang).address, stationText(station, lang).city]
                .filter(Boolean)
                .join(" · ")}
            </p>
            <p className="muted">
              {t(
                "{available} of {total} units available · {slots} return slots free",
                {
                  available: station.availableCount ?? 0,
                  total: station.totalCapacity ?? 0,
                  slots: station.returnSlotsLeft ?? 0,
                },
              )}
            </p>
          </>
        ) : null}

        <div className="home-actions">
          {!signedIn ? (
            <Link
              className="home-button home-button-primary"
              to={signInHref}
            >
              <span>{t("Sign in to continue")}</span>
            </Link>
          ) : active ? (
            <Link
              className="home-button home-button-primary"
              to="/return"
            >
              <span>{t("Return my PowerBank")}</span>
            </Link>
          ) : station ? (
            <Link
              className="home-button home-button-primary"
              to={`/station?id=${station.id}`}
            >
              <span>{t("Reserve a PowerBank here")}</span>
            </Link>
          ) : null}

          <Link
            className="home-button home-button-secondary"
            to="/map"
          >
            <MapPinIcon size={16} />
            <span>{t("Open the map")}</span>
          </Link>

          {station ? (
            <Link
              className="home-button home-button-secondary"
              to={`/report-crack?station=${station.id}`}
            >
              <span>{t("Report damage")}</span>
            </Link>
          ) : null}
        </div>

        {active ? (
          <p className="muted">
            {t("You have a PowerBank out. Return it at this station.")}
          </p>
        ) : null}
      </section>

      {qr ? (
        <section className="card" id="scan-label">
          <h2>{t("Label for this unit")}</h2>
          <p className="muted">
            {t(
              "Print this and stick it on the PowerBank. Scanning it opens this page.",
            )}
          </p>
          <img
            src={qr}
            alt={t("QR code for this PowerBank")}
            width="240"
            height="240"
            style={{
              background: "#fff",
              borderRadius: 12,
              padding: 8,
            }}
          />
          <div className="home-actions">
            <button
              type="button"
              className="home-button home-button-secondary"
              onClick={() => window.print()}
            >
              <span>{t("Print label")}</span>
            </button>
          </div>
          {!labelMode && serial ? (
            <p className="muted">
              <a
                href={`${selfUrl}${selfUrl.includes("?") ? "&" : "?"}label=1`}
              >
                {t("Open the printable label view")}
              </a>
            </p>
          ) : null}
        </section>
      ) : null}
    </main>
  );
}
