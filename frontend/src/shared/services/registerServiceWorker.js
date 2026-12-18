/**
 * Registers the caching worker once, after the page is usable, so it never delays
 * the first paint. A failure (private mode, old browser) is ignored: the site works
 * without it, it just cannot be opened offline.
 */
export function registerServiceWorker() {
  if (typeof window === "undefined" || !("serviceWorker" in navigator)) return;
  window.addEventListener("load", () => {
    navigator.serviceWorker.register("/sw.js").catch(() => {
      /* no offline support in this browser or context */
    });
  });
}
