/**
 * Light or dark, kept on the device. The console and the site are separate worlds, the same way
 * their languages are: the owner may work in dark while customers see light, so each world has
 * its own key and switching one never moves the other.
 */
export const THEME_KEYS = {
  customer: "pb_theme_customer",
  admin: "pb_theme_admin",
};

/** Which world this page belongs to: the console under /admin, the site everywhere else. */
export function currentThemeWorld(pathname) {
  const path =
    pathname ||
    (typeof window === "undefined" ? "/" : window.location.pathname);
  if (import.meta.env.VITE_APP_MODE === "admin") return "admin";
  return path.startsWith("/admin") ? "admin" : "customer";
}

export function readTheme(world = currentThemeWorld()) {
  try {
    const saved = localStorage.getItem(THEME_KEYS[world] || THEME_KEYS.customer);
    if (saved === "dark" || saved === "light") return saved;
  } catch (error) {
    /* storage can be blocked; the light theme is the default */
  }
  return "light";
}

export function applyTheme(theme, world = currentThemeWorld()) {
  const next = theme === "dark" ? "dark" : "light";
  document.documentElement.dataset.theme = next;
  const meta = document.querySelector('meta[name="theme-color"]');
  if (meta) meta.setAttribute("content", next === "dark" ? "#0b1018" : "#f8f9ff");
  try {
    localStorage.setItem(THEME_KEYS[world] || THEME_KEYS.customer, next);
  } catch (error) {
    /* the page still follows the choice for this visit */
  }
  return next;
}
