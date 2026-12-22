import { useCallback, useEffect, useState } from "react";
import { useLocation } from "react-router-dom";
import { applyTheme, currentThemeWorld, readTheme } from "./theme.js";

/** The theme in force for this page's world, and a switch for it. */
export function useTheme() {
  const { pathname } = useLocation();
  const world = currentThemeWorld(pathname);
  const [theme, setTheme] = useState(() => readTheme(world));

  // Walking from the console into the site is a different world, with its own saved choice.
  useEffect(() => {
    setTheme(readTheme(world));
  }, [world]);

  useEffect(() => {
    applyTheme(theme, world);
  }, [theme, world]);

  const toggleTheme = useCallback(() => {
    setTheme((previous) => (previous === "dark" ? "light" : "dark"));
  }, []);

  return { theme, isDark: theme === "dark", toggleTheme, world };
}
