import { useState } from "react";
import { Link } from "react-router-dom";
import { useI18n } from "../../shared/i18n/index.jsx";
import "../styles/details.css";

/**
 * A demonstration of what paying inside the site would look like. It is deliberately not a
 * payment: no card field accepts a real number, nothing is sent anywhere, and the page says in
 * plain words, twice, that no money moves.
 */
export default function DemoPaymentPage() {
  const { t } = useI18n();
  const [shown, setShown] = useState(false);

  return (
    <>
      <a className="skip-link" href="#main-content">{t("Skip to main content")}</a>
      <main id="main-content" className="details-main">
        <section className="card demo-payment">
          <p className="demo-payment__flag">{t("Demo page — no real payment")}</p>
          <h1>{t("Paying inside the site (demonstration)")}</h1>
          <p className="muted-lg">
            {t("This screen shows how a payment step would look. It is not connected to any payment provider, it does not take card details, and no money is charged.")}
          </p>

          <div className="demo-payment__card" aria-hidden="true">
            <span className="demo-payment__watermark">DEMO</span>
            <div className="demo-payment__row">
              <span>{t("Card number")}</span>
              <strong>•••• •••• •••• 4242</strong>
            </div>
            <div className="demo-payment__row">
              <span>{t("Expiry")}</span>
              <strong>••/••</strong>
            </div>
            <div className="demo-payment__row">
              <span>{t("Amount")}</span>
              <strong>{t("Not charged")}</strong>
            </div>
          </div>

          <div className="demo-payment__actions">
            <button
              type="button"
              className="btn-primary"
              onClick={() => setShown(true)}
            >
              {t("Show what would happen next")}
            </button>
            <Link className="btn-secondary" to="/pages/customer/dashboard.html">
              {t("Back to your account")}
            </Link>
          </div>

          {shown ? (
            <div className="data-banner is-info" role="status">
              {t("Nothing was submitted. In a real integration this is where the provider would confirm the payment, and the rental would start.")}
            </div>
          ) : null}

          <p className="muted small">
            {t("Real payment is not enabled. Rentals are paid at the station for now.")}
          </p>
        </section>
      </main>
    </>
  );
}
