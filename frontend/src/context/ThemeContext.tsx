import {
  createContext,
  useContext,
  useEffect,
  useLayoutEffect,
  useState,
} from "react";
import type { ReactNode } from "react";
import { parseThemePreference, resolveTheme, THEME_KEY } from "../utils/theme";
import type { Theme, ThemePreference } from "../utils/theme";
interface ThemeContextValue {
  preference: ThemePreference;
  theme: Theme;
  setPreference: (value: ThemePreference) => void;
}
const ThemeContext = createContext<ThemeContextValue | null>(null);
export function ThemeProvider({ children }: { children: ReactNode }) {
  const [preference, setPreferenceState] = useState<ThemePreference>(() => {
    try {
      return parseThemePreference(localStorage.getItem(THEME_KEY));
    } catch {
      return "light";
    }
  });
  const [systemDark, setSystemDark] = useState(
    () => window.matchMedia("(prefers-color-scheme: dark)").matches,
  );
  const theme = resolveTheme(preference, systemDark);
  useLayoutEffect(() => {
    document.documentElement.dataset.theme = theme;
    document.documentElement.style.colorScheme = theme;
    document
      .querySelector('meta[name="theme-color"]')
      ?.setAttribute("content", theme === "dark" ? "#10191f" : "#153f39");
  }, [theme]);
  useEffect(() => {
    const media = window.matchMedia("(prefers-color-scheme: dark)");
    const changed = (event: MediaQueryListEvent) =>
      setSystemDark(event.matches);
    const stored = (event: StorageEvent) => {
      if (event.key === THEME_KEY || event.key === null)
        setPreferenceState(parseThemePreference(event.newValue));
    };
    // Read again after subscribing setup to cover a preference change during mount.
    setSystemDark(media.matches);
    media.addEventListener("change", changed);
    window.addEventListener("storage", stored);
    return () => {
      media.removeEventListener("change", changed);
      window.removeEventListener("storage", stored);
    };
  }, []);
  const setPreference = (value: ThemePreference) => {
    setPreferenceState(value);
    try {
      localStorage.setItem(THEME_KEY, value);
    } catch {
      /* The current session can still change themes without browser storage. */
    }
  };
  return (
    <ThemeContext.Provider value={{ preference, theme, setPreference }}>
      {children}
    </ThemeContext.Provider>
  );
}
export function useTheme() {
  const context = useContext(ThemeContext);
  if (!context) throw new Error("ThemeProvider missing");
  return context;
}
