import { useCallback, useEffect, useState } from "react";
import { applyTheme, readTheme } from "./theme.js";

/** The theme in force, and a switch for it. Every header that shows the button uses this. */
export function useTheme() {
  const [theme, setTheme] = useState(readTheme);

  useEffect(() => {
    applyTheme(theme);
  }, [theme]);

  const toggleTheme = useCallback(() => {
    setTheme((previous) => (previous === "dark" ? "light" : "dark"));
  }, []);

  return { theme, isDark: theme === "dark", toggleTheme };
}
