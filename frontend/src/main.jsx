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

createRoot(document.getElementById("root")).render(
  <BrowserRouter>
    <AppProvider>
      <LanguageProvider>
        <App />
      </LanguageProvider>
    </AppProvider>
  </BrowserRouter>,
);
