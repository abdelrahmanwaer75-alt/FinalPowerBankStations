import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
} from "react";
import { ar } from "./ar.js";

const STORAGE_KEY = "pb_lang";

const LanguageContext = createContext(null);

function readStoredLanguage() {
  try {
    const saved = localStorage.getItem(STORAGE_KEY);
    if (saved === "ar" || saved === "en") return saved;
  } catch (error) {
    /* storage can be blocked; English is the default */
  }
  return "en";
}

function applyLanguage(lang) {
  const root = document.documentElement;
  root.lang = lang;
  root.dir = lang === "ar" ? "rtl" : "ltr";
  root.dataset.lang = lang;
}

function translate(lang, key, vars) {
  const text = (lang === "ar" && ar[key]) || key;
  if (!vars) return text;
  return Object.keys(vars).reduce(
    (acc, name) =>
      acc.split(`{${name}}`).join(String(vars[name])),
    text,
  );
}

export function LanguageProvider({ children }) {
  const [lang, setLangState] = useState(readStoredLanguage);

  useEffect(() => {
    applyLanguage(lang);
    try {
      localStorage.setItem(STORAGE_KEY, lang);
    } catch (error) {
      /* storage can be blocked; the language still applies to this visit */
    }
  }, [lang]);

  const setLang = useCallback((next) => {
    setLangState(next === "ar" ? "ar" : "en");
  }, []);

  const toggleLang = useCallback(() => {
    setLangState((previous) => (previous === "ar" ? "en" : "ar"));
  }, []);

  const t = useCallback(
    (key, vars) => translate(lang, key, vars),
    [lang],
  );

  const value = useMemo(
    () => ({
      lang,
      dir: lang === "ar" ? "rtl" : "ltr",
      isArabic: lang === "ar",
      setLang,
      toggleLang,
      t,
    }),
    [lang, setLang, toggleLang, t],
  );

  return (
    <LanguageContext.Provider value={value}>
      {children}
    </LanguageContext.Provider>
  );
}

export function useI18n() {
  const context = useContext(LanguageContext);
  if (context) return context;
  return {
    lang: "en",
    dir: "ltr",
    isArabic: false,
    setLang: () => {},
    toggleLang: () => {},
    t: (key, vars) => translate("en", key, vars),
  };
}
