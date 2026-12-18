import { useEffect, useState } from "react";
import { useI18n } from "../i18n/index.jsx";

/**
 * Says plainly when the connection is gone, instead of leaving the reader to wonder
 * why the station list stopped updating.
 */
export default function OfflineBanner() {
  const { t } = useI18n();
  const [offline, setOffline] = useState(
    typeof navigator !== "undefined" ? !navigator.onLine : false,
  );

  useEffect(() => {
    const goOffline = () => setOffline(true);
    const goOnline = () => setOffline(false);
    window.addEventListener("offline", goOffline);
    window.addEventListener("online", goOnline);
    return () => {
      window.removeEventListener("offline", goOffline);
      window.removeEventListener("online", goOnline);
    };
  }, []);

  if (!offline) return null;

  return (
    <div className="offline-banner" role="status">
      {t("You are offline. Pages and the map you opened before still work; live station data will not update.")}
    </div>
  );
}
