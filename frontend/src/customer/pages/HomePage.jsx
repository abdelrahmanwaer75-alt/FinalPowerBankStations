import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import "../styles/home.css";
import { api } from "../../shared/services/api.js";
import { useApp } from "../../shared/context/AppContext.jsx";
import { useI18n } from "../../shared/i18n/index.jsx";
import {
  ArrowRightIcon,
  BatteryIcon,
  BoltIcon,
  MapPinIcon,
  ReturnIcon,
} from "../../shared/components/Icons.jsx";

export default function HomePage() {
  const { signedIn } = useApp();
  const { t } = useI18n();
  const [summary, setSummary] = useState({
    stations: "—",
    available: "—",
    rate: "",
    status: "Connecting to the station network…",
  });

  useEffect(() => {
    const controller = new AbortController();
    async function load() {
      try {
        const [stations, pricing] = await Promise.all([
          api.stations.list({ signal: controller.signal }),
          api.pricing.active({ signal: controller.signal }).catch(() => null),
        ]);
        if (!Array.isArray(stations))
          throw new Error("Invalid station response");
        if (controller.signal.aborted) return;
        const available = stations.reduce(
          (sum, station) =>
            sum +
            Number(
              station.availableCount ??
                station.available ??
                0,
            ),
          0,
        );
        const rate = Number(pricing?.pricePerMinute);
        const displayRate = Number.isFinite(rate)
          ? rate
              .toFixed(6)
              .replace(/0+$/, "")
              .replace(/\.$/, "")
          : "";
        setSummary({
          stations: String(stations.length),
          available: String(available),
          rate: displayRate,
          status: stations.length
            ? "Live station availability from the network"
            : "No active stations are listed right now",
        });
      } catch (error) {
        if (
          controller.signal.aborted ||
          error?.name === "AbortError"
        )
          return;
        setSummary({
          stations: "—",
          available: "—",
          rate: "",
          status:
            "Station data is unavailable. Open the map to retry when the service is online.",
        });
      }
    }
    load();
    return () => controller.abort();
  }, []);

  return (
    <>
      <a className="skip-link" href="#main-content">
        {t("Skip to main content")}
      </a>

      <main id="main-content" className="home-main">
        <section
          className="home-hero"
          aria-labelledby="home-title"
        >
          <div className="home-hero-copy">
            <span className="home-status-pill">
              <span
                className="home-live-dot"
                aria-hidden="true"
              />
              {t("Network across Cairo, Giza & Alexandria")}
            </span>

            <h1 id="home-title">
              {t("A little more power. A lot more freedom.")}
            </h1>

            <p className="home-lead">
              {t(
                "Find a nearby station, reserve a PowerBank in seconds, and return it to any active station when you’re done.",
              )}
            </p>

            <div className="home-actions">
              <Link
                className="home-button home-button-primary"
                to="/pages/customer/map.html"
              >
                <span>{t("Find a station")}</span>
                <ArrowRightIcon size={16} />
              </Link>

              <Link
                id="home-account-action"
                className="home-button home-button-secondary"
                to={
                  signedIn
                    ? "/pages/customer/map.html"
                    : "/pages/customer/register.html"
                }
              >
                {signedIn
                  ? t("Open my dashboard")
                  : t("Create an account")}
              </Link>

              <a
                className="home-button home-button-secondary"
                href="/crack-demo"
                target="_blank"
                rel="noopener noreferrer"
              >
                {t("Try the image inspection demo")}
              </a>
            </div>

            {!signedIn && (
              <p className="home-signin-note">
                {t("Already have an account?")}
                <Link to="/pages/customer/login.html">
                  {t("Log in")}
                </Link>
              </p>
            )}
          </div>

          <div
            className="home-hero-art"
            aria-label={t("PowerBank charging station overview")}
          >
            <picture>
              <source
                type="image/webp"
                srcSet="/images/home-hero-480.webp 480w, /images/home-hero-960.webp 960w, /images/home-hero-1536.webp 1536w"
                sizes="(max-width: 900px) 100vw, 45vw"
              />
              <img
                className="home-hero-image"
                src="/images/home-hero.png"
                alt={t(
                  "A smartphone and PowerBank surrounded by charging indicator lights",
                )}
                width="1536"
                height="1024"
                decoding="async"
                fetchPriority="high"
              />
            </picture>
            <div
              className="home-art-overlay"
              aria-hidden="true"
            />

            <div className="home-floating-card home-card-top">
              <span
                className="home-card-icon"
                aria-hidden="true"
              >
                <MapPinIcon size={20} />
              </span>
              <div>
                <strong id="home-stations">
                  {summary.stations}
                </strong>
                <small>{t("Stations in network")}</small>
              </div>
            </div>

            <div className="home-floating-card home-card-bottom">
              <span
                className="home-card-icon green"
                aria-hidden="true"
              >
                <BatteryIcon size={20} />
              </span>
              <div>
                <strong id="home-available">
                  {summary.available}
                </strong>
                <small>{t("Available to rent")}</small>
              </div>
            </div>
          </div>
        </section>

        <section
          className="home-live-band"
          aria-label={t("Live pricing and hold terms")}
        >
          <div className="home-live-info">
            <p
              id="home-status"
              role="status"
              aria-live="polite"
            >
              {t(summary.status)}
            </p>
            <div className="home-network-stats">
              <div>
                <strong id="home-price">
                  {summary.rate
                    ? t("EGP {rate} / min", {
                        rate: summary.rate,
                      })
                    : t("Check map")}
                </strong>
                <small>{t("Per-minute rate")}</small>
              </div>
              <div>
                <strong>{t("15 min")}</strong>
                <small>{t("Standard hold")}</small>
              </div>
              <div>
                <strong>{t("Any station")}</strong>
                <small>{t("Flexible return network")}</small>
              </div>
            </div>
          </div>
        </section>

        <section className="home-how" id="how-it-works">
          <div className="home-section-heading">
            <h2>{t("Charge in three simple steps")}</h2>
            <p>
              {t(
                "Everything you need is in one place, from finding a nearby bay to checking your return receipt.",
              )}
            </p>
          </div>

          <div className="home-steps">
            <article className="home-step">
              <span
                className="home-step-icon"
                aria-hidden="true"
              >
                <MapPinIcon size={22} />
              </span>
              <h3>{t("Find a station")}</h3>
              <p>
                {t(
                  "Browse nearby stations on the live map and check unit and return bay availability before you go.",
                )}
              </p>
            </article>

            <article className="home-step">
              <span
                className="home-step-icon"
                aria-hidden="true"
              >
                <BoltIcon size={22} />
              </span>
              <h3>{t("Reserve and rent")}</h3>
              <p>
                {t(
                  "Hold an available PowerBank for 5 to 120 minutes, then start your session when you pick it up.",
                )}
              </p>
            </article>

            <article className="home-step">
              <span
                className="home-step-icon"
                aria-hidden="true"
              >
                <ReturnIcon size={22} />
              </span>
              <h3>{t("Return anywhere")}</h3>
              <p>
                {t(
                  "Dock your PowerBank at any active station with an open slot, add photos, and follow the inspection status.",
                )}
              </p>
            </article>
          </div>
        </section>

        <section className="home-bottom-cta">
          <div>
            <h2>{t("Keep your day moving.")}</h2>
            <p>
              {t(
                "View real-time availability and walking or driving routes to the closest station.",
              )}
            </p>
          </div>
          <Link
            className="home-button home-button-primary"
            to="/pages/customer/map.html"
          >
            <span>{t("Explore the map")}</span>
            <ArrowRightIcon size={16} />
          </Link>
        </section>
      </main>

      <footer className="home-footer">
        <Link
          className="home-footer-brand"
          to="/pages/customer/index.html"
        >
          <span
            className="home-footer-mark"
            aria-hidden="true"
          >
            <BoltIcon size={15} />
          </span>
          <span translate="no">PowerBank Stations</span>
        </Link>
        <div className="home-footer-links">
          <Link to="/pages/customer/map.html">
            {t("Find a station")}
          </Link>
          <Link to="/pages/customer/rentals.html">
            {t("Rental history")}
          </Link>
        </div>
      </footer>
    </>
  );
}
