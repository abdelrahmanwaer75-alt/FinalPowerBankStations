import { useI18n } from "../../shared/i18n/index.jsx";
import "../styles/crack-demo.css";

/**
 * The image inspection page is the CSE281 project's own frontend, served as
 * static files from /crack/. Nothing is redesigned here: the page is embedded
 * as it ships in the project, and /crack/shim.js answers its three API calls in
 * the browser (see that file for why).
 */
export default function CrackDemoPage() {
  const { t } = useI18n();
  return (
    <div className="crack-embed">
      <iframe
        src="/crack/index.html"
        title={t("PowerBank image inspection demo")}
        loading="eager"
      />
    </div>
  );
}
