import React from "react";
import { createRoot } from "react-dom/client";
import { BrowserRouter } from "react-router-dom";
import App from "./App.jsx";
import { AppProvider } from "./shared/context/AppContext.jsx";
import { LanguageProvider } from "./shared/i18n/index.jsx";
import "./shared/styles/tokens.css";
import "./shared/styles/app.css";
import "./shared/styles/site-shell.css";
import "./shared/styles/rtl.css";
import OfflineBanner from "./shared/components/OfflineBanner.jsx";
import { registerServiceWorker } from "./shared/services/registerServiceWorker.js";
import { applyTheme, currentThemeWorld, readTheme } from "./shared/theme/theme.js";

/**
 * A page left open across a deploy asks for a chunk that no longer exists and the route dies with
 * "Failed to fetch dynamically imported module". One reload picks up the new build; the session
 * flag stops a loop if the reload does not fix it, and the customer sees no technical message.
 */
const CHUNK_RELOAD_FLAG = "pb_chunk_reload";

function recoverFromStaleChunk(event) {
  const message = String(
    (event && (event.reason || event.message)) || "",
  );
  if (
    !/dynamically imported module|Importing a module script failed|Loading chunk/i.test(
      message,
    )
  ) {
    return;
  }
  try {
    if (sessionStorage.getItem(CHUNK_RELOAD_FLAG)) return;
    sessionStorage.setItem(CHUNK_RELOAD_FLAG, "1");
  } catch (error) {
    return;
  }
  if (event && typeof event.preventDefault === "function") event.preventDefault();
  window.location.reload();
}

window.addEventListener("vite:preloadError", recoverFromStaleChunk);
window.addEventListener("error", recoverFromStaleChunk);
window.addEventListener("unhandledrejection", recoverFromStaleChunk);
// A clean load clears the flag, so the next deploy gets its own single reload.
window.setTimeout(() => {
  try {
    sessionStorage.removeItem(CHUNK_RELOAD_FLAG);
  } catch (error) {
    /* storage can be blocked; the flag simply stays for this visit */
  }
}, 10000);

// The theme is on the page before the first paint, so a dark page never flashes white.
applyTheme(readTheme(currentThemeWorld()), currentThemeWorld());

// The worker caches the app shell, the map tiles and the graphs, so the site opens offline.
registerServiceWorker();

createRoot(document.getElementById("root")).render(
  <BrowserRouter>
    <AppProvider>
      <LanguageProvider>
        <OfflineBanner />
        <App />
      </LanguageProvider>
    </AppProvider>
  </BrowserRouter>,
);
