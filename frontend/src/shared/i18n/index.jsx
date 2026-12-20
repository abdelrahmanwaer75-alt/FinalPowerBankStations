import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
} from "react";
import { useLocation } from "react-router-dom";
import { ar } from "./ar.js";

// The site and the console keep their own language: switching one never moves the other.
const STORAGE_KEY = "pb_lang";
const ADMIN_STORAGE_KEY = "pb_lang_admin";

const isAdminWorld = (pathname) =>
  pathname.startsWith("/admin") ||
  import.meta.env.VITE_APP_MODE === "admin";

const LanguageContext = createContext(null);

function readStoredLanguage(key = STORAGE_KEY) {
  try {
    const saved = localStorage.getItem(key);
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

/**
 * Arabic counts in words, not digits: none, one, two, a few (3-10) and many (11+)
 * each need their own form. A key may carry "|zero", "|one", "|two", "|few" and
 * "|many" variants; the right one is chosen from vars.count, and the plain key is
 * the fallback, so a missing variant still reads as a sentence.
 */
function arabicPluralForm(count) {
  const n = Math.abs(Number(count));
  if (!Number.isFinite(n)) return null;
  if (n === 0) return "zero";
  if (n === 1) return "one";
  if (n === 2) return "two";
  const rest = n % 100;
  return rest >= 3 && rest <= 10 ? "few" : "many";
}

function translate(lang, key, vars) {
  let text = key;
  if (lang === "ar") {
    const form =
      vars && vars.count != null ? arabicPluralForm(vars.count) : null;
    if (form && ar[`${key}|${form}`]) text = ar[`${key}|${form}`];
    else if (ar[key]) text = ar[key];
  }
  if (!vars) return text;
  return Object.keys(vars).reduce(
    (acc, name) =>
      acc.split(`{${name}}`).join(String(vars[name])),
    text,
  );
}

/**
 * The language the page is in, for text built outside a component (an API
 * error, for example). Reads the same stored preference the provider does.
 */
export function tStatic(key, vars) {
  let lang = "en";
  try {
    if (localStorage.getItem(STORAGE_KEY) === "ar") lang = "ar";
  } catch (error) {
    /* storage can be blocked; English is the default */
  }
  return translate(lang, key, vars);
}

export function LanguageProvider({ children }) {
  const { pathname } = useLocation();
  const storageKey = isAdminWorld(pathname) ? ADMIN_STORAGE_KEY : STORAGE_KEY;
  const [lang, setLangState] = useState(() => readStoredLanguage(storageKey));

  // Crossing from the site into the console adopts the console's own language.
  const keyRef = useRef(storageKey);
  useEffect(() => {
    if (keyRef.current === storageKey) return;
    keyRef.current = storageKey;
    setLangState(readStoredLanguage(storageKey));
  }, [storageKey]);

  useEffect(() => {
    applyLanguage(lang);
    try {
      localStorage.setItem(storageKey, lang);
    } catch (error) {
      /* storage can be blocked; the language still applies to this visit */
    }
  }, [lang, storageKey]);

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
