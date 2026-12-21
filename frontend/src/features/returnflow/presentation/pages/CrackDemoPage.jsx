import { useEffect } from "react";
import { useI18n } from "../../../../shared/i18n/index.jsx";

/**
 * The image inspection page is the CSE281 project's own frontend, served as
 * static files from /crack/. This route hands the browser straight over to it
 * so nothing of the site's own design sits around it. /crack/shim.js answers
 * the page's three API calls in the browser (see that file for why).
 */
export default function CrackDemoPage() {
  const { t } = useI18n();
  useEffect(() => {
    window.location.replace("/crack/index.html");
  }, []);
  return (
    <main id="main-content" className="crack-embed">
      <p className="muted">{t("Opening the inspection page…")}</p>
    </main>
  );
}
