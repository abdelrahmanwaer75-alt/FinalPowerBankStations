import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
} from "react";
import { api, onAuthChange } from "../services/api.js";

const AppContext = createContext(null);

/* The site ships one theme: light. The dark palette and its toggle are gone. */
function applyLightTheme() {
  if (typeof document === "undefined") return;
  document.documentElement.dataset.theme = "light";
  const meta = document.querySelector('meta[name="theme-color"]');
  if (meta) meta.setAttribute("content", "#f8f9ff");
}

export function AppProvider({ children }) {
  const [signedIn, setSignedIn] = useState(() =>
    api.hasToken(),
  );
  const theme = "light";
  const setThemeState = () => {};
  const [profile, setProfile] = useState(null);
  const [unreadCount, setUnreadCount] = useState(0);

  useEffect(() => {
    applyThemeToDom(theme);
  }, [theme]);

  useEffect(() => {
    return onAuthChange(() => {
      const next = api.hasToken();
      setSignedIn(next);
      if (!next) {
        setProfile(null);
        setUnreadCount(0);
      }
    });
  }, []);

  const refreshSession = useCallback(async () => {
    if (!api.hasToken()) {
      setProfile(null);
      setUnreadCount(0);
      return;
    }
    try {
      const [me, unread] = await Promise.all([
        api.customer.me().catch(() => null),
        api.notifications
          .count()
          .catch(() => ({ count: 0 })),
      ]);
      if (me) {
        setProfile(me);
        if (me.themePreference) {
          const preferred = String(
            me.themePreference,
          ).toLowerCase();
          if (
            preferred === "dark" ||
            preferred === "light"
          ) {
            setThemeState(preferred);
          }
        }
      }
      setUnreadCount(Number(unread?.count || 0));
    } catch {
      // Handled by api.js 401 listener when unauthorized.
    }
  }, []);

  useEffect(() => {
    if (!signedIn) return undefined;
    refreshSession();
    const timer = window.setInterval(() => {
      api.notifications
        .count()
        .then((res) =>
          setUnreadCount(Number(res?.count || 0)),
        )
        .catch(() => {});
    }, 30000);
    return () => window.clearInterval(timer);
  }, [signedIn, refreshSession]);

  const setTheme = useCallback(
    async (nextTheme, { persistToServer = true } = {}) => {
      const normalized =
        nextTheme === "dark" ? "dark" : "light";
      setThemeState(normalized);
      applyThemeToDom(normalized);
      if (persistToServer && api.hasToken() && profile) {
        try {
          const updated = await api.customer.update({
            fullName: profile.fullName,
            phone: profile.phone || null,
            languagePreference:
              profile.languagePreference || "EN",
            themePreference: normalized.toUpperCase(),
          });
          setProfile(updated);
        } catch {
          // Local preference remains applied even if server sync fails.
        }
      }
    },
    [profile],
  );

  const toggleTheme = useCallback(() => {
    setTheme(theme === "dark" ? "light" : "dark");
  }, [theme, setTheme]);

  const logout = useCallback(async () => {
    try {
      await api.auth.logout();
    } catch {
      // Proceed to clear local token even if server session is already gone.
    }
    api.setToken(null);
    setProfile(null);
    setUnreadCount(0);
  }, []);

  const value = useMemo(
    () => ({
      signedIn,
      profile,
      setProfile,
      unreadCount,
      setUnreadCount,
      theme,
      setTheme,
      toggleTheme,
      refreshSession,
      logout,
    }),
    [
      signedIn,
      profile,
      unreadCount,
      theme,
      setTheme,
      toggleTheme,
      refreshSession,
      logout,
    ],
  );

  return (
    <AppContext.Provider value={value}>
      {children}
    </AppContext.Provider>
  );
}

export function useApp() {
  const ctx = useContext(AppContext);
  if (!ctx)
    throw new Error(
      "useApp must be used inside AppProvider",
    );
  return ctx;
}
