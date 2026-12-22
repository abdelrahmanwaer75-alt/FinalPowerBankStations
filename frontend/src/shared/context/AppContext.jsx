import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
} from "react";
import { api } from "../../features/api.js";
import { onAuthChange } from "../http/client.js";
import { forgetAvatars } from "../components/Avatar.jsx";

const AppContext = createContext(null);

/* The theme is the person's choice and lives in shared/theme; this only keeps the browser
   chrome colour in step with it, so a dark page does not sit under a white bar. */
function applyThemeToDom() {
  if (typeof document === "undefined") return;
  const meta = document.querySelector('meta[name="theme-color"]');
  if (!meta) return;
  const dark = document.documentElement.dataset.theme === "dark";
  meta.setAttribute("content", dark ? "#0b1018" : "#f8f9ff");
}

export function AppProvider({ children }) {
  const [signedIn, setSignedIn] = useState(() =>
    api.hasToken(),
  );
  const theme = "light";
  const setThemeState = () => {};
  const [profile, setProfile] = useState(null);
  const [unreadCount, setUnreadCount] = useState(0);
  // Kept in a ref so setTheme stays stable: an identity that changes with the
  // profile re-runs every page effect that lists it in its dependencies.
  const profileRef = useRef(null);
  useEffect(() => {
    profileRef.current = profile;
  }, [profile]);

  useEffect(() => {
    applyThemeToDom();
  }, [theme]);

  useEffect(() => {
    return onAuthChange(() => {
      const next = api.hasToken();
      setSignedIn(next);
      if (!next) {
        setProfile(null);
        setUnreadCount(0);
        // Another customer may sign in next; their photo must not be this one.
        forgetAvatars();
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
      // One request for the profile and the badge: the old pair cost two round trips per page.
      const boot = await api.customer
        .bootstrap()
        .catch(async () => {
          const me = await api.customer.me().catch(() => null);
          return me ? { profile: me, unreadCount: 0 } : null;
        });
      const me = boot?.profile || null;
      const unread = { count: boot?.unreadCount || 0 };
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
    // Polling only while the tab is visible: a hidden tab does not need a request every 30 seconds.
    const poll = () => {
      if (document.visibilityState !== "visible") return;
      api.notifications
        .count()
        .then((res) => setUnreadCount(Number(res?.count || 0)))
        .catch(() => {});
    };
    const timer = window.setInterval(poll, 60000);
    return () => window.clearInterval(timer);
  }, [signedIn, refreshSession]);

  const setTheme = useCallback(
    async (nextTheme, { persistToServer = true } = {}) => {
      const normalized =
        nextTheme === "dark" ? "dark" : "light";
      setThemeState(normalized);
      applyThemeToDom();
      const current = profileRef.current;
      if (persistToServer && api.hasToken() && current) {
        try {
          const updated = await api.customer.update({
            fullName: current.fullName,
            phone: current.phone || null,
            languagePreference:
              current.languagePreference || "EN",
            themePreference: normalized.toUpperCase(),
          });
          setProfile(updated);
        } catch {
          // Local preference remains applied even if server sync fails.
        }
      }
    },
    [],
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
    forgetAvatars();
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
