/**
 * Light or dark, kept on the device. The choice belongs to the person, so it is read before the
 * first paint and written back whenever it changes; the site and the console share the one key.
 */
export const THEME_KEY = "pb_theme";

export function readTheme() {
  try {
    const saved = localStorage.getItem(THEME_KEY);
    if (saved === "dark" || saved === "light") return saved;
  } catch (error) {
    /* storage can be blocked; the light theme is the default */
  }
  return "light";
}

export function applyTheme(theme) {
  const next = theme === "dark" ? "dark" : "light";
  document.documentElement.dataset.theme = next;
  const meta = document.querySelector('meta[name="theme-color"]');
  if (meta) meta.setAttribute("content", next === "dark" ? "#0b1018" : "#f8f9ff");
  try {
    localStorage.setItem(THEME_KEY, next);
  } catch (error) {
    /* the page still follows the choice for this visit */
  }
  return next;
}
