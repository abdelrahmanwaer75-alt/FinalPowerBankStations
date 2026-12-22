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
