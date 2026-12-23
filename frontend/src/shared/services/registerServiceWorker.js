/**
 * Registers the caching worker once, after the page is usable, so it never delays
 * the first paint. A failure (private mode, old browser) is ignored: the site works
 * without it, it just cannot be opened offline.
 *
 * A new build is picked up without interrupting anyone: the worker is checked for updates
 * when the page becomes visible again, and the fresh files are used from the next page the
 * customer opens. Nobody is reloaded in the middle of a rental or a form.
 */
const UPDATE_CHECK_MS = 5 * 60 * 1000;

export function registerServiceWorker() {
  if (typeof window === "undefined" || !("serviceWorker" in navigator)) return;

  window.addEventListener("load", () => {
    navigator.serviceWorker
      .register("/sw.js", { updateViaCache: "none" })
      .then((registration) => {
        let lastCheck = Date.now();
        const checkForUpdate = () => {
          if (Date.now() - lastCheck < UPDATE_CHECK_MS) return;
          lastCheck = Date.now();
          registration.update().catch(() => {
            /* offline, or the worker file is unreachable for now */
          });
        };
        document.addEventListener("visibilitychange", () => {
          if (document.visibilityState === "visible") checkForUpdate();
        });
      })
      .catch(() => {
        /* no offline support in this browser or context */
      });
  });
}
